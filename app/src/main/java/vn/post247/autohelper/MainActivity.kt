package vn.post247.autohelper

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var repo: HistoryRepository
    private lateinit var settings: AppSettings

    private lateinit var overlayStatusView: TextView
    private lateinit var accessStatusView: TextView
    private lateinit var baseCodeInput: EditText
    private lateinit var totalInput: EditText
    private lateinit var noteInput: EditText
    private lateinit var delayInputEdit: EditText
    private lateinit var delayPlusEdit: EditText
    private lateinit var coordsOnlyCheck: CheckBox
    private lateinit var previewText: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var setupContainer: LinearLayout
    private lateinit var historyScroll: ScrollView
    private lateinit var tabSetupBtn: Button
    private lateinit var tabHistoryBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = HistoryRepository(this)
        settings = repo.loadSettings()

        setContentView(buildUi())
        updatePreview()
        renderHistory()
    }

    override fun onResume() {
        super.onResume()
        settings = repo.loadSettings()
        refreshPermissionStatus()
        renderHistory()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }
        header.addView(TextView(this).apply {
            text = "Post247 Auto"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        header.addView(TextView(this).apply {
            text = "Tự động nhập mã chính & mã kiện (/2, /3...) đè lên app giao hàng"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        root.addView(header)

        // Tabs
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        tabSetupBtn = Button(this).apply {
            text = "Nhập mã"
            isAllCaps = false
            setOnClickListener { switchTab(true) }
        }
        tabHistoryBtn = Button(this).apply {
            text = "Lịch sử"
            isAllCaps = false
            setOnClickListener { switchTab(false) }
        }
        tabs.addView(tabSetupBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tabs.addView(tabHistoryBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(tabs)

        // Setup Scroll
        setupContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        val setupScroll = ScrollView(this).apply {
            addView(setupContainer)
        }

        // Card quyền hệ thống
        val permCard = makeCard()
        permCard.addView(makeSectionTitle("1. Quyền cần cấp (chỉ bật 1 lần)"))
        overlayStatusView = TextView(this).apply { textSize = 13f }
        accessStatusView = TextView(this).apply { textSize = 13f }
        permCard.addView(overlayStatusView)
        permCard.addView(accessStatusView)

        val permRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        permRow.addView(makeSecondaryBtn("Bật Bong bóng") {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        permRow.addView(makeSecondaryBtn("Bật Hỗ trợ tiếp cận") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        permCard.addView(permRow)
        setupContainer.addView(permCard)

        // Card nhập mã
        val inputCard = makeCard()
        inputCard.addView(makeSectionTitle("2. Thông tin lô mã vận đơn"))
        inputCard.addView(makeLabel("Mã vận đơn chính"))
        baseCodeInput = EditText(this).apply {
            setText("90282938399")
            hint = "Ví dụ: 90282938399"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = inputBg()
        }
        inputCard.addView(baseCodeInput)

        inputCard.addView(makeLabel("Tổng số kiện (bắt đầu từ mã chính, tiếp đến /2, /3...)"))
        totalInput = EditText(this).apply {
            setText("5")
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = inputBg()
        }
        inputCard.addView(totalInput)

        inputCard.addView(makeLabel("Ghi chú (tùy chọn)"))
        noteInput = EditText(this).apply {
            hint = "Ví dụ: Chuyến sáng bưu cục"
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = inputBg()
        }
        inputCard.addView(noteInput)

        previewText = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, 0)
        }
        inputCard.addView(previewText)
        setupContainer.addView(inputCard)

        // Card tốc độ & nút +
        val cfgCard = makeCard()
        cfgCard.addView(makeSectionTitle("3. Tốc độ & căn chỉnh nút +"))
        cfgCard.addView(makeLabel("Độ trễ sau khi điền mã (ms)"))
        delayInputEdit = EditText(this).apply {
            setText(settings.delayAfterInputMs.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = inputBg()
        }
        cfgCard.addView(delayInputEdit)

        cfgCard.addView(makeLabel("Độ trễ sau khi bấm nút + (ms)"))
        delayPlusEdit = EditText(this).apply {
            setText(settings.delayAfterPlusMs.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = inputBg()
        }
        cfgCard.addView(delayPlusEdit)

        coordsOnlyCheck = CheckBox(this).apply {
            text = "Luôn bấm nút + theo tọa độ (${settings.plusXPct}%, ${settings.plusYPct}%)"
            isChecked = settings.useCoordinatesOnly
            textSize = 13f
        }
        cfgCard.addView(coordsOnlyCheck)

        cfgCard.addView(makeSecondaryBtn("Căn chỉnh tâm nút + trên màn hình") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Vui lòng bật quyền Bong bóng trước", Toast.LENGTH_SHORT).show()
                return@makeSecondaryBtn
            }
            val i = Intent(this, FloatingBubbleService::class.java).apply {
                action = FloatingBubbleService.ACTION_CALIBRATE_PLUS
            }
            startForegroundService(i)
            moveTaskToBack(true)
        })
        setupContainer.addView(cfgCard)

        // Nút Bắt đầu
        val startBtn = Button(this).apply {
            text = "Bắt đầu chạy & thu nhỏ ứng dụng"
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1273DE"))
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { startRun(startOffset = 0) }
        }
        setupContainer.addView(startBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updatePreview() }
        }
        baseCodeInput.addTextChangedListener(watcher)
        totalInput.addTextChangedListener(watcher)

        // History Scroll
        historyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        historyScroll = ScrollView(this).apply {
            visibility = View.GONE
            addView(historyContainer)
        }

        root.addView(setupScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(historyScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        switchTab(true)
        return root
    }

    private fun switchTab(showSetup: Boolean) {
        (setupContainer.parent as View).visibility = if (showSetup) View.VISIBLE else View.GONE
        historyScroll.visibility = if (showSetup) View.GONE else View.VISIBLE
        tabSetupBtn.setTextColor(Color.parseColor(if (showSetup) "#1273DE" else "#64748B"))
        tabHistoryBtn.setTextColor(Color.parseColor(if (!showSetup) "#1273DE" else "#64748B"))
        if (!showSetup) renderHistory()
    }

    private fun refreshPermissionStatus() {
        val hasOverlay = Settings.canDrawOverlays(this)
        val hasAccess = isAccessibilityEnabled()
        overlayStatusView.text = if (hasOverlay) "✓ Quyền Bong bóng: Đã bật" else "✕ Quyền Bong bóng: Chưa bật"
        overlayStatusView.setTextColor(Color.parseColor(if (hasOverlay) "#16A34A" else "#DC2626"))
        accessStatusView.text = if (hasAccess) "✓ Hỗ trợ tiếp cận: Đã bật" else "✕ Hỗ trợ tiếp cận: Chưa bật"
        accessStatusView.setTextColor(Color.parseColor(if (hasAccess) "#16A34A" else "#DC2626"))
        coordsOnlyCheck.text = "Luôn bấm nút + theo tọa độ (%.1f%%, %.1f%%)".format(settings.plusXPct, settings.plusYPct)
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val list = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return list.any {
            it.resolveInfo.serviceInfo.packageName == packageName &&
                it.resolveInfo.serviceInfo.name == AutoEntryAccessibilityService::class.java.name
        }
    }

    private fun updatePreview() {
        val codes = CodeGenerator.generate(
            baseCodeInput.text.toString(),
            totalInput.text.toString().toIntOrNull() ?: 1,
            settings.separator,
            settings.startIndex
        )
        if (codes.isEmpty()) {
            previewText.text = "Nhập mã vận đơn chính để xem trước danh sách."
            return
        }
        val shown = codes.take(6).joinToString("  ·  ")
        val more = if (codes.size > 6) "  ... (+${codes.size - 6} mã)" else ""
        previewText.text = "Xem trước (${codes.size} mã): $shown$more"
    }

    private fun startRun(overrideBase: String? = null, overrideTotal: Int? = null, startOffset: Int = 0) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Vui lòng bật quyền Hiển thị trên ứng dụng khác", Toast.LENGTH_LONG).show()
            return
        }
        if (!isAccessibilityEnabled() || AutoEntryAccessibilityService.instance == null) {
            Toast.makeText(this, "Vui lòng bật Dịch vụ Hỗ trợ tiếp cận -> Post247 Auto", Toast.LENGTH_LONG).show()
            return
        }

        val base = (overrideBase ?: baseCodeInput.text.toString()).replace(Regex("\\s+"), "")
        val total = overrideTotal ?: (totalInput.text.toString().toIntOrNull() ?: 1)
        if (base.isEmpty() || total < 1) {
            Toast.makeText(this, "Vui lòng nhập mã chính và tổng số kiện hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }

        val updated = settings.copy(
            delayAfterInputMs = (delayInputEdit.text.toString().toLongOrNull() ?: 350L).coerceIn(100L, 5000L),
            delayAfterPlusMs = (delayPlusEdit.text.toString().toLongOrNull() ?: 500L).coerceIn(150L, 5000L),
            useCoordinatesOnly = coordsOnlyCheck.isChecked
        )
        repo.saveSettings(updated)
        settings = updated

        val codes = CodeGenerator.generate(base, total, settings.separator, settings.startIndex)
        val entry = repo.createEntry(
            baseCode = base,
            totalPackages = codes.size,
            separator = settings.separator,
            startIndex = settings.startIndex,
            note = noteInput.text.toString().trim(),
            initialEntered = startOffset
        )

        startForegroundService(Intent(this, FloatingBubbleService::class.java))
        AutoEntryAccessibilityService.instance?.startBatch(
            codes = codes,
            startOffset = startOffset,
            historyId = entry.id,
            settings = settings
        )

        // Tự động thu nhỏ và mở app giao hàng mục tiêu
        if (settings.autoOpenTarget) {
            val launch = packageManager.getLaunchIntentForPackage(settings.targetPackage)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
            } else {
                moveTaskToBack(true)
            }
        } else {
            moveTaskToBack(true)
        }
    }

    private fun renderHistory() {
        historyContainer.removeAllViews()
        val list = repo.getAll()
        if (list.isEmpty()) {
            historyContainer.addView(TextView(this).apply {
                text = "Chưa có lịch sử chạy mã nào. Hãy quay lại tab Nhập mã và bấm Bắt đầu."
                textSize = 14f
                setTextColor(Color.parseColor("#64748B"))
                setPadding(dp(8), dp(24), dp(8), dp(24))
                gravity = Gravity.CENTER
            })
            return
        }

        val clearBtn = makeSecondaryBtn("Xóa toàn bộ lịch sử") {
            AlertDialog.Builder(this)
                .setTitle("Xóa lịch sử?")
                .setMessage("Thao tác này sẽ xóa toàn bộ ${list.size} bản ghi.")
                .setPositiveButton("Xóa") { _, _ ->
                    repo.clearAll()
                    renderHistory()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }
        historyContainer.addView(clearBtn)

        for (item in list) {
            val card = makeCard()
            val statusLabel = when (item.status) {
                "completed" -> "Hoàn tất"
                "running" -> "Đang chạy"
                else -> "Đã dừng"
            }
            val title = TextView(this).apply {
                text = "${item.baseCode}  (${item.enteredCount}/${item.totalPackages} kiện)"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#0F172A"))
            }
            val meta = TextView(this).apply {
                text = "$statusLabel · ${item.createdAt}${if (item.note.isNotEmpty()) " · " + item.note else ""}"
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
                setPadding(0, dp(2), 0, dp(8))
            }
            card.addView(title)
            card.addView(meta)

            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(makeSecondaryBtn("Chạy lại") {
                startRun(overrideBase = item.baseCode, overrideTotal = item.totalPackages, startOffset = 0)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })

            if (item.enteredCount in 1 until item.totalPackages) {
                actions.addView(makeSecondaryBtn("Chạy tiếp") {
                    startRun(
                        overrideBase = item.baseCode,
                        overrideTotal = item.totalPackages,
                        startOffset = item.enteredCount
                    )
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
            }

            actions.addView(makeSecondaryBtn("Xóa") {
                repo.deleteEntry(item.id)
                renderHistory()
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            card.addView(actions)
            historyContainer.addView(card)
        }
    }

    private fun makeCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(14)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E2E8F0"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
    }

    private fun makeSectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#0F172A"))
        setPadding(0, 0, 0, dp(8))
    }

    private fun makeLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.parseColor("#475569"))
        setPadding(0, dp(8), 0, dp(4))
    }

    private fun inputBg(): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(8).toFloat()
        setColor(Color.parseColor("#F8FAFC"))
        setStroke(dp(1), Color.parseColor("#CBD5E1"))
    }

    private fun makeSecondaryBtn(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        setTextColor(Color.parseColor("#0F172A"))
        background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor("#F1F5F9"))
            setStroke(dp(1), Color.parseColor("#CBD5E1"))
        }
        setOnClickListener { onClick() }
    }
}
