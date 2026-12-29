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
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.ttamng97.snaptranslate.R
import com.ttamng97.snaptranslate.core.OcrProcessor
import com.ttamng97.snaptranslate.core.ScreenRegionCapturer
import com.ttamng97.snaptranslate.core.TranslationClient
import com.ttamng97.snaptranslate.model.AppPrefs
import com.ttamng97.snaptranslate.overlay.InPlaceOverlayView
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
                stopLive()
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
        menu.addView(item("✦  Traduire une zone") { stopLive(); openRegionSelector(false) })
        menu.addView(item("●  Mode Live") { stopLive(); openRegionSelector(true) })
        menu.addView(item("⏻  Éteindre la bulle") {
            Toast.makeText(this, "Bulle éteinte", Toast.LENGTH_SHORT).show(); stopLive(); stopSelf()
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
        stopLive()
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
