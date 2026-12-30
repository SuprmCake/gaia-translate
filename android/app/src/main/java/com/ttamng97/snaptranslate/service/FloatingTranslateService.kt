package com.ttamng97.snaptranslate.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.os.PowerManager
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.widget.LinearLayout
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.ttamng97.snaptranslate.R
import com.ttamng97.snaptranslate.core.OcrProcessor
import com.ttamng97.snaptranslate.core.ScreenRegionCapturer
import com.ttamng97.snaptranslate.core.TranslationClient
import com.ttamng97.snaptranslate.model.AppPrefs
import com.ttamng97.snaptranslate.overlay.InPlaceOverlayView
import com.ttamng97.snaptranslate.overlay.MagnifierOverlayView
import com.ttamng97.snaptranslate.overlay.InPlaceTranslatedBlock
import com.ttamng97.snaptranslate.overlay.RegionSelectOverlayView
import com.ttamng97.snaptranslate.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

class FloatingTranslateService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: AppPrefs
    private val ocr = OcrProcessor()
    private val translator = TranslationClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var capturer: ScreenRegionCapturer? = null
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var selectOverlay: View? = null
    private var resultCardView: View? = null
    private var inPlaceOverlay: View? = null
    private var tts: TextToSpeech? = null

    private var lastInPlaceBlocks: List<InPlaceTranslatedBlock> = emptyList()
    private var menuView: View? = null
    // Live mode state
    private var liveJob: Job? = null
    private var liveFrameView: View? = null
    private var liveFrameParams: WindowManager.LayoutParams? = null
    private var livePanelView: View? = null
    private var livePanelParams: WindowManager.LayoutParams? = null
    private var liveRect: Rect? = null
    private var livePaused = false
    private var liveBadgeView: TextView? = null
    private var liveTextView: TextView? = null
    private var livePauseBtn: TextView? = null
    private var lastLiveSamples: IntArray? = null
    private var lastLiveText: String = ""
    // Magnifier (webtoon loupe) state
    private var magnifierView: MagnifierOverlayView? = null
    private var magnifierToolbar: View? = null
    private var magnifierZoomLabel: TextView? = null
    private var magnifierBitmap: Bitmap? = null
    private var magnifierJob: Job? = null
    private var magnifierZoom = 2.5f
    private var magnifierParams: WindowManager.LayoutParams? = null
    private var magnifierToolbarParams: WindowManager.LayoutParams? = null
    private var magnifierPastille: View? = null
    private var magnifierDiagnosticLabel: TextView? = null
    private var magnifierDiagnostic: String = "Diagnostic loupe v0.3.0 : —"
    private var magnifierPastilleParams: WindowManager.LayoutParams? = null
    private var magnifierCaptureKeepPastille = false
    private var scrollVelocityX = 0f; private var scrollVelocityY = 0f
    private var scrollLastMoveAt = 0L
    // Scroll forwarding (accessibility gesture) state
    private var scrollLastX = 0f; private var scrollLastY = 0f
    private var scrollPendingX = 0f; private var scrollPendingY = 0f
    private var scrollLastDispatchAt = 0L
    private var scrollScheduledEndAt = 0L
    private var scrollLastEventTime = 0L
    private val scrollFlushRunnable = Runnable {
        if (scrollForwarding) dispatchScrollSegmentTo(scrollPendingX, scrollPendingY, willContinue = true)
    }
    private var scrollForwarding = false
    private var scrollUnavailableToastAt = 0L
    // Android 14+ intercepted-thumb synthetic mode (GitHubGestureEngine).
    private enum class InterceptState { IDLE, PENDING, SCROLLING, LENS, PASTILLE, PINCH }
    private var magnifierUseIntercept = false
    private var interceptState = InterceptState.IDLE
    private var interceptDownX = 0f; private var interceptDownY = 0f
    private var interceptX = 0f; private var interceptY = 0f
    private var interceptDownAt = 0L
    private var interceptVelX = 0f; private var interceptVelY = 0f
    private var interceptLastX = 0f; private var interceptLastY = 0f
    private var interceptLastAt = 0L
    private var interceptPastilleMoved = false
    private var interceptHealthy = false
    private var interceptFallback = false
    private var interceptDelegating = false
    private var interceptSyntheticStarted = false
    private var interceptPastilleInitX = 0; private var interceptPastilleInitY = 0
    private var pinchStartDist = 0f; private var pinchStartZoom = 2.5f
    private val interceptActivateRunnable = Runnable {
        if (interceptState == InterceptState.PENDING) {
            interceptState = InterceptState.LENS
            magnifierView?.activateLensAt(interceptX, interceptY)
        }
    }
    private val interceptPastilleLongPress = Runnable {
        if (interceptState == InterceptState.PASTILLE && !interceptPastilleMoved) {
            interceptState = InterceptState.IDLE
            stopMagnifier()
            Toast.makeText(this, "Loupe fermée", Toast.LENGTH_SHORT).show()
            scheduleBubbleDim()
        }
    }
    private val interceptWatchdog = Runnable {
        // 0.2.1: no 60 s inactivity cut anymore (it could kill a healthy
        // reading session). This is only a short no-event health check after
        // minimizing: if TouchInteractionController never delivers the thumb,
        // fall back automatically to the legacy overlay path instead of
        // leaving a dead touchscreen.
        if (!interceptHealthy && LoupeAccessibilityService.instance?.interceptingTouchscreen == true) {
            fallbackToLegacyMagnifier("aucun flux tactile reçu")
        }
    }
    private val interceptDelegationCheck = Runnable {
        val a11y = LoupeAccessibilityService.instance
        if (interceptState == InterceptState.SCROLLING && !interceptSyntheticStarted &&
            a11y != null && a11y.touchState != 4) { // STATE_DELEGATING
            // Delegation was not confirmed: replay with the GitHub engine.
            if (a11y.gestureBegin(interceptDownX, interceptDownY)) {
                interceptSyntheticStarted = true
                interceptDelegating = false
                a11y.gestureMove(interceptX, interceptY, android.os.SystemClock.uptimeMillis())
                setMagnifierDiagnostic("délégation non confirmée, moteur GitHub actif")
            } else {
                fallbackToLegacyMagnifier("délégation et moteur GitHub refusés")
            }
        }
    }
    private val restoreTouchableRunnable = Runnable { setMagnifierWindowsTouchable(true) }
    private val dimBubbleRunnable = Runnable {
        bubbleView?.animate()?.alpha(0.46f)?.setDuration(250)?.start()
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = AppPrefs(this)
        tts = TextToSpeech(this) { /* ready */ }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || data == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                // Mandatory on Android 14+: enter foreground with mediaProjection type BEFORE getMediaProjection
                startForegroundCompat()

                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = mpm.getMediaProjection(resultCode, data)
                if (projection == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                capturer?.release()
                capturer = ScreenRegionCapturer(this, projection) {
                    mainHandler.post { stopSelf() }
                }

                showFloatingBubble()
                isRunning = true
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingTranslateService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_snap_tile)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Éteindre la bulle", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun showFloatingBubble() {
        if (bubbleView != null) return
        val density = resources.displayMetrics.density
        val sizePx = (52 * density).toInt()

        val bubble = TextView(this).apply {
            text = "文"
            textSize = 21f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_bubble)
            elevation = 8 * density
        }

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - sizePx - (12 * density).toInt()
            y = (dm.heightPixels * 0.38f).toInt()
        }

        var downX = 0f
        var downY = 0f
        var initX = 0
        var initY = 0
        var moved = false
        var longPressed = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(this@FloatingTranslateService, "Bulle éteinte", Toast.LENGTH_SHORT).show()
                stopLive(); stopMagnifier()
                stopSelf()
            }
        }

        bubble.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(dimBubbleRunnable)
                    v.animate().alpha(1f).setDuration(100).start()
                    downX = event.rawX
                    downY = event.rawY
                    initX = params.x
                    initY = params.y
                    moved = false
                    longPressed = false
                    mainHandler.postDelayed(longPressRunnable, 600)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    params.x = initX + dx
                    params.y = initY + dy
                    wm.updateViewLayout(v, params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (longPressed) {
                        true
                    } else if (!moved) {
                        showBubbleMenu()
                        true
                    } else {
                        // Snap smoothly to nearest left/right screen edge
                        val snapX = if (params.x + sizePx / 2 < dm.widthPixels / 2) {
                            (10 * density).toInt()
                        } else {
                            dm.widthPixels - sizePx - (10 * density).toInt()
                        }
                        params.x = snapX
                        wm.updateViewLayout(v, params)
                        scheduleBubbleDim()
                        true
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    true
                }

                else -> false
            }
        }

        bubbleView = bubble
        bubbleParams = params
        wm.addView(bubble, params)
        scheduleBubbleDim()
    }


    // ---------- Bubble menu ----------
    private fun showBubbleMenu() {
        removeOverlay(menuView).also { menuView = null }
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_glass_card)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            elevation = 10 * density
        }
        fun item(label: String, action: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(6), dp(10), dp(6), dp(10))
            setOnClickListener { removeOverlay(menuView).also { menuView = null }; action() }
        }
        menu.addView(item("✦  Traduire une zone") { stopLive(); stopMagnifier(); openRegionSelector(false) })
        menu.addView(item("●  Mode Live") { stopLive(); stopMagnifier(); openRegionSelector(true) })
        menu.addView(item("🔍  Loupe webtoon") { stopLive(); startMagnifier() })
        menu.addView(item("⏻  Éteindre la bulle") {
            Toast.makeText(this, "Bulle éteinte", Toast.LENGTH_SHORT).show(); stopLive(); stopMagnifier(); stopSelf()
        })
        menu.addView(TextView(this).apply {
            text = "Appui long sur la bulle = éteindre directement"
            textSize = 11f
            setTextColor(Color.rgb(148, 163, 184))
            setPadding(dp(6), dp(4), dp(6), dp(2))
        })
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val bp = bubbleParams
        val params = WindowManager.LayoutParams(
            dp(270), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((bp?.x ?: 0) - dp(220)).coerceIn(dp(8), dm.widthPixels - dp(278))
            y = ((bp?.y ?: dp(200)) - dp(40)).coerceIn(dp(48), dm.heightPixels - dp(260))
        }
        menu.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_OUTSIDE) { removeOverlay(menuView).also { menuView = null }; true } else false
        }
        menuView = menu
        wm.addView(menu, params)
        scheduleBubbleDim()
    }

    // ---------- Live mode (light, no local AI) ----------
    private fun startLive(rect: Rect) {
        stopLive()
        bubbleView?.visibility = View.VISIBLE
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        liveRect = Rect(rect)
        livePaused = false
        lastLiveSamples = null
        lastLiveText = ""

        val frame = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.rgb(56, 189, 248))
                cornerRadius = dp(8).toFloat()
            }
        }
        val frameParams = WindowManager.LayoutParams(
            rect.width(), rect.height(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = rect.left; y = rect.top }
        liveFrameView = frame; liveFrameParams = frameParams
        wm.addView(frame, frameParams)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_glass_card)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            elevation = 10 * density
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val badge = TextView(this).apply {
            text = "● Live · démarrage…"; textSize = 12f
            setTextColor(Color.rgb(125, 211, 252)); isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun smallBtn(label: String): TextView = TextView(this).apply {
            text = label; textSize = 13f; setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_pill_button)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.leftMargin = dp(6); layoutParams = lp
        }
        val pauseBtn = smallBtn("⏸ Pause")
        val stopBtn = smallBtn("✕ Arrêter")
        header.addView(badge); header.addView(pauseBtn); header.addView(stopBtn)
        val translated = TextView(this).apply {
            text = "Traduction en direct dans le cadre…"; textSize = 15f
            setTextColor(Color.WHITE); maxLines = 6
            setPadding(0, dp(6), 0, dp(4))
        }
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val smaller = smallBtn("− Taille"); val bigger = smallBtn("+ Taille"); val zoneBtn = smallBtn("Zone")
        val hint = TextView(this).apply {
            text = "  Glisse le titre pour déplacer"; textSize = 10f; setTextColor(Color.rgb(148, 163, 184))
        }
        footer.addView(smaller); footer.addView(bigger); footer.addView(zoneBtn); footer.addView(hint)
        panel.addView(header); panel.addView(translated); panel.addView(footer)

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val panelW = minOf(dm.widthPixels - dp(24), dp(420))
        val estH = dp(150)
        val panelY = if (rect.bottom + dp(10) + estH <= dm.heightPixels) rect.bottom + dp(10)
                     else (rect.top - estH - dp(10)).coerceAtLeast(dp(48))
        val panelParams = WindowManager.LayoutParams(
            panelW, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = rect.left.coerceIn(dp(8), maxOf(dp(8), dm.widthPixels - panelW - dp(8)))
            y = panelY
        }
        livePanelView = panel; livePanelParams = panelParams
        liveBadgeView = badge; liveTextView = translated; livePauseBtn = pauseBtn
        wm.addView(panel, panelParams)

        pauseBtn.setOnClickListener {
            livePaused = !livePaused
            pauseBtn.text = if (livePaused) "▶ Reprendre" else "⏸ Pause"
            badge.text = if (livePaused) "⏸ Live en pause" else "● Live · reprise…"
            if (!livePaused) lastLiveSamples = null
        }
        stopBtn.setOnClickListener {
            stopLive()
            Toast.makeText(this, "Live arrêté", Toast.LENGTH_SHORT).show()
            scheduleBubbleDim()
        }
        zoneBtn.setOnClickListener { stopLive(); openRegionSelector(true) }
        smaller.setOnClickListener { resizeLive(0.85f) }
        bigger.setOnClickListener { resizeLive(1.18f) }
        // Drag by badge/title moves frame + panel together
        var dRawX = 0f; var dRawY = 0f; var dRect: Rect? = null; var dPanelX = 0; var dPanelY = 0
        badge.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dRawX = e.rawX; dRawY = e.rawY; dRect = liveRect?.let { Rect(it) }
                    dPanelX = panelParams.x; dPanelY = panelParams.y; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val base = dRect ?: return@setOnTouchListener true
                    val dx = (e.rawX - dRawX).toInt(); val dy = (e.rawY - dRawY).toInt()
                    val nr = Rect(base.left + dx, base.top + dy, base.right + dx, base.bottom + dy)
                    liveRect = nr
                    frameParams.x = nr.left; frameParams.y = nr.top
                    runCatching { wm.updateViewLayout(frame, frameParams) }
                    panelParams.x = dPanelX + dx; panelParams.y = dPanelY + dy
                    runCatching { wm.updateViewLayout(panel, panelParams) }
                    lastLiveSamples = null
                    true
                }
                else -> true
            }
        }
        runLiveLoop()
    }

    private fun resizeLive(factor: Float) {
        val r = liveRect ?: return
        val density = resources.displayMetrics.density
        val cx = r.centerX(); val cy = r.centerY()
        val nw = (r.width() * factor).toInt().coerceAtLeast((120 * density).toInt())
        val nh = (r.height() * factor).toInt().coerceAtLeast((60 * density).toInt())
        val nr = Rect(cx - nw / 2, cy - nh / 2, cx + nw / 2, cy + nh / 2)
        liveRect = nr
        liveFrameParams?.let { it.x = nr.left; it.y = nr.top; it.width = nr.width(); it.height = nr.height()
            liveFrameView?.let { v -> runCatching { wm.updateViewLayout(v, it) } } }
        lastLiveSamples = null; lastLiveText = ""
    }

    private fun imageSamples(bmp: Bitmap): IntArray {
        val n = 24
        val out = IntArray(n * n)
        var i = 0
        for (gy in 0 until n) for (gx in 0 until n) {
            val x = (gx * bmp.width / n).coerceIn(0, bmp.width - 1)
            val y = (gy * bmp.height / n).coerceIn(0, bmp.height - 1)
            val p = bmp.getPixel(x, y)
            out[i++] = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
        }
        return out
    }

    private fun runLiveLoop() {
        val startedAt = System.currentTimeMillis()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        liveJob = scope.launch {
            var failures = 0
            while (isActive) {
                if (livePaused) { delay(500); continue }
                if (System.currentTimeMillis() - startedAt > 15 * 60 * 1000L) {
                    Toast.makeText(this@FloatingTranslateService,
                        "Live arrêté après 15 min (batterie). Relance-le depuis la bulle.", Toast.LENGTH_LONG).show()
                    stopLive(); break
                }
                if (!pm.isInteractive) { delay(2000); continue }
                val rect = liveRect ?: break
                val density = resources.displayMetrics.density
                val inset = (5 * density).toInt()
                val crop = Rect(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                // Anti-loop: hide our overlays if the panel overlaps the captured zone
                val pp = livePanelParams
                val panelOverlaps = pp != null && Rect(pp.x, pp.y, pp.x + pp.width, pp.y + 400).intersect(Rect(crop))
                if (panelOverlaps) {
                    livePanelView?.visibility = View.INVISIBLE
                    liveFrameView?.visibility = View.INVISIBLE
                    delay(80)
                }
                val bitmap = try {
                    withContext(Dispatchers.IO) { capturer?.captureRegion(crop) }
                } catch (_: Exception) { null }
                if (panelOverlaps) {
                    livePanelView?.visibility = View.VISIBLE
                    liveFrameView?.visibility = View.VISIBLE
                }
                if (bitmap == null) {
                    failures++
                    if (failures >= 5) {
                        liveBadgeView?.text = "● Live · capture impossible"
                        liveTextView?.text = "Impossible de capturer l'écran (zone protégée ?). Arrête puis relance le Live."
                        break
                    }
                    delay(1500); continue
                }
                failures = 0
                try {
                    val samples = withContext(Dispatchers.Default) { imageSamples(bitmap) }
                    val prev = lastLiveSamples
                    val unchanged = prev != null && prev.size == samples.size &&
                        prev.indices.sumOf { abs(prev[it] - samples[it]) }.toDouble() / prev.size < 4.0
                    if (!unchanged) {
                        lastLiveSamples = samples
                        val ocrOut = withContext(Dispatchers.Default) { ocr.recognize(bitmap, prefs.ocrScript) }
                        val text = ocrOut.fullText.replace(Regex("\\s+"), " ").trim()
                        when {
                            text.isBlank() -> {
                                liveBadgeView?.text = "● Live · aucun texte dans le cadre"
                                if (lastLiveText.isNotEmpty()) liveTextView?.text = "Aucun texte dans le cadre."
                                lastLiveText = ""
                            }
                            text == lastLiveText -> { /* same text: no network call */ }
                            else -> {
                                val tr = withContext(Dispatchers.IO) {
                                    translator.translate(text, prefs.targetLang,
                                        smartAutoFlip = prefs.smartAutoFlip, secondaryLang = prefs.secondaryLang)
                                }
                                lastLiveText = text
                                val arrow = if (tr.autoFlipped) "⇄" else "→"
                                liveBadgeView?.text = "● Live · ${tr.detectedSource.uppercase()} $arrow ${tr.targetLang.uppercase()} · ${tr.provider}"
                                liveTextView?.text = tr.translatedText
                            }
                        }
                    }
                } catch (e: Exception) {
                    liveBadgeView?.text = "● Live · erreur réseau"
                    liveTextView?.text = e.message ?: "Erreur de traduction, nouvel essai…"
                    delay(2000)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
                delay(1500)
            }
        }
    }

    private fun stopLive() {
        liveJob?.cancel(); liveJob = null
        removeOverlay(liveFrameView).also { liveFrameView = null }
        removeOverlay(livePanelView).also { livePanelView = null }
        liveFrameParams = null; livePanelParams = null; liveRect = null
        liveBadgeView = null; liveTextView = null; livePauseBtn = null
        livePaused = false; lastLiveSamples = null; lastLiveText = ""
    }


    // ---------- Magnifier mode (webtoon loupe, light, no AI) ----------
    private fun startMagnifier() {
        stopMagnifier()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val view = MagnifierOverlayView(this,
            onLensActivate = { _, _ ->
                magnifierView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                refreshMagnifierCapture() // fresh capture of the page as it is now
            },
            onZoomChanged = { z -> magnifierZoom = z; prefs.magnifierZoom = z; updateMagnifierZoomLabel() },
            onDoubleTapExit = { stopMagnifier(); Toast.makeText(this, "Loupe fermée", Toast.LENGTH_SHORT).show(); scheduleBubbleDim() },
            onScrollStart = { x, y -> startScrollForwarding(x, y) },
            onScrollMove = { x, y, t -> forwardScrollMove(x, y, t) },
            onScrollEnd = { x, y, vx, vy, cancelled -> endScrollForwarding(x, y, vx, vy, cancelled) }
        )
        view.alpha = 1f
        view.setLayerType(View.LAYER_TYPE_NONE, null) // 0.2.7: no HW layer alpha compositing for lens
        magnifierZoom = prefs.magnifierZoom
        view.zoom = magnifierZoom
        view.activationDelayMs = prefs.magnifierDelayMs
        view.diameterDp = prefs.magnifierDiameterDp
        view.offsetDp = prefs.magnifierOffsetDp
        view.opacityProvider = { prefs.magnifierOpacityPercent }
        view.opacityPercent = prefs.magnifierOpacityPercent
        // 0.3.0: while the lens/preview is visible the window must be
        // touchable, otherwise Android caps its alpha at 0.8
        // (FLAG_NOT_TOUCHABLE + TYPE_APPLICATION_OVERLAY) and the page
        // ghosts through at any opacity setting. Hidden: restore the
        // mode default so scroll passes through again.
        view.onLensVisibleChanged = { visible ->
            if (visible) setMagnifierWindowsTouchable(true)
            else setMagnifierWindowsTouchable(magnifierDefaultTouchable())
        }
        magnifierView = view
        val nativeScroll = prefs.magnifierNativeScroll
        interceptHealthy = false; interceptFallback = false
        interceptDelegating = false; interceptSyntheticStarted = false
        magnifierUseIntercept = !nativeScroll && Build.VERSION.SDK_INT >= 30 &&
            LoupeAccessibilityService.isEnabled
        val viewParams = fullScreenOverlayParams(focusable = false).apply {
            alpha = 1f // window alpha must never fade the lens
            // Native mode: page scroll is 100% native.
            // Intercept mode: overlay never eats touches either; the real
            // thumb stream arrives via the accessibility service and the
            // GitHubGestureEngine replays it underneath. This avoids the old
            // FLAG_NOT_TOUCHABLE toggle that cut the real touch stream.
            if (nativeScroll || magnifierUseIntercept) {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
        }
        magnifierParams = viewParams
        wm.addView(view, viewParams)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(dp(350), ViewGroup.LayoutParams.WRAP_CONTENT)
            setBackgroundResource(R.drawable.bg_glass_card)
            setPadding(dp(10), dp(6), dp(10), dp(6)); elevation = 12 * density
        }
        fun btn(label: String): TextView = TextView(this).apply {
            text = label; textSize = 15f; setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_pill_button)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.leftMargin = dp(6); layoutParams = lp
        }
        val title = TextView(this).apply {
            text = "🔍 Loupe"; textSize = 14f; setTextColor(Color.rgb(125, 211, 252))
            setPadding(dp(4), 0, dp(2), 0)
        }
        val minus = btn("−"); val plus = btn("+"); val quit = btn("✕ Quitter")
        val minimize = btn("—").apply { contentDescription = "Minimiser le volet Loupe" }
        val zoomLabel = TextView(this).apply {
            textSize = 14f; setTextColor(Color.WHITE); setPadding(dp(8), 0, dp(2), 0)
        }
        magnifierZoomLabel = zoomLabel
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row1.addView(title); row1.addView(minus); row1.addView(zoomLabel); row1.addView(plus); row1.addView(minimize); row1.addView(quit)
        bar.addView(row1)
        val modeLabel = TextView(this).apply {
            textSize = 12f; setTextColor(Color.rgb(148, 163, 184)); setPadding(dp(4), dp(6), 0, 0)
            text = if (nativeScroll) "Mode : Scroll natif (zéro latence) — page tactile normale, loupe depuis la pastille 🔍"
                   else "Mode : Appui partout (accessibilité) — maintien sur la page, scroll transmis"
        }
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        modeRow.addView(btn(if (nativeScroll) "✓ Scroll natif" else "Scroll natif").apply {
            textSize = 12f; setOnClickListener { if (!prefs.magnifierNativeScroll) { prefs.magnifierNativeScroll = true; startMagnifier() } }
        })
        modeRow.addView(btn(if (nativeScroll) "Appui partout" else "✓ Appui partout").apply {
            textSize = 12f; setOnClickListener { if (prefs.magnifierNativeScroll) { prefs.magnifierNativeScroll = false; startMagnifier() } }
        })
        bar.addView(modeLabel); bar.addView(modeRow)
        val diagnosticLabel = TextView(this).apply {
            textSize = 11f; setTextColor(Color.rgb(100, 116, 139)); setPadding(dp(4), dp(4), 0, 0)
            text = "Diagnostic loupe v0.3.0 · opacité lue ${prefs.magnifierOpacityPercent} %"
        }
        magnifierDiagnosticLabel = diagnosticLabel
        bar.addView(diagnosticLabel)
        val delayLabel = TextView(this).apply { textSize = 12f; setTextColor(Color.rgb(148, 163, 184)); setPadding(dp(4), dp(6), 0, 0) }
        fun delayText(ms: Int) = if (ms <= 0) "Délai loupe : Immédiat (grâce scroll 0,2 s)" else "Délai loupe : ${String.format("%.1f", ms / 1000f)} s — glisser avant = défiler"
        val seek = SeekBar(this).apply { max = 20; progress = prefs.magnifierDelayMs / 100 }
        fun setDelay(ms: Int) {
            prefs.magnifierDelayMs = ms; magnifierView?.activationDelayMs = ms
            delayLabel.text = delayText(ms); seek.progress = ms / 100
        }
        delayLabel.text = delayText(prefs.magnifierDelayMs)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf("Immédiat" to 0, "0,3 s" to 300, "0,6 s" to 600, "1 s" to 1000).forEach { (label, ms) ->
            row2.addView(btn(label).apply { textSize = 12f; setOnClickListener { setDelay(ms) } })
        }
        bar.addView(delayLabel); bar.addView(row2); bar.addView(seek)
        val sizeLabel = TextView(this).apply {
            textSize = 12f; setTextColor(Color.rgb(148, 163, 184)); setPadding(dp(4), dp(4), 0, 0)
            text = "Taille du cercle loupe : Ø ${prefs.magnifierDiameterDp}"
        }
        val sizeSeek = SeekBar(this).apply {
            max = 24; progress = (prefs.magnifierDiameterDp - 180) / 10
        }
        val hidePreview = Runnable { magnifierView?.hideDiameterPreview() }
        sizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val d = 180 + progress * 10
                prefs.magnifierDiameterDp = d
                magnifierView?.diameterDp = d
                sizeLabel.text = "Taille du cercle loupe : Ø $d"
                mainHandler.removeCallbacks(hidePreview)
                magnifierView?.showDiameterPreview()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {
                mainHandler.removeCallbacks(hidePreview)
                magnifierView?.showDiameterPreview()
            }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                mainHandler.postDelayed(hidePreview, 900)
            }
        })
        bar.addView(sizeLabel); bar.addView(sizeSeek)
        val offsetLabel = TextView(this).apply {
            textSize = 12f; setTextColor(Color.rgb(148, 163, 184)); setPadding(dp(4), dp(4), 0, 0)
            text = "Hauteur loupe au-dessus du pouce : ${prefs.magnifierOffsetDp}"
        }
        val offsetSeek = SeekBar(this).apply {
            max = 28; progress = (prefs.magnifierOffsetDp - 84) / 4
        }
        offsetSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val o = 84 + progress * 4
                prefs.magnifierOffsetDp = o
                magnifierView?.offsetDp = o
                offsetLabel.text = "Hauteur loupe au-dessus du pouce : $o"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        bar.addView(offsetLabel); bar.addView(offsetSeek)
        val opacityLabel = TextView(this).apply {
            textSize = 12f; setTextColor(Color.rgb(148, 163, 184)); setPadding(dp(4), dp(4), 0, 0)
            text = "Opacité de la loupe : ${prefs.magnifierOpacityPercent} %"
        }
        val opacitySeek = SeekBar(this).apply {
            max = 32; progress = (prefs.magnifierOpacityPercent - 40) / 5
        }
        opacitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val o = 40 + progress * 5
                prefs.magnifierOpacityPercent = o
                magnifierView?.opacityPercent = o
                opacityLabel.text = "Opacité de la loupe : $o %"
                setMagnifierDiagnostic("réglage opacité")
                mainHandler.removeCallbacks(hidePreview)
                magnifierView?.showDiameterPreview()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {
                mainHandler.removeCallbacks(hidePreview)
                magnifierView?.showDiameterPreview()
            }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                mainHandler.postDelayed(hidePreview, 900)
            }
        })
        bar.addView(opacityLabel); bar.addView(opacitySeek)
        if (!nativeScroll && !LoupeAccessibilityService.isEnabled) {
            val a11yHint = TextView(this).apply {
                text = "⚠ Scroll sous la loupe : active « Gaïa Translate » dans Accessibilité (ne lit pas le contenu)."
                textSize = 12f; setTextColor(Color.rgb(252, 211, 77)); setPadding(dp(4), dp(6), dp(4), dp(2))
            }
            bar.addView(a11yHint)
            bar.addView(btn("Activer le scroll (Accessibilité)").apply {
                textSize = 13f
                setOnClickListener {
                    runCatching {
                        startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    Toast.makeText(this@FloatingTranslateService,
                        "Accessibilité → Applications installées → Gaïa Translate → Activer. Puis reviens au webtoon, la loupe reste active.",
                        Toast.LENGTH_LONG).show()
                }
            })
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) { val ms = progress * 100; prefs.magnifierDelayMs = ms; magnifierView?.activationDelayMs = ms; delayLabel.text = delayText(ms) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        minus.setOnClickListener { setMagnifierZoom(magnifierZoom - 0.5f) }
        plus.setOnClickListener { setMagnifierZoom(magnifierZoom + 0.5f) }
        quit.setOnClickListener {
            stopMagnifier(); Toast.makeText(this, "Loupe fermée", Toast.LENGTH_SHORT).show(); scheduleBubbleDim()
        }
        val barParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(44) }
        magnifierToolbar = bar
        magnifierToolbarParams = barParams
        wm.addView(bar, barParams)
        minimize.setOnClickListener { setMagnifierToolbarMinimized(true) }
        showMagnifierPastille()
        applyMagnifierToolbarState()
        updateMagnifierZoomLabel()
        bringBubbleToFront()
        // Pastille must stay topmost: if the bubble overlaps it, the bubble
        // would eat the hold that activates the lens.
        magnifierPastille?.let { pv -> magnifierPastilleParams?.let { pp ->
            runCatching { wm.removeView(pv); wm.addView(pv, pp) }
            applyMagnifierToolbarState()
        } }
        updateTouchInterception()
        val delayTxt = if (prefs.magnifierDelayMs <= 0) "presque immédiatement" else "après ${String.format("%.1f", prefs.magnifierDelayMs / 1000f)} s"
        Toast.makeText(this,
            if (nativeScroll) "Loupe Scroll natif : défile normalement (zéro latence), maintiens la pastille 🔍 ($delayTxt) puis glisse-la sur le texte, relâche pour fermer. Tap pastille = volet, glisser vite = déplacer la pastille."
            else if (magnifierUseIntercept && !prefs.magnifierToolbarMinimized)
                "Loupe Appui partout v2 : minimise le volet (—) pour activer le scroll délégué au tactile natif (repli GitHub si besoin), puis glisse pour défiler et reste appuyé ($delayTxt) pour la loupe au-dessus du pouce."
            else "Loupe Appui partout : glisse pour défiler, reste appuyé ($delayTxt) pour la loupe au-dessus du pouce, relâche pour re-défiler. Tap pastille = volet, appui long pastille = quitter.",
            Toast.LENGTH_LONG).show()
        // No pre-capture: the page will scroll, so capture fresh at lens activation.
    }

    // ---------- Android 14+ intercepted thumb + GitHubGestureEngine ----------
    private fun setMagnifierDiagnostic(text: String) {
        magnifierDiagnostic = "Diagnostic loupe v0.3.0 · opacité lue ${prefs.magnifierOpacityPercent} % · $text"
        magnifierDiagnosticLabel?.text = magnifierDiagnostic
        magnifierPastille?.contentDescription = magnifierDiagnostic
    }

    private fun fallbackToLegacyMagnifier(reason: String) {
        if (interceptFallback) return
        interceptFallback = true
        interceptHealthy = false
        magnifierUseIntercept = false
        mainHandler.removeCallbacks(interceptWatchdog)
        mainHandler.removeCallbacks(interceptDelegationCheck)
        mainHandler.removeCallbacks(interceptActivateRunnable)
        mainHandler.removeCallbacks(interceptPastilleLongPress)
        interceptState = InterceptState.IDLE
        magnifierView?.deactivateLens()
        LoupeAccessibilityService.instance?.let { a11y ->
            a11y.gestureCancel()
            a11y.setTouchscreenInterception(false)
            a11y.motionListener = null
            a11y.touchStateListener = null
        }
        // Legacy overlay path must receive the thumb again.
        if (!prefs.magnifierNativeScroll) setMagnifierWindowsTouchable(true)
        setMagnifierDiagnostic("repli ancien chemin ($reason)")
        Toast.makeText(this,
            "Loupe : interception inactive, repli automatique sur l'ancien scroll. Tu peux scroller.",
            Toast.LENGTH_LONG).show()
    }

    private fun updateTouchInterception() {
        val a11y = LoupeAccessibilityService.instance
        val shouldIntercept = magnifierUseIntercept && !interceptFallback &&
            magnifierView != null && prefs.magnifierToolbarMinimized && a11y != null
        if (a11y == null) {
            if (magnifierUseIntercept && prefs.magnifierToolbarMinimized) {
                fallbackToLegacyMagnifier("service accessibilité absent")
            }
            return
        }
        if (shouldIntercept) {
            setMagnifierWindowsTouchable(false)
            a11y.motionListener = { event -> handleInterceptedMotion(event) }
            a11y.touchStateListener = { state ->
                if (state == 4) { // STATE_DELEGATING
                    interceptDelegating = true
                    mainHandler.removeCallbacks(interceptDelegationCheck)
                    setMagnifierDiagnostic("scroll délégué au tactile natif")
                }
            }
            val ok = a11y.setTouchscreenInterception(true)
            if (!ok) {
                fallbackToLegacyMagnifier(a11y.diagnostic)
            } else {
                setMagnifierDiagnostic("interception active, en attente du premier toucher")
                mainHandler.removeCallbacks(interceptWatchdog)
                if (!interceptHealthy) mainHandler.postDelayed(interceptWatchdog, 12_000L)
            }
        } else {
            mainHandler.removeCallbacks(interceptWatchdog)
            mainHandler.removeCallbacks(interceptDelegationCheck)
            mainHandler.removeCallbacks(interceptActivateRunnable)
            mainHandler.removeCallbacks(interceptPastilleLongPress)
            interceptState = InterceptState.IDLE
            a11y.setTouchscreenInterception(false)
            a11y.motionListener = null
            a11y.touchStateListener = null
            // Toolbar open in Appui partout: legacy overlay receives touches.
            // Minimized fallback: same. Native scroll: overlay stays inert.
            setMagnifierWindowsTouchable(!prefs.magnifierNativeScroll)
            if (!prefs.magnifierToolbarMinimized) {
                setMagnifierDiagnostic("volet ouvert, interception coupée")
            }
        }
    }

    private fun pointInView(view: View?, x: Float, y: Float): Boolean {
        if (view == null || view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return x >= loc[0] && x < loc[0] + view.width &&
            y >= loc[1] && y < loc[1] + view.height
    }

    private fun handleInterceptedMotion(event: MotionEvent) {
        if (!interceptHealthy) {
            interceptHealthy = true
            mainHandler.removeCallbacks(interceptWatchdog)
            setMagnifierDiagnostic("flux tactile reçu, interception OK")
        }
        val a11y = LoupeAccessibilityService.instance ?: return
        val density = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                interceptDownX = event.rawX; interceptDownY = event.rawY
                interceptX = event.rawX; interceptY = event.rawY
                interceptLastX = event.rawX; interceptLastY = event.rawY
                interceptDownAt = event.eventTime; interceptLastAt = event.eventTime
                interceptVelX = 0f; interceptVelY = 0f
                interceptPastilleMoved = false
                interceptDelegating = false; interceptSyntheticStarted = false
                if (pointInView(magnifierPastille, event.rawX, event.rawY)) {
                    interceptState = InterceptState.PASTILLE
                    interceptPastilleInitX = magnifierPastilleParams?.x ?: 0
                    interceptPastilleInitY = magnifierPastilleParams?.y ?: 0
                    mainHandler.postDelayed(interceptPastilleLongPress, 650L)
                } else {
                    interceptState = InterceptState.PENDING
                    val delay = if (prefs.magnifierDelayMs <= 0) 180L
                        else prefs.magnifierDelayMs.toLong()
                    mainHandler.postDelayed(interceptActivateRunnable, delay)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (interceptState == InterceptState.LENS && event.pointerCount >= 2) {
                    interceptState = InterceptState.PINCH
                    pinchStartDist = kotlin.math.hypot(
                        event.getX(1) - event.getX(0), event.getY(1) - event.getY(0)
                    ).coerceAtLeast(1f)
                    pinchStartZoom = magnifierZoom
                } else if (interceptState == InterceptState.PENDING) {
                    mainHandler.removeCallbacks(interceptActivateRunnable)
                    interceptState = InterceptState.IDLE
                }
            }
            MotionEvent.ACTION_MOVE -> {
                // Historical samples first, as in the overlay path: no lost
                // 120 Hz points before they enter the GitHub pump.
                if (event.pointerCount == 1 &&
                    (interceptState == InterceptState.PENDING ||
                        interceptState == InterceptState.SCROLLING)) {
                    for (i in 0 until event.historySize) {
                        handleInterceptMove(
                            event.getHistoricalX(i) + (event.rawX - event.x),
                            event.getHistoricalY(i) + (event.rawY - event.y),
                            event.getHistoricalEventTime(i), a11y, density
                        )
                    }
                }
                handleInterceptMove(event.rawX, event.rawY, event.eventTime, a11y, density)
                if (interceptState == InterceptState.PINCH && event.pointerCount >= 2) {
                    val dist = kotlin.math.hypot(
                        event.getX(1) - event.getX(0), event.getY(1) - event.getY(0)
                    ).coerceAtLeast(1f)
                    setMagnifierZoom(pinchStartZoom * dist / pinchStartDist)
                    magnifierView?.moveLensTo(event.rawX, event.rawY)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                mainHandler.removeCallbacks(interceptActivateRunnable)
                mainHandler.removeCallbacks(interceptPastilleLongPress)
                when (interceptState) {
                    InterceptState.PENDING -> {
                        if (!cancelled && event.eventTime - interceptDownAt < 450L) {
                            a11y.gestureTap(interceptDownX, interceptDownY)
                        }
                    }
                    InterceptState.SCROLLING -> {
                        mainHandler.removeCallbacks(interceptDelegationCheck)
                        if (interceptSyntheticStarted) {
                            val dm = resources.displayMetrics
                            a11y.gestureEnd(
                                interceptVelX, interceptVelY,
                                dm.widthPixels.toFloat(), dm.heightPixels.toFloat()
                            )
                        }
                        magnifierBitmap?.let { if (!it.isRecycled) it.recycle() }
                        magnifierBitmap = null
                        magnifierView?.screenBitmap = null
                    }
                    InterceptState.LENS, InterceptState.PINCH -> magnifierView?.deactivateLens()
                    InterceptState.PASTILLE -> {
                        if (!cancelled && !interceptPastilleMoved) {
                            setMagnifierToolbarMinimized(false)
                        } else if (interceptPastilleMoved) {
                            val dm = resources.displayMetrics
                            magnifierPastilleParams?.let { p ->
                                prefs.magnifierPastilleXFraction =
                                    p.x.toFloat() / dm.widthPixels
                                prefs.magnifierPastilleYFraction =
                                    p.y.toFloat() / dm.heightPixels
                            }
                        }
                    }
                    InterceptState.IDLE -> { }
                }
                interceptState = InterceptState.IDLE
            }
        }
    }

    private fun handleInterceptMove(
        x: Float, y: Float, eventTime: Long,
        a11y: LoupeAccessibilityService, density: Float
    ) {
        val dtMs = (eventTime - interceptLastAt).coerceIn(1L, 80L)
        if (interceptLastAt > 0L) {
            val alpha = (dtMs / (dtMs + 24f)).coerceIn(0.2f, 0.75f)
            interceptVelX += (((x - interceptLastX) * 1000f / dtMs) - interceptVelX) * alpha
            interceptVelY += (((y - interceptLastY) * 1000f / dtMs) - interceptVelY) * alpha
        }
        interceptLastX = x; interceptLastY = y; interceptLastAt = eventTime
        interceptX = x; interceptY = y
        when (interceptState) {
            InterceptState.PENDING -> {
                if (kotlin.math.hypot(x - interceptDownX, y - interceptDownY) > 6f * density) {
                    mainHandler.removeCallbacks(interceptActivateRunnable)
                    interceptState = InterceptState.SCROLLING
                    if (a11y.requestDelegating()) {
                        // Native pipeline takes this exact gesture. Verify the
                        // state shortly; GitHub engine only if unconfirmed.
                        mainHandler.removeCallbacks(interceptDelegationCheck)
                        mainHandler.postDelayed(interceptDelegationCheck, 150L)
                    } else if (a11y.gestureBegin(interceptDownX, interceptDownY)) {
                        interceptSyntheticStarted = true
                        a11y.gestureMove(x, y, eventTime)
                        setMagnifierDiagnostic("délégation refusée, moteur GitHub actif")
                    } else {
                        fallbackToLegacyMagnifier("scroll impossible à transmettre")
                    }
                }
            }
            InterceptState.SCROLLING -> {
                if (interceptSyntheticStarted) a11y.gestureMove(x, y, eventTime)
            }
            InterceptState.LENS -> magnifierView?.moveLensTo(x, y)
            InterceptState.PASTILLE -> {
                val dx = (x - interceptDownX).toInt()
                val dy = (y - interceptDownY).toInt()
                if (abs(dx) > 14 * density || abs(dy) > 14 * density) {
                    interceptPastilleMoved = true
                    mainHandler.removeCallbacks(interceptPastilleLongPress)
                }
                if (interceptPastilleMoved) {
                    val dm = resources.displayMetrics
                    val size = magnifierPastille?.width ?: (46 * density).toInt()
                    magnifierPastilleParams?.let { p ->
                        p.x = (interceptPastilleInitX + dx).coerceIn(0, dm.widthPixels - size)
                        p.y = (interceptPastilleInitY + dy)
                            .coerceIn((24 * density).toInt(), dm.heightPixels - size)
                        magnifierPastille?.let { v ->
                            runCatching { wm.updateViewLayout(v, p) }
                        }
                    }
                }
            }
            else -> { }
        }
    }

    // ---------- Scroll forwarding under the magnifier overlay ----------
    /** Touchable when no lens is shown: legacy overlay yes, native/intercept no. */
    private fun magnifierDefaultTouchable(): Boolean =
        !prefs.magnifierNativeScroll &&
            !(magnifierUseIntercept && prefs.magnifierToolbarMinimized && !interceptFallback)

    private fun setMagnifierWindowsTouchable(touchable: Boolean) {
        fun apply(view: View?, params: WindowManager.LayoutParams?) {
            if (view == null || params == null) return
            params.flags = if (touchable)
                params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else
                params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            params.alpha = 1f; params.dimAmount = 0f; params.format = PixelFormat.TRANSLUCENT
            view.alpha = 1f; view.setLayerType(View.LAYER_TYPE_NONE, null); view.background = null
            runCatching { wm.updateViewLayout(view, params) }
        }
        // Only the full-screen overlay toggles: fewer window updates, and the
        // small toolbar/pastille/bubble stay usable. The synthesized gesture
        // starts where the real finger is (on the overlay, not on them).
        apply(magnifierView, magnifierParams)
    }

    private fun startScrollForwarding(x: Float, y: Float): Boolean {
        val a11y = LoupeAccessibilityService.instance
        if (a11y == null) {
            val now = System.currentTimeMillis()
            if (now - scrollUnavailableToastAt > 8000) {
                scrollUnavailableToastAt = now
                Toast.makeText(this,
                    "Scroll sous la loupe indisponible : active Gaïa Translate dans Accessibilité (bouton dans la barre Loupe). La loupe par appui maintenu marche quand même.",
                    Toast.LENGTH_LONG).show()
            }
            return false
        }
        mainHandler.removeCallbacks(restoreTouchableRunnable)
        scrollForwarding = true
        scrollLastX = x; scrollLastY = y
        scrollPendingX = x; scrollPendingY = y
        scrollLastDispatchAt = 0L; scrollScheduledEndAt = 0L; scrollLastEventTime = 0L
        mainHandler.removeCallbacks(scrollFlushRunnable)
        scrollVelocityX = 0f; scrollVelocityY = 0f; scrollLastMoveAt = 0L
        a11y.resetStrokeChain()
        // Our windows must not eat the synthesized gesture.
        setMagnifierWindowsTouchable(false)
        return true
    }

    private fun forwardScrollMove(x: Float, y: Float, eventTime: Long) {
        if (!scrollForwarding) return
        // Velocity from the event's own timestamps (historical samples keep
        // theirs), 24 ms rolling window feel via time-weighted smoothing.
        if (scrollLastEventTime > 0L) {
            val dtMs = (eventTime - scrollLastEventTime).coerceIn(1L, 80L)
            val alpha = (dtMs / (dtMs + 24f)).coerceIn(0.2f, 0.75f)
            scrollVelocityX += (((x - scrollPendingX) * 1000f / dtMs) - scrollVelocityX) * alpha
            scrollVelocityY += (((y - scrollPendingY) * 1000f / dtMs) - scrollVelocityY) * alpha
        }
        scrollLastEventTime = eventTime
        scrollPendingX = x; scrollPendingY = y
        val now = android.os.SystemClock.uptimeMillis()
        val a11y = LoupeAccessibilityService.instance
        // Coalesce only while a segment is genuinely in flight (idea also
        // used by BrightControl, MIT): keep the LATEST point and flush it
        // the moment the in-flight segment ends, instead of queueing stale
        // intermediate points that replay the gesture with accumulated lag.
        if (now < scrollScheduledEndAt - 2 || (a11y != null && a11y.inFlight >= 3)) {
            mainHandler.removeCallbacks(scrollFlushRunnable)
            mainHandler.postDelayed(scrollFlushRunnable,
                (scrollScheduledEndAt - now).coerceIn(1L, 24L))
            return
        }
        dispatchScrollSegmentTo(x, y, willContinue = true)
    }

    private fun dispatchScrollSegmentTo(x: Float, y: Float, willContinue: Boolean) {
        val a11y = LoupeAccessibilityService.instance ?: return
        val now = android.os.SystemClock.uptimeMillis()
        val density = resources.displayMetrics.density
        val speed = kotlin.math.hypot(scrollVelocityX, scrollVelocityY)
        // Predict ahead by the dispatch+queue delay so the page lands where
        // the thumb already is, not where it was. Horizon grows with backlog.
        val backlogMs = (scrollScheduledEndAt - now).coerceIn(0L, 32L)
        val horizonSec = if (willContinue) (18L + backlogMs) / 1000f else 0.045f
        val cap = 120f * density
        val px = (x + (scrollVelocityX * horizonSec).coerceIn(-cap, cap))
            .coerceIn(0f, resources.displayMetrics.widthPixels.toFloat())
        val py = (y + (scrollVelocityY * horizonSec).coerceIn(-cap, cap))
            .coerceIn(0f, resources.displayMetrics.heightPixels.toFloat())
        val dist = kotlin.math.hypot(px - scrollLastX, py - scrollLastY)
        if (willContinue && dist < 2.5f * density) {
            // Too small to be worth a dispatch; flush soon if finger keeps moving.
            mainHandler.removeCallbacks(scrollFlushRunnable)
            mainHandler.postDelayed(scrollFlushRunnable, 8L)
            return
        }
        // Play the segment faster than real time (0.6x) with a 4 ms floor:
        // short segments keep the synthetic finger glued to the real one.
        val duration = if (willContinue) {
            if (speed > 1f) ((dist / speed) * 600f).toLong().coerceIn(4L, 14L) else 10L
        } else {
            // Lift while still moving fast so the app generates its own fling.
            if (speed > 900f * density) 16L else 28L
        }
        if (a11y.dispatchSegment(scrollLastX, scrollLastY, px, py, duration, willContinue)) {
            scrollLastX = px; scrollLastY = py; scrollLastDispatchAt = now
            scrollScheduledEndAt = maxOf(now, scrollScheduledEndAt) + duration
        }
    }

    private fun endScrollForwarding(x: Float, y: Float, vx: Float, vy: Float, cancelled: Boolean) {
        if (!scrollForwarding) return
        scrollForwarding = false
        mainHandler.removeCallbacks(scrollFlushRunnable)
        // Prefer the freshest velocity estimate.
        val evx = if (kotlin.math.abs(scrollVelocityX) > kotlin.math.abs(vx)) scrollVelocityX else vx
        val evy = if (kotlin.math.abs(scrollVelocityY) > kotlin.math.abs(vy)) scrollVelocityY else vy
        if (cancelled) {
            // Touch stream cut by the window-flag change: finish with a
            // decelerating fling extrapolated from thumb velocity.
            val density = resources.displayMetrics.density
            val w = resources.displayMetrics.widthPixels.toFloat()
            val h = resources.displayMetrics.heightPixels.toFloat()
            val endX = (x + evx * 0.22f).coerceIn(0f, w)
            val endY = (y + evy * 0.22f).coerceIn(0f, h)
            val ctrlX = (x + evx * 0.07f).coerceIn(0f, w)
            val ctrlY = (y + evy * 0.07f).coerceIn(0f, h)
            val dist = kotlin.math.hypot(endX - scrollLastX, endY - scrollLastY)
            if (dist > 20 * density) {
                LoupeAccessibilityService.instance?.dispatchFling(
                    scrollLastX, scrollLastY, ctrlX, ctrlY, endX, endY, 210)
                mainHandler.postDelayed(restoreTouchableRunnable, 170)
            } else {
                dispatchScrollSegmentTo(x, y, willContinue = false)
                mainHandler.postDelayed(restoreTouchableRunnable, 60)
            }
        } else {
            dispatchScrollSegmentTo(scrollPendingX, scrollPendingY, willContinue = false)
            mainHandler.postDelayed(restoreTouchableRunnable, 45)
        }
        magnifierBitmap?.let { if (!it.isRecycled) it.recycle() }
        magnifierBitmap = null
        magnifierView?.screenBitmap = null
    }

    private fun setMagnifierZoom(z: Float) {
        magnifierZoom = z.coerceIn(1.5f, 4f); prefs.magnifierZoom = magnifierZoom
        magnifierView?.zoom = magnifierZoom
        updateMagnifierZoomLabel()
    }
    private fun updateMagnifierZoomLabel() {
        magnifierZoomLabel?.text = "×${String.format("%.1f", magnifierZoom)}"
    }
    private fun bringBubbleToFront() {
        val b = bubbleView ?: return; val p = bubbleParams ?: return
        runCatching { wm.removeView(b); wm.addView(b, p) }
    }

    private fun refreshMagnifierCapture() {
        syncMagnifierOpacity()
        if (magnifierJob?.isActive == true) return
        // Fresh capture at lens activation (page may have scrolled since last time):
        // drop the stale bitmap first so the lens never shows the old page.
        magnifierBitmap?.let { if (!it.isRecycled) it.recycle() }
        magnifierBitmap = null
        magnifierView?.screenBitmap = null
        magnifierJob = scope.launch {
            // Anti-recursion: hide lens/toolbar/bubble briefly, capture full screen once,
            // then finger moves just re-crop this bitmap (fluid, no capture per move).
            magnifierView?.hideLens()
            magnifierToolbar?.visibility = View.INVISIBLE
            // CRITICAL (0.1.7 bug): in Scroll natif the finger is ON the pastille.
            // Hiding a touched overlay window makes Android deliver ACTION_CANCEL
            // to it, which ended the lens before the capture even finished
            // ("je reste appuyé, rien ne se passe"). Keep it visible then; it is
            // small and under the finger, so its presence in the bitmap is minor.
            if (!magnifierCaptureKeepPastille) magnifierPastille?.visibility = View.INVISIBLE
            bubbleView?.visibility = View.INVISIBLE
            delay(40)
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
            val bmp = try {
                withContext(Dispatchers.IO) { capturer?.captureRegion(Rect(0, 0, dm.widthPixels, dm.heightPixels)) }
            } catch (_: Exception) { null }
            magnifierCaptureKeepPastille = false
            applyMagnifierToolbarState()
            bubbleView?.visibility = View.VISIBLE
            magnifierView?.showLens()
            if (bmp != null && magnifierView != null) {
                bmp.setHasAlpha(false)
                val old = magnifierBitmap
                magnifierBitmap = bmp
                syncMagnifierOpacity()
                magnifierView?.screenBitmap = bmp
                if (old != null && old !== bmp && !old.isRecycled) old.recycle()
            } else if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    /** Push the persisted opacity into the lens view before any draw path. */
    private fun syncMagnifierOpacity() {
        magnifierView?.let { view ->
            view.opacityProvider = { prefs.magnifierOpacityPercent }
            view.opacityPercent = prefs.magnifierOpacityPercent
            view.invalidate()
        }
        forceMagnifierWindowOpaque(updateLayout = false)
    }

    /**
     * 0.2.7 audit: the lens is a separate full-screen overlay window.
     * Force every alpha that can fade it back to 1 on each update:
     * window alpha, dimAmount, view alpha, layer type, background.
     * Format stays TRANSLUCENT (OPAQUE would black out the whole screen
     * outside the circle); opacity itself is handled inside onDraw.
     */
    private fun forceMagnifierWindowOpaque(updateLayout: Boolean = true) {
        val view = magnifierView ?: return
        if (view.alpha != 1f) view.alpha = 1f
        view.setLayerType(View.LAYER_TYPE_NONE, null)
        view.background = null
        magnifierParams?.let { p ->
            p.alpha = 1f
            p.dimAmount = 0f
            p.format = PixelFormat.TRANSLUCENT
            if (updateLayout) runCatching { wm.updateViewLayout(view, p) }
        }
    }

    // ---------- Minimisable Loupe toolbar (pastille) ----------
    private fun applyMagnifierToolbarState() {
        syncMagnifierOpacity()
        val minimized = prefs.magnifierToolbarMinimized
        magnifierToolbar?.visibility = if (minimized) View.GONE else View.VISIBLE
        // Native mode: pastille is the lens handle, always visible. Accessibility: only when minimized.
        magnifierPastille?.visibility = if (minimized || prefs.magnifierNativeScroll) View.VISIBLE else View.GONE
        (magnifierPastille as? TextView)?.apply { text = "🔍"; textSize = 19f }
    }

    private fun setMagnifierToolbarMinimized(minimized: Boolean) {
        prefs.magnifierToolbarMinimized = minimized
        // Reopening retries interception next minimize; minimizing starts a
        // fresh health check. Fallback remains usable while minimized.
        interceptHealthy = false
        if (!minimized) {
            interceptFallback = false
            magnifierUseIntercept = !prefs.magnifierNativeScroll &&
                Build.VERSION.SDK_INT >= 30 && LoupeAccessibilityService.isEnabled
        }
        applyMagnifierToolbarState()
        updateTouchInterception()
        if (minimized) {
            Toast.makeText(this, "Volet minimisé · opacité loupe ${prefs.magnifierOpacityPercent} % · tap pastille = rouvrir, appui long = quitter.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMagnifierPastille() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val size = dp(46)
        val pastilleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(205, 15, 23, 42))
            setStroke(dp(1), Color.rgb(56, 189, 248))
        }
        val pastille = TextView(this).apply {
            text = "🔍"; textSize = 19f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = pastilleBg
            elevation = 12 * density
            contentDescription = "Rouvrir le volet Loupe"
        }
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels * prefs.magnifierPastilleXFraction).toInt()
                .coerceIn(0, dm.widthPixels - size)
            y = (dm.heightPixels * prefs.magnifierPastilleYFraction).toInt()
                .coerceIn(dp(36), dm.heightPixels - size - dp(24))
        }
        var downRawX = 0f; var downRawY = 0f; var initX = 0; var initY = 0
        var curRawX = 0f; var curRawY = 0f
        var moved = false; var longPressed = false; var lensActive = false
        val longPress = Runnable {
            if (!moved && !prefs.magnifierNativeScroll) {
                longPressed = true
                pastille.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                stopMagnifier()
                Toast.makeText(this, "Loupe fermée", Toast.LENGTH_SHORT).show()
                scheduleBubbleDim()
            }
        }
        fun setPastilleFeedback(holding: Boolean, active: Boolean) {
            // Immediate visual feedback on touch-down so a hold never feels dead.
            pastilleBg.setStroke(dp(if (active) 4 else if (holding) 3 else 1),
                if (active) Color.rgb(74, 222, 128) else Color.rgb(56, 189, 248))
            pastilleBg.setColor(Color.argb(if (holding || active) 240 else 205, 15, 23, 42))
            val target = if (active) 1.35f else if (holding) 1.22f else 1f
            pastille.animate().scaleX(target).scaleY(target).setDuration(90).start()
        }
        val activateLens = Runnable {
            if (prefs.magnifierNativeScroll && !moved && !lensActive) {
                lensActive = true
                setPastilleFeedback(holding = false, active = true)
                pastille.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                magnifierCaptureKeepPastille = true
                magnifierView?.activateLensAt(curRawX, curRawY)
            }
        }
        fun endLens() {
            setPastilleFeedback(holding = false, active = false)
            if (!lensActive) return
            lensActive = false
            magnifierView?.deactivateLens()
            params.x = initX; params.y = initY
            runCatching { wm.updateViewLayout(pastille, params) }
        }
        pastille.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX; downRawY = e.rawY; curRawX = e.rawX; curRawY = e.rawY
                    initX = params.x; initY = params.y
                    moved = false; longPressed = false; lensActive = false
                    if (prefs.magnifierNativeScroll) {
                        setPastilleFeedback(holding = true, active = false)
                        pastille.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val d = prefs.magnifierDelayMs
                        mainHandler.postDelayed(activateLens, if (d <= 0) 180L else d.toLong())
                    } else mainHandler.postDelayed(longPress, 650)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    curRawX = e.rawX; curRawY = e.rawY
                    if (lensActive) {
                        params.x = (e.rawX - size / 2).toInt().coerceIn(0, dm.widthPixels - size)
                        params.y = (e.rawY - size / 2).toInt().coerceIn(0, dm.heightPixels - size)
                        runCatching { wm.updateViewLayout(v, params) }
                        magnifierView?.moveLensTo(e.rawX, e.rawY)
                    } else {
                        val dx = (e.rawX - downRawX).toInt(); val dy = (e.rawY - downRawY).toInt()
                        // 14 dp (was 8): natural finger drift while holding must
                        // not silently cancel lens activation.
                        if (abs(dx) > dp(14) || abs(dy) > dp(14)) {
                            if (!moved) setPastilleFeedback(holding = false, active = false)
                            moved = true; mainHandler.removeCallbacks(longPress); mainHandler.removeCallbacks(activateLens)
                        }
                        if (moved) {
                            params.x = (initX + dx).coerceIn(0, dm.widthPixels - size)
                            params.y = (initY + dy).coerceIn(dp(24), dm.heightPixels - size)
                            runCatching { wm.updateViewLayout(v, params) }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPress); mainHandler.removeCallbacks(activateLens)
                    if (!lensActive) setPastilleFeedback(holding = false, active = false)
                    when {
                        lensActive -> { endLens(); true }
                        longPressed -> true
                        moved -> {
                            prefs.magnifierPastilleXFraction = params.x.toFloat() / dm.widthPixels
                            prefs.magnifierPastilleYFraction = params.y.toFloat() / dm.heightPixels
                            true
                        }
                        prefs.magnifierNativeScroll -> { setMagnifierToolbarMinimized(!prefs.magnifierToolbarMinimized); true }
                        else -> { setMagnifierToolbarMinimized(false); true }
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPress); mainHandler.removeCallbacks(activateLens); endLens(); true
                }
                else -> false
            }
        }
        magnifierPastille = pastille
        magnifierPastilleParams = params
        wm.addView(pastille, params)
    }

    private fun stopMagnifier() {
        magnifierJob?.cancel(); magnifierJob = null
        mainHandler.removeCallbacks(restoreTouchableRunnable)
        mainHandler.removeCallbacks(interceptActivateRunnable)
        mainHandler.removeCallbacks(interceptPastilleLongPress)
        mainHandler.removeCallbacks(interceptWatchdog)
        interceptState = InterceptState.IDLE
        LoupeAccessibilityService.instance?.let { a11y ->
            a11y.gestureCancel()
            a11y.setTouchscreenInterception(false)
            a11y.motionListener = null
            a11y.touchStateListener = null
        }
        magnifierUseIntercept = false
        interceptHealthy = false; interceptFallback = false
        scrollForwarding = false
        // Restore bubble touchability even if we stop mid-scroll-forwarding.
        bubbleParams?.let { p ->
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            bubbleView?.let { v -> runCatching { wm.updateViewLayout(v, p) } }
        }
        removeOverlay(magnifierView).also { magnifierView = null }
        removeOverlay(magnifierToolbar).also { magnifierToolbar = null }
        removeOverlay(magnifierPastille).also { magnifierPastille = null }
        magnifierParams = null; magnifierToolbarParams = null; magnifierPastilleParams = null
        magnifierZoomLabel = null; magnifierDiagnosticLabel = null
        magnifierBitmap?.let { if (!it.isRecycled) it.recycle() }; magnifierBitmap = null
    }

    private fun scheduleBubbleDim() {
        mainHandler.removeCallbacks(dimBubbleRunnable)
        mainHandler.postDelayed(dimBubbleRunnable, 2800)
    }

    private fun openRegionSelector(liveMode: Boolean = false) {
        removeOverlay(resultCardView).also { resultCardView = null }
        removeOverlay(inPlaceOverlay).also { inPlaceOverlay = null }
        removeOverlay(selectOverlay).also { selectOverlay = null }
        bubbleView?.visibility = View.INVISIBLE

        val selector = RegionSelectOverlayView(
            context = this,
            onRegionSelected = { rect ->
                removeOverlay(selectOverlay).also { selectOverlay = null }
                if (liveMode) startLive(rect) else processSelectedRegion(rect)
            },
            onCancelled = {
                removeOverlay(selectOverlay).also { selectOverlay = null }
                bubbleView?.visibility = View.VISIBLE
                scheduleBubbleDim()
            }
        )

        val params = fullScreenOverlayParams(focusable = true)
        selectOverlay = selector
        wm.addView(selector, params)
    }

    private fun processSelectedRegion(region: Rect) {
        scope.launch {
            val t0 = System.currentTimeMillis()
            // Allow SurfaceFlinger ~75ms to clear selector overlay cleanly before grabbing 1 frame
            delay(75)

            val bitmap = withContext(Dispatchers.IO) {
                capturer?.captureRegion(region)
            }
            bubbleView?.visibility = View.VISIBLE
            scheduleBubbleDim()

            if (bitmap == null) {
                Toast.makeText(
                    this@FloatingTranslateService,
                    "Impossible de capturer l'image de l'écran.",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            try {
                if (OcrProcessor.isSolidBlackFrame(bitmap)) {
                    showResultCard(
                        anchor = region,
                        badge = "Zone protégée",
                        translated = "Contenu illisible (zone noire).\nCette application est peut-être protégée contre la capture (FLAG_SECURE / DRM).",
                        original = "",
                        detectedLang = "vi",
                        targetLang = prefs.targetLang,
                        meta = "",
                        canInPlace = false
                    )
                    return@launch
                }

                val ocrOutput = withContext(Dispatchers.Default) {
                    ocr.recognize(bitmap, prefs.ocrScript)
                }

                if (ocrOutput.fullText.isBlank()) {
                    showResultCard(
                        anchor = region,
                        badge = "Aucun texte trouvé",
                        translated = "Aucun texte reconnu dans la zone sélectionnée. Essaie une zone plus large ou change le moteur OCR (chinois/japonais/coréen) dans l'application.",
                        original = "",
                        detectedLang = "vi",
                        targetLang = prefs.targetLang,
                        meta = ocrOutput.engineLabel,
                        canInPlace = false
                    )
                    return@launch
                }

                val target = prefs.targetLang
                val secondary = prefs.secondaryLang
                val autoFlip = prefs.smartAutoFlip

                val translatedBlocks = withContext(Dispatchers.IO) {
                    if (ocrOutput.blocks.isNotEmpty() && ocrOutput.blocks.size <= 14) {
                        ocrOutput.blocks.map { blk ->
                            async {
                                val res = translator.translate(
                                    text = blk.text,
                                    targetLang = target,
                                    smartAutoFlip = autoFlip,
                                    secondaryLang = secondary
                                )
                                Triple(blk, res, Rect(
                                    region.left + blk.rect.left,
                                    region.top + blk.rect.top,
                                    region.left + blk.rect.right,
                                    region.top + blk.rect.bottom
                                ))
                            }
                        }.awaitAll()
                    } else {
                        emptyList()
                    }
                }

                val fullTranslated: String
                val detectedSrc: String
                val finalTarget: String
                val flipped: Boolean

                if (translatedBlocks.isNotEmpty()) {
                    fullTranslated = translatedBlocks.joinToString("\n") { it.second.translatedText }
                    val first = translatedBlocks.first().second
                    detectedSrc = first.detectedSource
                    finalTarget = first.targetLang
                    flipped = first.autoFlipped
                    lastInPlaceBlocks = translatedBlocks.map { (blk, res, screenRect) ->
                        InPlaceTranslatedBlock(screenRect, res.translatedText, blk.bgColor, blk.fgColor)
                    }
                } else {
                    val tr = withContext(Dispatchers.IO) {
                        translator.translate(
                            text = ocrOutput.fullText,
                            targetLang = target,
                            smartAutoFlip = autoFlip,
                            secondaryLang = secondary
                        )
                    }
                    fullTranslated = tr.translatedText
                    detectedSrc = tr.detectedSource
                    finalTarget = tr.targetLang
                    flipped = tr.autoFlipped
                    lastInPlaceBlocks = emptyList()
                }

                val elapsed = System.currentTimeMillis() - t0
                prefs.addHistory(detectedSrc, finalTarget, ocrOutput.fullText, fullTranslated)

                if (prefs.inPlaceByDefault && lastInPlaceBlocks.isNotEmpty()) {
                    showInPlaceOverlay(lastInPlaceBlocks)
                } else {
                    val arrow = if (flipped) "⇄" else "→"
                    val badge = "${detectedSrc.uppercase()} $arrow ${finalTarget.uppercase()}" +
                        if (flipped) " · inversé" else ""
                    showResultCard(
                        anchor = region,
                        badge = badge,
                        translated = fullTranslated,
                        original = ocrOutput.fullText,
                        detectedLang = detectedSrc,
                        targetLang = finalTarget,
                        meta = "${ocrOutput.engineLabel} · ${elapsed}ms",
                        canInPlace = lastInPlaceBlocks.isNotEmpty()
                    )
                }
            } catch (e: Exception) {
                showResultCard(
                    anchor = region,
                    badge = "Erreur de traitement",
                    translated = e.message ?: "Une erreur est survenue pendant la traduction.",
                    original = "",
                    detectedLang = "vi",
                    targetLang = prefs.targetLang,
                    meta = "",
                    canInPlace = false
                )
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun showInPlaceOverlay(blocks: List<InPlaceTranslatedBlock>) {
        removeOverlay(resultCardView).also { resultCardView = null }
        removeOverlay(inPlaceOverlay).also { inPlaceOverlay = null }

        val view = InPlaceOverlayView(this, blocks) {
            removeOverlay(inPlaceOverlay).also { inPlaceOverlay = null }
        }
        inPlaceOverlay = view
        wm.addView(view, fullScreenOverlayParams(focusable = true))
    }

    private fun showResultCard(
        anchor: Rect,
        badge: String,
        translated: String,
        original: String,
        detectedLang: String,
        targetLang: String,
        meta: String,
        canInPlace: Boolean
    ) {
        removeOverlay(resultCardView).also { resultCardView = null }

        val card = LayoutInflater.from(this).inflate(R.layout.overlay_result_card, null)
        val tvBadge = card.findViewById<TextView>(R.id.tvBadge)
        val tvTranslated = card.findViewById<TextView>(R.id.tvTranslated)
        val tvToggleOriginal = card.findViewById<TextView>(R.id.tvToggleOriginal)
        val tvOriginal = card.findViewById<TextView>(R.id.tvOriginal)
        val btnCopy = card.findViewById<TextView>(R.id.btnCopyTrans)
        val btnInPlace = card.findViewById<TextView>(R.id.btnInPlace)
        val btnSpeak = card.findViewById<TextView>(R.id.btnSpeak)
        val btnClose = card.findViewById<TextView>(R.id.btnCloseCard)
        val tvMeta = card.findViewById<TextView>(R.id.tvMeta)

        tvBadge.text = badge
        tvTranslated.text = translated
        tvMeta.text = meta

        if (original.isBlank()) {
            tvToggleOriginal.visibility = View.GONE
            tvOriginal.visibility = View.GONE
        } else {
            tvOriginal.text = original
            tvToggleOriginal.setOnClickListener {
                val show = tvOriginal.visibility != View.VISIBLE
                tvOriginal.visibility = if (show) View.VISIBLE else View.GONE
                tvToggleOriginal.text = if (show) "▾ Masquer le texte original" else "▸ Voir le texte original"
            }
        }

        btnCopy.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SnapTranslate", translated))
            btnCopy.text = "Copié ✓"
            mainHandler.postDelayed({ btnCopy.text = "Copier la traduction" }, 1200)
        }

        btnSpeak.setOnClickListener {
            val locale = Locale.forLanguageTag(targetLang)
            tts?.language = locale
            tts?.speak(translated, TextToSpeech.QUEUE_FLUSH, null, "snap_tts")
        }

        if (canInPlace) {
            btnInPlace.visibility = View.VISIBLE
            btnInPlace.setOnClickListener {
                showInPlaceOverlay(lastInPlaceBlocks)
            }
        } else {
            btnInPlace.visibility = View.GONE
        }

        btnClose.setOnClickListener {
            removeOverlay(resultCardView).also { resultCardView = null }
        }

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        val density = resources.displayMetrics.density
        val cardW = (dm.widthPixels - (28 * density).toInt()).coerceAtMost((420 * density).toInt())

        val placeAbove = anchor.bottom > dm.heightPixels * 0.62f
        val yPos = if (placeAbove) {
            (anchor.top - (220 * density).toInt()).coerceAtLeast((56 * density).toInt())
        } else {
            (anchor.bottom + (14 * density).toInt()).coerceAtMost(dm.heightPixels - (220 * density).toInt())
        }

        val params = WindowManager.LayoutParams(
            cardW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = yPos.coerceAtLeast((48 * density).toInt())
        }

        card.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                removeOverlay(resultCardView).also { resultCardView = null }
                true
            } else {
                false
            }
        }

        resultCardView = card
        wm.addView(card, params)
    }

    private fun fullScreenOverlayParams(focusable: Boolean): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun removeOverlay(view: View?) {
        if (view != null) {
            runCatching { wm.removeView(view) }
        }
    }

    override fun onDestroy() {
        isRunning = false
        stopLive(); stopMagnifier()
        removeOverlay(menuView).also { menuView = null }
        mainHandler.removeCallbacksAndMessages(null)
        removeOverlay(selectOverlay)
        removeOverlay(resultCardView)
        removeOverlay(inPlaceOverlay)
        removeOverlay(bubbleView)
        capturer?.release()
        ocr.close()
        tts?.shutdown()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.ttamng97.snaptranslate.ACTION_START"
        const val ACTION_STOP = "com.ttamng97.snaptranslate.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "snap_translate_bubble"
        private const val NOTIF_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
