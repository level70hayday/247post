package vn.post247.autohelper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CopyOnWriteArraySet

data class RunnerState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val currentCode: String = "",
    val currentIndex: Int = 0, // 0-based count of entered codes
    val totalCount: Int = 0,
    val statusText: String = "Sẵn sàng",
    val lastHistoryId: String? = null
)

class AutoEntryAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var repo: HistoryRepository

    private var activeCodes: List<String> = emptyList()
    private var activeSettings: AppSettings = AppSettings()
    private var activeHistoryId: String? = null
    private var startTimeMs: Long = 0L
    private var nextIndex: Int = 0
    private var isPaused: Boolean = false
    private var isRunning: Boolean = false
    private var waitingForTargetApp: Boolean = false
    private var retryCount: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        repo = HistoryRepository(this)
        notifyState(RunnerState(statusText = "Dịch vụ hỗ trợ đã bật"))
    }

    override fun onDestroy() {
        stopBatch("Dịch vụ đã tắt")
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {
        if (isRunning) pauseBatch("Bị gián đoạn bởi hệ thống")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !isRunning || isPaused) return
        val pkgName = event.packageName?.toString() ?: return

        if (waitingForTargetApp && pkgName == activeSettings.targetPackage) {
            waitingForTargetApp = false
            notifyState(
                state.copy(statusText = "Đã phát hiện app giao hàng, chuẩn bị nhập...")
            )
            scheduleStep(600L)
            return
        }

        if (activeSettings.pauseOnLeaveTarget &&
            !waitingForTargetApp &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkgName != activeSettings.targetPackage &&
            pkgName != packageName &&
            !pkgName.contains("systemui") &&
            !pkgName.contains("inputmethod") &&
            !pkgName.contains("laban")
        ) {
            pauseBatch("Đã rời app giao hàng")
        }
    }

    fun startBatch(
        codes: List<String>,
        startOffset: Int,
        historyId: String,
        settings: AppSettings
    ) {
        if (codes.isEmpty()) return
        mainHandler.removeCallbacksAndMessages(null)

        activeCodes = codes
        activeSettings = settings
        activeHistoryId = historyId
        nextIndex = startOffset.coerceIn(0, codes.size - 1)
        startTimeMs = SystemClock.elapsedRealtime()
        isPaused = false
        isRunning = true
        retryCount = 0

        val currentPkg = rootInActiveWindow?.packageName?.toString()
        waitingForTargetApp = currentPkg != settings.targetPackage

        notifyState(
            RunnerState(
                isRunning = true,
                isPaused = false,
                currentCode = codes[nextIndex],
                currentIndex = nextIndex,
                totalCount = codes.size,
                statusText = if (waitingForTargetApp) "Đang chờ mở app giao hàng..." else "Bắt đầu nhập...",
                lastHistoryId = historyId
            )
        )

        // Cho phép chạy sau khi app giao hàng mở lên (hoặc fallback bắt đầu sau 1.4s)
        scheduleStep(if (waitingForTargetApp) 1400L else 450L)
    }

    fun pauseBatch(reason: String = "Tạm dừng") {
        if (!isRunning) return
        isPaused = true
        mainHandler.removeCallbacksAndMessages(null)
        saveProgress("stopped")
        notifyState(state.copy(isPaused = true, statusText = reason))
    }

    fun resumeBatch() {
        if (!isRunning || !isPaused) return
        isPaused = false
        retryCount = 0
        notifyState(state.copy(isPaused = false, statusText = "Đang tiếp tục..."))
        scheduleStep(400L)
    }

    fun stopBatch(reason: String = "Đã dừng bởi người dùng") {
        mainHandler.removeCallbacksAndMessages(null)
        val hadActive = isRunning
        isRunning = false
        isPaused = false
        waitingForTargetApp = false
        if (hadActive) {
            val status = if (nextIndex >= activeCodes.size && activeCodes.isNotEmpty()) "completed" else "stopped"
            saveProgress(status)
        }
        notifyState(
            RunnerState(
                isRunning = false,
                isPaused = false,
                currentCode = activeCodes.getOrNull((nextIndex - 1).coerceAtLeast(0)) ?: "",
                currentIndex = nextIndex,
                totalCount = activeCodes.size,
                statusText = reason,
                lastHistoryId = activeHistoryId
            )
        )
    }

    private fun scheduleStep(delayMs: Long) {
        mainHandler.postDelayed({ runCurrentStep() }, delayMs)
    }

    private fun runCurrentStep() {
        if (!isRunning || isPaused) return
        if (nextIndex >= activeCodes.size) {
            finishBatch()
            return
        }

        val code = activeCodes[nextIndex]
        val root = rootInActiveWindow
        if (root == null) {
            retryOrPause("Chưa đọc được màn hình ứng dụng")
            return
        }

        // Chờ đến khi đúng app giao hàng nếu đang bật tự nhận diện
        val rootPkg = root.packageName?.toString()
        if (waitingForTargetApp && rootPkg != activeSettings.targetPackage && retryCount < 6) {
            retryCount++
            notifyState(state.copy(statusText = "Đang đợi app giao hàng (${retryCount}/6)..."))
            scheduleStep(700L)
            return
        }
        waitingForTargetApp = false

        notifyState(
            state.copy(
                currentCode = code,
                statusText = "Đang nhập: $code"
            )
        )

        val editNode = findTargetEditText(root)
        val inputSuccess = if (editNode != null) {
            setNodeTextWithFallback(editNode, code)
        } else {
            // Fallback: tap vào tọa độ ô nhập rồi dán clipboard
            pasteViaCoordinates(code)
        }

        if (!inputSuccess) {
            retryOrPause("Không tìm thấy ô nhập mã")
            return
        }

        retryCount = 0
        mainHandler.postDelayed({
            if (!isRunning || isPaused) return@postDelayed
            val freshRoot = rootInActiveWindow
            val clicked = clickPlusButton(freshRoot, editNode)
            if (!clicked) {
                retryOrPause("Không bấm được nút dấu +")
                return@postDelayed
            }

            nextIndex++
            saveProgress(if (nextIndex >= activeCodes.size) "completed" else "running")
            notifyState(
                state.copy(
                    currentCode = code,
                    currentIndex = nextIndex,
                    statusText = "Đã thêm $nextIndex/${activeCodes.size}: $code"
                )
            )

            if (nextIndex >= activeCodes.size) {
                mainHandler.postDelayed({ finishBatch() }, activeSettings.delayAfterPlusMs)
            } else {
                val waitNext = activeSettings.delayAfterPlusMs + activeSettings.delayBetweenItemsMs
                scheduleStep(waitNext)
            }
        }, activeSettings.delayAfterInputMs)
    }

    private fun finishBatch() {
        isRunning = false
        isPaused = false
        saveProgress("completed")
        notifyState(
            RunnerState(
                isRunning = false,
                isPaused = false,
                currentCode = activeCodes.lastOrNull() ?: "",
                currentIndex = activeCodes.size,
                totalCount = activeCodes.size,
                statusText = "Hoàn tất ${activeCodes.size}/${activeCodes.size} mã",
                lastHistoryId = activeHistoryId
            )
        )
    }

    private fun retryOrPause(msg: String) {
        if (retryCount < 3) {
            retryCount++
            notifyState(state.copy(statusText = "$msg, thử lại ($retryCount/3)..."))
            scheduleStep(800L)
        } else {
            pauseBatch("$msg - Hãy kiểm tra màn hình rồi bấm Tiếp tục")
        }
    }

    private fun saveProgress(status: String) {
        val id = activeHistoryId ?: return
        val lastCode = if (nextIndex > 0) activeCodes.getOrNull(nextIndex - 1) ?: "" else ""
        val elapsed = (SystemClock.elapsedRealtime() - startTimeMs).coerceAtLeast(0L)
        repo.updateEntry(
            id = id,
            enteredCount = nextIndex,
            lastEnteredCode = lastCode,
            status = status,
            durationMs = elapsed
        )
    }

    private fun findTargetEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val metrics = resources.displayMetrics
        val topLimitY = (metrics.heightPixels * 0.35f).toInt()
        val candidates = ArrayList<AccessibilityNodeInfo>()

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isEditable || node.className?.toString()?.contains("EditText") == true) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.isEmpty && rect.top < topLimitY) {
                    candidates.add(node)
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        walk(root)
        return candidates.minByOrNull {
            val r = Rect()
            it.getBoundsInScreen(r)
            r.top
        }
    }

    private fun setNodeTextWithFallback(node: AccessibilityNodeInfo, text: String): Boolean {
        // Ưu tiên ACTION_SET_TEXT: không phụ thuộc bàn phím Laban Key
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }

        // Dự phòng: Focus -> Select All -> Clipboard Paste
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("post247_code", text))
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val selArgs = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, node.text?.length ?: 0)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    private fun pasteViaCoordinates(text: String): Boolean {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("post247_code", text))
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * (activeSettings.inputXPct / 100f)
        val y = metrics.heightPixels * (activeSettings.inputYPct / 100f)
        tapAt(x, y)
        return true
    }

    private fun clickPlusButton(
        root: AccessibilityNodeInfo?,
        editNode: AccessibilityNodeInfo?
    ): Boolean {
        if (!activeSettings.useCoordinatesOnly && root != null) {
            val plusNode = findPlusButtonNode(root, editNode)
            if (plusNode != null && plusNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }
        // Fallback: bấm chính xác theo tọa độ đã căn chỉnh (mặc định khớp ảnh Post247)
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * (activeSettings.plusXPct / 100f)
        val y = metrics.heightPixels * (activeSettings.plusYPct / 100f)
        return tapAt(x, y)
    }

    private fun findPlusButtonNode(
        root: AccessibilityNodeInfo,
        editNode: AccessibilityNodeInfo?
    ): AccessibilityNodeInfo? {
        val editRect = Rect()
        val hasEditRect = editNode != null
        if (editNode != null) editNode.getBoundsInScreen(editRect)

        var best: AccessibilityNodeInfo? = null
        var bestScore = Int.MIN_VALUE

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isClickable && !node.isEditable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val desc = (node.contentDescription?.toString() ?: "").lowercase()
                val text = (node.text?.toString() ?: "").trim()
                val id = (node.viewIdResourceName ?: "").lowercase()

                var score = 0
                if (text == "+" || desc.contains("+") || desc.contains("add") || desc.contains("thêm")) {
                    score += 100
                }
                if (id.contains("add") || id.contains("plus") || id.contains("btn_add")) {
                    score += 90
                }
                if (hasEditRect) {
                    val sameRow = rect.centerY() in (editRect.top - 40)..(editRect.bottom + 40)
                    val rightSide = rect.left >= editRect.right - 140
                    if (sameRow && rightSide) score += 80
                }
                if (score > bestScore && score >= 80) {
                    bestScore = score
                    best = node
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        walk(root)
        return best
    }

    private fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile
        var instance: AutoEntryAccessibilityService? = null

        @Volatile
        var state: RunnerState = RunnerState()

        private val listeners = CopyOnWriteArraySet<(RunnerState) -> Unit>()

        fun addListener(listener: (RunnerState) -> Unit) {
            listeners.add(listener)
            listener(state)
        }

        fun removeListener(listener: (RunnerState) -> Unit) {
            listeners.remove(listener)
        }

        private fun notifyState(next: RunnerState) {
            state = next
            Handler(Looper.getMainLooper()).post {
                for (l in listeners) l(next)
            }
        }
    }
}
