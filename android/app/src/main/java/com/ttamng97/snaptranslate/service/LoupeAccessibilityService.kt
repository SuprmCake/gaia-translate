package com.ttamng97.snaptranslate.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.TouchInteractionController
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executor
import com.ttamng97.snaptranslate.service.gesture.GitHubGestureEngine

/**
 * Optional accessibility service used ONLY for the magnifier's Appui partout
 * mode. It does not read window content (canRetrieveWindowContent=false).
 *
 * 0.2.1 root-cause fix: 0.2.0 used setMotionEventSources(SOURCE_TOUCHSCREEN).
 * Android then removes touchscreen events from the rest of the input pipeline,
 * while the dispatched synthetic gesture can be swallowed by that same
 * consumption path on Samsung builds: minimized loupe = dead scroll.
 * Touchscreen must go through TouchInteractionController instead. While the
 * toolbar is minimized we request touch-exploration mode, receive the real
 * thumb stream, delegate ordinary scrolls back to the native pipeline, and
 * keep the GitHubGestureEngine only as a verified fallback if delegation is
 * not confirmed. Motion-event sources are always cleared to 0.
 */
class LoupeAccessibilityService : AccessibilityService() {

    private val engine by lazy { GitHubGestureEngine(this) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var touchController: TouchInteractionController? = null
    private var callbackRegistered = false

    /** Receives the real thumb stream while interception is enabled. */
    @Volatile var motionListener: ((MotionEvent) -> Unit)? = null
    @Volatile var touchStateListener: ((Int) -> Unit)? = null
    @Volatile var diagnostic: String = "interception inactive"
        private set

    @Volatile var interceptingTouchscreen: Boolean = false
        private set

    private val touchCallback = object : TouchInteractionController.Callback {
        override fun onMotionEvent(event: MotionEvent) {
            if (!interceptingTouchscreen) return
            if (event.deviceId <= 0) return
            if ((event.source and InputDevice.SOURCE_TOUCHSCREEN) !=
                InputDevice.SOURCE_TOUCHSCREEN) return
            diagnostic = "flux tactile reçu"
            motionListener?.invoke(event)
        }

        override fun onStateChanged(state: Int) {
            diagnostic = "état tactile $state"
            touchStateListener?.invoke(state)
        }
    }

    override fun onServiceConnected() {
        instance = this
        registerTouchCallback()
        // Never inherit a stale consuming configuration from 0.2.0.
        clearMotionEventSources()
    }

    private fun registerTouchCallback(): Boolean {
        if (callbackRegistered) return true
        if (Build.VERSION.SDK_INT < 30) return false
        return runCatching {
            val controller = getTouchInteractionController(Display.DEFAULT_DISPLAY)
            touchController = controller
            controller.registerCallback(
                Executor { runnable -> mainHandler.post(runnable) },
                touchCallback
            )
            callbackRegistered = true
            true
        }.getOrElse {
            diagnostic = "callback tactile refusé: ${it.javaClass.simpleName}"
            false
        }
    }

    private fun clearMotionEventSources() {
        runCatching {
            val info = serviceInfo ?: return
            if (Build.VERSION.SDK_INT >= 34 && info.motionEventSources != 0) {
                info.setMotionEventSources(0)
                serviceInfo = info
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* no content reading */ }

    override fun onInterrupt() { /* nothing */ }

    override fun onMotionEvent(event: MotionEvent) {
        // Generic motion only. Touchscreen deliberately does NOT use this
        // consuming path anymore; see class comment.
        if ((event.source and InputDevice.SOURCE_TOUCHSCREEN) ==
            InputDevice.SOURCE_TOUCHSCREEN) return
    }

    /**
     * Enable/disable TouchInteractionController interception. Returns false
     * when unavailable/refused so the caller can use the legacy overlay path.
     */
    fun setTouchscreenInterception(enabled: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < 30) {
            diagnostic = "Android < 11: repli overlay"
            return false
        }
        if (enabled && !registerTouchCallback()) return false
        return runCatching {
            val info = serviceInfo ?: return false
            if (Build.VERSION.SDK_INT >= 34) info.setMotionEventSources(0)
            info.flags = if (enabled) {
                info.flags or AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
            } else {
                info.flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE.inv()
            }
            serviceInfo = info
            val applied = serviceInfo?.flags ?: 0
            val hasFlag = applied and
                AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE != 0
            if (enabled && !hasFlag) {
                diagnostic = "flag exploration tactile non appliqué"
                interceptingTouchscreen = false
                return false
            }
            interceptingTouchscreen = enabled
            diagnostic = if (enabled) "interception active, en attente du pouce"
                else "interception inactive"
            if (!enabled) engine.cancel()
            true
        }.getOrElse {
            diagnostic = "configuration refusée: ${it.javaClass.simpleName}"
            interceptingTouchscreen = false
            false
        }
    }

    /** Pass the current real gesture to the native input pipeline. */
    fun requestDelegating(): Boolean {
        if (!interceptingTouchscreen) return false
        return runCatching {
            touchController?.requestDelegating()
            diagnostic = "délégation scroll demandée"
            true
        }.getOrElse {
            diagnostic = "délégation refusée: ${it.javaClass.simpleName}"
            false
        }
    }

    val touchState: Int
        get() = runCatching { touchController?.state ?: -1 }.getOrDefault(-1)

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        setTouchscreenInterception(false)
        motionListener = null
        touchStateListener = null
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        setTouchscreenInterception(false)
        motionListener = null
        touchStateListener = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    // ---- GitHubGestureEngine facade (BrightControl + vitRemote, MIT) ----
    fun gestureBegin(x: Float, y: Float): Boolean = engine.begin(x, y)
    fun gestureMove(x: Float, y: Float, eventTime: Long) = engine.move(x, y, eventTime)
    fun gestureEnd(vx: Float, vy: Float, screenW: Float, screenH: Float) =
        engine.end(vx, vy, screenW, screenH)
    fun gestureTap(x: Float, y: Float): Boolean = engine.tap(x, y)
    fun gestureCancel() = engine.cancel()
    val gestureActive: Boolean get() = engine.isActive

    // ---- Legacy segment API kept for Android < 14 overlay fallback ----
    private var lastStroke: GestureDescription.StrokeDescription? = null
    @Volatile var inFlight: Int = 0
        private set

    fun resetStrokeChain() { lastStroke = null }

    fun dispatchSegment(
        fromX: Float, fromY: Float, toX: Float, toY: Float,
        durationMs: Long, willContinue: Boolean
    ): Boolean {
        val path = Path().apply {
            moveTo(fromX, fromY)
            val ex = if (toX == fromX && toY == fromY) toX + 1f else toX
            lineTo(ex, toY)
        }
        val dur = durationMs.coerceIn(1, 500)
        val prev = lastStroke
        val stroke = if (prev != null) {
            try { prev.continueStroke(path, 0, dur, willContinue) }
            catch (_: Exception) { GestureDescription.StrokeDescription(path, 0, dur, willContinue) }
        } else {
            GestureDescription.StrokeDescription(path, 0, dur, willContinue)
        }
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        inFlight++
        val ok = try {
            dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) { inFlight = maxOf(0, inFlight - 1) }
                override fun onCancelled(gestureDescription: GestureDescription?) { inFlight = maxOf(0, inFlight - 1) }
            }, null)
        } catch (_: Exception) { false }
        if (!ok) inFlight = maxOf(0, inFlight - 1)
        lastStroke = if (ok && willContinue) stroke else null
        return ok
    }

    fun dispatchFling(fromX: Float, fromY: Float, ctrlX: Float, ctrlY: Float,
                      toX: Float, toY: Float, durationMs: Long): Boolean {
        val path = Path().apply { moveTo(fromX, fromY); quadTo(ctrlX, ctrlY, toX, toY) }
        val dur = durationMs.coerceIn(1, 500)
        val prev = lastStroke
        val stroke = if (prev != null) {
            try { prev.continueStroke(path, 0, dur, false) }
            catch (_: Exception) { GestureDescription.StrokeDescription(path, 0, dur, false) }
        } else GestureDescription.StrokeDescription(path, 0, dur, false)
        inFlight++
        val ok = try {
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(),
                object : GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription?) { inFlight = maxOf(0, inFlight - 1) }
                    override fun onCancelled(g: GestureDescription?) { inFlight = maxOf(0, inFlight - 1) }
                }, null)
        } catch (_: Exception) { false }
        if (!ok) inFlight = maxOf(0, inFlight - 1)
        lastStroke = null
        return ok
    }

    companion object {
        @Volatile
        var instance: LoupeAccessibilityService? = null
            private set

        val isEnabled: Boolean get() = instance != null
    }
}
