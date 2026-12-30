package com.ttamng97.snaptranslate.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.hypot
import kotlin.math.ceil
import kotlin.math.min

/**
 * Full-screen touch layer for the webtoon magnifier.
 *
 * Workflow: touch + move before the activation delay = scroll intent
 * (forwarded to the app underneath via callbacks); touch + hold still for
 * the chosen delay = lens appears and follows the finger; release = lens
 * closes and scrolling is possible again on the next touch.
 */
class MagnifierOverlayView(
    context: Context,
    private val onLensActivate: (Float, Float) -> Unit,
    private val onZoomChanged: (Float) -> Unit,
    private val onDoubleTapExit: () -> Unit,
    /** Return true if scroll forwarding is available (accessibility service on). */
    private val onScrollStart: (Float, Float) -> Boolean,
    private val onScrollMove: (Float, Float, Long) -> Unit,
    private val onScrollEnd: (Float, Float, Float, Float, Boolean) -> Unit
) : View(context) {

    private enum class State { IDLE, PENDING, SCROLLING, LENS, IGNORED }

    var zoom: Float = 2.5f
        set(value) { field = value.coerceIn(1.5f, 4f); zoomLabel = "×${String.format("%.1f", field)}"; invalidate() }
    var screenBitmap: Bitmap? = null
        set(value) { field = value; invalidate() }
    var activationDelayMs: Int = 600
    var diameterDp: Int = 320
        set(value) { field = value.coerceIn(180, 420); if (previewActive || state == State.LENS) invalidate() }
    private var previewActive = false
    /** Clearance between fingertip and the BOTTOM of the lens (thumb room). */
    var offsetDp: Int = 132
        set(value) { field = value.coerceIn(84, 196); if (previewActive || state == State.LENS) invalidate() }
    /** Lens opacity percent, reinforced scale 40..200. Default 200. */
    var opacityPercent: Int = 200
        set(value) {
            field = value.coerceIn(40, 200)
            if (previewActive || state == State.LENS) invalidate()
        }

    /**
     * Single source of truth for opacity. The service points this at the
     * persisted preference, and onDraw re-reads it for every lens/preview
     * frame. This prevents a stale paint alpha when the lens is activated
     * from the minimized pastille/interception paths instead of the open
     * toolbar path.
     */
    var opacityProvider: (() -> Int)? = null

    /**
     * 0.3.0 root cause: Android caps a TYPE_APPLICATION_OVERLAY window
     * with FLAG_NOT_TOUCHABLE at 0.8 alpha (untrusted-touch protection),
     * whatever LayoutParams.alpha says. The minimized/intercept and
     * native modes keep the lens window NOT_TOUCHABLE so scroll passes
     * through, so the whole lens surface was composited at 80% and the
     * page ghosted through despite paint alpha 255. Toolbar-open legacy
     * mode is touchable, hence opaque there. The service listens here:
     * lens/preview visible -> window touchable (no cap); hidden ->
     * restore the mode's default touchability for scrolling.
     */
    var onLensVisibleChanged: ((Boolean) -> Unit)? = null

    private fun effectiveOpacityPercent(): Int =
        (opacityProvider?.invoke() ?: opacityPercent).coerceIn(40, 200)

    /**
     * 0.2.9 reinforced scale: alpha cannot exceed 255, so 100..200 does
     * not raise paint alpha beyond the cap. Instead the finished group
     * is drawn in several SRC_OVER passes (see LensOpacity), with a
     * direct opaque backing disc first at >=100 and a very mild contrast
     * above 100. If the captured/composited group effectively reaches
     * the canvas semi-transparent on this device, the passes accumulate
     * alpha toward opaque; at 200 there are four passes.
     */
    private fun opacityAlpha(percent: Int): Int = LensOpacity.alphaForPercent(percent)

    private val screenLoc = IntArray(2)

    init { alpha = 1f; setLayerType(LAYER_TYPE_NONE, null); background = null }

    private var state = State.IDLE
    private var downX = 0f; private var downY = 0f
    private var fingerX = 0f; private var fingerY = 0f
    private var lensHiddenForCapture = false
    private val density = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private var lastMoveX = 0f; private var lastMoveY = 0f; private var lastMoveAt = 0L
    private var velX = 0f; private var velY = 0f
    private val srcRect = Rect(); private val dstRect = RectF()
    private var zoomLabel = "×2,5"

    private val activateRunnable = Runnable {
        if (state == State.PENDING) {
            state = State.LENS
            onLensVisibleChanged?.invoke(true)
            onLensActivate(fingerX, fingerY)
            invalidate()
        }
    }

    /** Draws the captured image INTO the opaque group: always alpha 255. */
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        alpha = 255
    }
    /** Draws the finished opaque group: the ONE place user alpha applies. */
    private val groupPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 255 }
    private var groupBitmap: Bitmap? = null
    private var groupCanvas: Canvas? = null
    private val groupDst = RectF()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(56, 189, 248); style = Paint.Style.STROKE; strokeWidth = 3f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 15f * density; textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 1f, Color.BLACK)
    }
    private val clipPath = Path()
    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (state == State.LENS) {
                    zoom = zoom * detector.scaleFactor
                    onZoomChanged(zoom)
                }
                return true
            }
        })
    private val gestureDetector = GestureDetector(context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (state == State.IDLE || state == State.PENDING) {
                    handler.removeCallbacks(activateRunnable)
                    state = State.IDLE
                    onDoubleTapExit()
                    return true
                }
                return false
            }
        })

    /** "Immediate" still needs a short grace so a scroll flick is not read as a hold. */
    private fun effectiveDelayMs(): Long =
        if (activationDelayMs <= 0) IMMEDIATE_GRACE_MS else activationDelayMs.toLong()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Hot path: while scrolling, skip both detectors entirely.
        if (state != State.SCROLLING) gestureDetector.onTouchEvent(event)
        if (state == State.LENS) scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (state == State.LENS) {
                    // Lens window is touchable while visible (0.3.0 opacity
                    // cap fix); a second finger landing on it must not
                    // reset the lens. Pinch stays handled by interception.
                    return true
                }
                state = State.PENDING
                fingerX = event.rawX; fingerY = event.rawY
                downX = fingerX; downY = fingerY
                lastMoveX = fingerX; lastMoveY = fingerY; lastMoveAt = event.eventTime
                velX = 0f; velY = 0f
                handler.removeCallbacks(activateRunnable)
                handler.postDelayed(activateRunnable, effectiveDelayMs())
                // Nothing to draw yet: no invalidate (avoids full-screen redraw).
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (state == State.PENDING) {
                    // Second finger before lens: not a hold, not a scroll we forward.
                    handler.removeCallbacks(activateRunnable)
                    state = State.IGNORED
                }
                // In LENS state the second finger is pinch-zoom (scaleDetector above).
            }
            MotionEvent.ACTION_MOVE -> {
                // Replay batched historical samples first: at 120 Hz Android
                // coalesces moves, and dropping history adds visible lag to
                // the synthesized scroll. Each sample is forwarded with its
                // own timestamp so velocity/prediction stay honest.
                if (event.pointerCount == 1 && state != State.LENS) {
                    for (i in 0 until event.historySize) {
                        handleMove(event.getHistoricalX(i) + (event.rawX - event.x), event.getHistoricalY(i) + (event.rawY - event.y),
                            event.getHistoricalEventTime(i))
                        if (state == State.IGNORED) break
                    }
                }
                handleMove(event.rawX, event.rawY, event.eventTime)
                if (state == State.LENS) invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                handler.removeCallbacks(activateRunnable)
                if (state == State.SCROLLING) {
                    onScrollEnd(fingerX, fingerY, velX, velY, cancelled)
                }
                val wasLens = state == State.LENS
                state = State.IDLE
                if (wasLens) { onLensVisibleChanged?.invoke(false); invalidate() }
            }
        }
        return true
    }

    private fun handleMove(x: Float, y: Float, eventTime: Long) {
        val dtMs = (eventTime - lastMoveAt).coerceAtLeast(1L)
        if (lastMoveAt > 0L && dtMs <= 80L) {
            // Time-weighted smoothing: recent samples dominate, stale ones fade.
            val alpha = (dtMs / (dtMs + 28f)).coerceIn(0.18f, 0.72f)
            velX += (((x - lastMoveX) * 1000f / dtMs) - velX) * alpha
            velY += (((y - lastMoveY) * 1000f / dtMs) - velY) * alpha
        }
        lastMoveX = x; lastMoveY = y; lastMoveAt = eventTime
        fingerX = x; fingerY = y
        when (state) {
            State.PENDING -> {
                if (hypot(fingerX - downX, fingerY - downY) > SCROLL_SLOP_DP * density) {
                    handler.removeCallbacks(activateRunnable)
                    state = if (onScrollStart(downX, downY)) {
                        onScrollMove(fingerX, fingerY, eventTime)
                        State.SCROLLING
                    } else State.IGNORED
                }
            }
            State.SCROLLING -> onScrollMove(fingerX, fingerY, eventTime)
            else -> { }
        }
    }

    /** Native-scroll mode: lens driven externally from the pastille handle. */
    fun activateLensAt(x: Float, y: Float) {
        handler.removeCallbacks(activateRunnable)
        fingerX = x; fingerY = y; downX = x; downY = y
        state = State.LENS
        onLensVisibleChanged?.invoke(true)
        onLensActivate(x, y)
        invalidate()
    }
    fun moveLensTo(x: Float, y: Float) {
        if (state != State.LENS) return
        fingerX = x; fingerY = y; invalidate()
    }
    fun deactivateLens() {
        handler.removeCallbacks(activateRunnable)
        if (state == State.LENS) { state = State.IDLE; onLensVisibleChanged?.invoke(false); invalidate() }
    }

    fun showDiameterPreview() {
        if (!previewActive) { previewActive = true; onLensVisibleChanged?.invoke(true) }
        invalidate()
    }
    fun hideDiameterPreview() {
        if (previewActive) {
            previewActive = false
            if (state != State.LENS) onLensVisibleChanged?.invoke(false)
            invalidate()
        }
    }

    fun hideLens() { lensHiddenForCapture = true; invalidate() }
    fun showLens() { lensHiddenForCapture = false; invalidate() }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(activateRunnable)
        groupBitmap?.recycle(); groupBitmap = null; groupCanvas = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (alpha != 1f) alpha = 1f
        super.onDraw(canvas)
        // Re-read the persisted setting on every visible frame, whichever
        // activation path produced it: open toolbar, minimized pastille,
        // native scroll, synthetic/intercepted scroll, or preview.
        val effectiveOpacity = effectiveOpacityPercent()
        if (opacityPercent != effectiveOpacity) opacityPercent = effectiveOpacity
        if (lensHiddenForCapture) return
        if (state != State.LENS) {
            if (!previewActive) return
            // Diameter preview: outline only, no bitmap work.
            val d = min(diameterDp * density, width * 0.94f)
            val r = d / 2f
            val cx = width / 2f
            val cy = (height * 0.55f).coerceIn(r + 8f * density, height - r - 8f * density)
            groupPaint.alpha = opacityAlpha(effectiveOpacity)
            bgPaint.alpha = groupPaint.alpha
            repeat(LensOpacity.passesForPercent(effectiveOpacity)) {
                canvas.drawCircle(cx, cy, r, bgPaint)
            }
            bgPaint.alpha = 255
            canvas.drawCircle(cx, cy, r, borderPaint)
            canvas.drawText("Ø $diameterDp · $effectiveOpacity %", cx, cy, textPaint)
            return
        }
        // Lens ALWAYS above the thumb: bottom of circle = fingertip - gap.
        // Never flip below. If there is not enough room above (finger near
        // top), shrink the circle to fit above and shift it laterally away
        // from the finger side instead of dropping it under the thumb.
        getLocationOnScreen(screenLoc)
        val localX = fingerX - screenLoc[0]
        val localY = fingerY - screenLoc[1]
        val gap = offsetDp * density
        val topMargin = 8f * density
        val roomAbove = localY - gap - topMargin
        var diameter = min(diameterDp * density, width * 0.94f)
        if (diameter > roomAbove) diameter = roomAbove.coerceAtLeast(min(110f * density, width * 0.94f))
        val radius = diameter / 2f
        // Lateral bias away from the thumb side, stronger when squeezed at top.
        val squeezed = diameter < diameterDp * density - 1f
        val lateral = if (squeezed) radius * 0.85f else radius * 0.18f
        val desiredCx = if (localX > width / 2f) localX - lateral else localX + lateral
        val cx = desiredCx.coerceIn(radius + 8f * density, width - radius - 8f * density)
        var cy = localY - gap - radius
        if (cy - radius < topMargin) cy = topMargin + radius
        val dst = dstRect.apply { set(cx - radius, cy - radius, cx + radius, cy + radius) }
        val bmp = screenBitmap
        if (bmp != null && !bmp.isRecycled) {
            val srcSize = diameter / zoom
            val srcLeft = (fingerX - srcSize / 2f).coerceIn(0f, maxOf(0f, bmp.width - srcSize))
            val srcTop = (fingerY - srcSize / 2f).coerceIn(0f, maxOf(0f, bmp.height - srcSize))
            val src = srcRect.apply { set(srcLeft.toInt(), srcTop.toInt(),
                (srcLeft + srcSize).toInt().coerceAtMost(bmp.width),
                (srcTop + srcSize).toInt().coerceAtMost(bmp.height)) }
            // Compose the opaque group offscreen: white backing (alpha
            // 255) + captured image (paint alpha 255). Erasing with
            // opaque white first means every group pixel ends alpha 255
            // whatever alpha the captured frame carried.
            val side = ceil(diameter).toInt().coerceAtLeast(1)
            var group = groupBitmap
            if (group == null || group.isRecycled || group.width != side || group.height != side) {
                group?.recycle()
                group = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
                group.setHasAlpha(false)
                groupBitmap = group
                groupCanvas = Canvas(group)
            }
            val gc = groupCanvas!!
            gc.drawColor(Color.WHITE)
            bitmapPaint.alpha = 255
            bitmapPaint.xfermode = null
            groupDst.set(0f, 0f, side.toFloat(), side.toFloat())
            gc.drawBitmap(bmp, src, groupDst, bitmapPaint)
            // Alpha caps at 255 from 100 upward. Above 100, draw the
            // group several times SRC_OVER so any effective semi-alpha
            // in the captured/composited pixels accumulates to opaque.
            groupPaint.alpha = opacityAlpha(effectiveOpacity)
            groupPaint.xfermode = null
            val contrast = LensOpacity.contrastForPercent(effectiveOpacity)
            groupPaint.colorFilter = if (contrast > 1f) {
                val offset = (1f - contrast) * 127.5f
                ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )))
            } else null
            clipPath.reset(); clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
            canvas.save(); canvas.clipPath(clipPath)
            if (effectiveOpacity >= 100) {
                // Direct opaque backing on the real canvas, under the
                // group: the page underneath cannot show through it.
                bgPaint.alpha = 255
                canvas.drawCircle(cx, cy, radius, bgPaint)
            }
            repeat(LensOpacity.passesForPercent(effectiveOpacity)) {
                canvas.drawBitmap(group, null, dst, groupPaint)
            }
            canvas.restore()
            groupPaint.colorFilter = null
        } else {
            bgPaint.alpha = opacityAlpha(effectiveOpacity)
            repeat(LensOpacity.passesForPercent(effectiveOpacity)) {
                canvas.drawCircle(cx, cy, radius, bgPaint)
            }
            bgPaint.alpha = 255
            canvas.drawText("Capture…", cx, cy, textPaint)
        }
        canvas.drawCircle(cx, cy, radius, borderPaint)
        canvas.drawText(zoomLabel, cx, cy + radius - 14f * density, textPaint)
    }

    companion object {
        private const val SCROLL_SLOP_DP = 6f
        private const val IMMEDIATE_GRACE_MS = 180L
    }
}
