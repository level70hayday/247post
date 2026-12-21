package vn.post247.autohelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var repo: HistoryRepository

    private var bubbleView: View? = null
    private var panelView: View? = null
    private var crosshairView: View? = null
    private var isPanelOpen = false

    private var counterText: TextView? = null
    private var panelStatusText: TextView? = null
    private var pauseBtn: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private val stateListener: (RunnerState) -> Unit = { st ->
        updateBubbleUi(st)
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        repo = HistoryRepository(this)
        createNotificationChannel()
        val notif = buildNotification("Nút bong bóng đang bật")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        showBubble()
        AutoEntryAccessibilityService.addListener(stateListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                AutoEntryAccessibilityService.instance?.stopBatch("Đã dừng từ thông báo")
                stopSelf()
            }
            ACTION_CALIBRATE_PLUS -> {
                showCrosshairCalibrator()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        AutoEntryAccessibilityService.removeListener(stateListener)
        removeViewSafe(bubbleView)
        removeViewSafe(panelView)
        removeViewSafe(crosshairView)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun overlayType(): Int {
        return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    }

    private fun showBubble() {
        if (bubbleView != null) return
        val metrics = resources.displayMetrics
        val sizePx = (58 * metrics.density).toInt()
        val stopSizePx = (36 * metrics.density).toInt()

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Nút dừng đỏ nhỏ cạnh bong bóng để dừng tức thì chỉ 1 chạm
        val quickStop = TextView(this).apply {
            text = "■"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#DC2626"))
                setStroke((2 * metrics.density).toInt(), Color.WHITE)
            }
            setOnClickListener {
                AutoEntryAccessibilityService.instance?.stopBatch("Đã dừng nhanh từ bong bóng")
                Toast.makeText(this@FloatingBubbleService, "Đã dừng tự động nhập", Toast.LENGTH_SHORT).show()
            }
        }
        val stopLp = LinearLayout.LayoutParams(stopSizePx, stopSizePx).apply {
            marginEnd = (6 * metrics.density).toInt()
        }
        row.addView(quickStop, stopLp)

        // Nút bong bóng chính hiển thị tiến độ (VD: 3/10)
        val mainBubble = TextView(this).apply {
            text = "0/0"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1273DE"))
                setStroke((2.5f * metrics.density).toInt(), Color.WHITE)
            }
        }
        counterText = mainBubble
        row.addView(mainBubble, LinearLayout.LayoutParams(sizePx, sizePx))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - sizePx - stopSizePx - (24 * metrics.density).toInt()
            y = (metrics.heightPixels * 0.42f).toInt()
        }
        bubbleParams = params

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        mainBubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = (startX + dx).coerceIn(0, metrics.widthPixels - sizePx)
                    params.y = (startY + dy).coerceIn(0, metrics.heightPixels - sizePx)
                    windowManager.updateViewLayout(row, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleControlPanel()
                    true
                }
                else -> false
            }
        }

        bubbleView = row
        windowManager.addView(row, params)
    }

    private fun toggleControlPanel() {
        if (isPanelOpen) {
            removeViewSafe(panelView)
            panelView = null
            isPanelOpen = false
            return
        }

        val density = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(Color.parseColor("#0F172A"))
                setStroke((1 * density).toInt(), Color.parseColor("#334155"))
            }
        }

        val stText = TextView(this).apply {
            text = AutoEntryAccessibilityService.state.statusText
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
            maxWidth = (210 * density).toInt()
        }
        panelStatusText = stText
        card.addView(stText)

        fun makeBtn(label: String, bg: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                val pv = (9 * density).toInt()
                val ph = (14 * density).toInt()
                setPadding(ph, pv, ph, pv)
                background = GradientDrawable().apply {
                    cornerRadius = 8 * density
                    setColor(Color.parseColor(bg))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * density).toInt() }
                setOnClickListener { onClick() }
            }
        }

        val pBtn = makeBtn(
            if (AutoEntryAccessibilityService.state.isPaused) "Tiếp tục" else "Tạm dừng",
            "#D97706"
        ) {
            val svc = AutoEntryAccessibilityService.instance
            if (AutoEntryAccessibilityService.state.isPaused) {
                svc?.resumeBatch()
            } else {
                svc?.pauseBatch()
            }
        }
        pauseBtn = pBtn
        card.addView(pBtn)

        card.addView(makeBtn("Dừng hẳn", "#DC2626") {
            AutoEntryAccessibilityService.instance?.stopBatch("Đã dừng từ bảng điều khiển")
            toggleControlPanel()
        })

        card.addView(makeBtn("Mở app Post247 Auto", "#1273DE") {
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(i)
            toggleControlPanel()
        })

        card.addView(makeBtn("Ẩn bong bóng", "#475569") {
            AutoEntryAccessibilityService.instance?.stopBatch("Đã đóng bong bóng")
            stopSelf()
        })

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        panelView = card
        isPanelOpen = true
        windowManager.addView(card, params)
    }

    private fun showCrosshairCalibrator() {
        removeViewSafe(crosshairView)
        val settings = repo.loadSettings()
        val metrics = resources.displayMetrics
        val density = metrics.density
        val boxSize = (46 * density).toInt()

        val marker = TextView(this).apply {
            text = "+"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(185, 220, 38, 38))
                setStroke((2 * density).toInt(), Color.WHITE)
            }
        }

        val params = WindowManager.LayoutParams(
            boxSize,
            boxSize,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (metrics.widthPixels * (settings.plusXPct / 100f) - boxSize / 2f).toInt()
            y = (metrics.heightPixels * (settings.plusYPct / 100f) - boxSize / 2f).toInt()
        }

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        var moved = false

        marker.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = params.x; sy = params.y; tx = ev.rawX; ty = ev.rawY; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - tx).toInt()
                    val dy = (ev.rawY - ty).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = (sx + dx).coerceIn(0, metrics.widthPixels - boxSize)
                    params.y = (sy + dy).coerceIn(0, metrics.heightPixels - boxSize)
                    windowManager.updateViewLayout(marker, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val centerX = ((params.x + boxSize / 2f) / metrics.widthPixels) * 100f
                        val centerY = ((params.y + boxSize / 2f) / metrics.heightPixels) * 100f
                        repo.saveSettings(settings.copy(plusXPct = centerX, plusYPct = centerY))
                        Toast.makeText(
                            this,
                            "Đã lưu nút + tại %.1f%%, %.1f%%".format(centerX, centerY),
                            Toast.LENGTH_LONG
                        ).show()
                        removeViewSafe(marker)
                        crosshairView = null
                    }
                    true
                }
                else -> false
            }
        }

        crosshairView = marker
        windowManager.addView(marker, params)
        Toast.makeText(this, "Kéo tâm đỏ vào giữa nút +, sau đó chạm 1 lần để lưu", Toast.LENGTH_LONG).show()
    }

    private fun updateBubbleUi(st: RunnerState) {
        counterText?.text = if (st.totalCount > 0) "${st.currentIndex}/${st.totalCount}" else "0/0"
        panelStatusText?.text = st.statusText
        pauseBtn?.text = if (st.isPaused) "Tiếp tục" else "Tạm dừng"
        val bgColor = when {
            st.isRunning && !st.isPaused -> "#1273DE"
            st.isPaused -> "#D97706"
            st.totalCount > 0 && st.currentIndex >= st.totalCount -> "#16A34A"
            else -> "#334155"
        }
        (counterText?.background as? GradientDrawable)?.setColor(Color.parseColor(bgColor))
    }

    private fun removeViewSafe(v: View?) {
        if (v != null) {
            try { windowManager.removeView(v) } catch (_: Exception) {}
        }
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Post247 Auto Overlay",
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = Intent(this, FloatingBubbleService::class.java).apply {
            action = ACTION_STOP_ALL
        }
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_vector)
            .setContentTitle("Post247 Auto đang hoạt động")
            .setContentText(text)
            .setOngoing(true)
            .addAction(0, "Dừng", stopPi)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "post247_auto_overlay"
        const val NOTIF_ID = 2471
        const val ACTION_STOP_ALL = "vn.post247.autohelper.ACTION_STOP_ALL"
        const val ACTION_CALIBRATE_PLUS = "vn.post247.autohelper.ACTION_CALIBRATE_PLUS"
    }
}
