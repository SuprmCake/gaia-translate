package com.ttamng97.snaptranslate.service.gesture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.SystemClock
import kotlin.math.hypot

/**
 * Real-time synthetic-finger engine adapted from two MIT-licensed GitHub projects:
 *
 * - BrightControl, WheelSwipe.kt, Copyright (c) 2026 Giovanni Lupo
 *   https://github.com/gi-os/BrightControl
 *   Adapted: one gesture in flight, pending movement coalesced while a segment
 *   plays, dispatch from the completion callback, guarded restart on cancel,
 *   and a one-pixel closing continuation.
 * - vitRemote, RemoteService.kt, Copyright (c) 2026 Vũ Đình Việt (vitvu)
 *   https://github.com/vitvu/vitRemote
 *   Adapted: the pending-point pump. Every point received while the previous
 *   segment is running is put into the next continued stroke path, instead of
 *   dropping intermediate thumb samples.
 *
 * Full MIT texts are kept in third_party_licenses/ and summarized in LISEZ-MOI.
 * Changes for Gaïa Translate: points come from the real touchscreen stream
 * intercepted by the accessibility service (Android 14+), segment duration is
 * based on the time covered by the pending points and played slightly faster
 * than real time, and release can append a short velocity-based fling.
 */
class GitHubGestureEngine(private val service: AccessibilityService) {

    private var active = false
    private var inFlight = false
    private var upRequested = false
    private var stroke: GestureDescription.StrokeDescription? = null
    private var lastX = 0f
    private var lastY = 0f
    private var segmentStartedAt = 0L
    private var firstPendingAt = 0L
    private var lastPendingAt = 0L
    private val pending = ArrayList<Float>(64)

    private val callback = object : AccessibilityService.GestureResultCallback() {
        override fun onCompleted(description: GestureDescription?) {
            inFlight = false
            pump()
        }

        override fun onCancelled(description: GestureDescription?) {
            // BrightControl restart(): a cancelled synthetic finger must not
            // fight the user's next real touch.
            inFlight = false
            active = false
            upRequested = false
            stroke = null
            pending.clear()
        }
    }

    val isActive: Boolean get() = active

    /** Put the synthetic finger down at the real thumb's down point. */
    fun begin(x: Float, y: Float): Boolean {
        cancel()
        active = true
        upRequested = false
        lastX = x; lastY = y
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        val first = runCatching {
            GestureDescription.StrokeDescription(path, 0, 1, true)
        }.getOrNull() ?: run { active = false; return false }
        lastX = x + 1f
        return dispatch(first)
    }

    /** Queue one real thumb sample; pump immediately if no segment is playing. */
    fun move(x: Float, y: Float, eventTime: Long) {
        if (!active || upRequested) return
        if (pending.isEmpty()) firstPendingAt = eventTime
        lastPendingAt = eventTime
        pending.add(x); pending.add(y)
        if (!inFlight) pump()
    }

    /**
     * Release the synthetic finger. If the thumb was moving fast, append a
     * short decelerating tail so the app underneath receives a natural fling
     * velocity instead of a dead stop.
     */
    fun end(velocityX: Float, velocityY: Float, screenW: Float, screenH: Float) {
        if (!active) return
        upRequested = true
        val speed = hypot(velocityX, velocityY)
        if (speed > 650f) {
            val tailX = (lastPendingX() + velocityX * 0.085f).coerceIn(0f, screenW)
            val tailY = (lastPendingY() + velocityY * 0.085f).coerceIn(0f, screenH)
            pending.add(tailX); pending.add(tailY)
            if (firstPendingAt == 0L) firstPendingAt = lastPendingAt
            lastPendingAt += 42L
        }
        if (!inFlight) pump()
    }

    fun tap(x: Float, y: Float): Boolean {
        cancel()
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        val stroke = runCatching {
            GestureDescription.StrokeDescription(path, 0, 55, false)
        }.getOrNull() ?: return false
        return runCatching {
            service.dispatchGesture(
                GestureDescription.Builder().addStroke(stroke).build(), null, null
            )
        }.getOrDefault(false)
    }

    fun cancel() {
        val previous = stroke
        active = false
        inFlight = false
        upRequested = false
        stroke = null
        pending.clear()
        if (previous != null) {
            // BrightControl finish(): close a willContinue stroke with a
            // legal one-pixel continuation.
            runCatching {
                val path = Path().apply { moveTo(lastX, lastY); lineTo(lastX + 1f, lastY) }
                val end = previous.continueStroke(path, 0, 1, false)
                service.dispatchGesture(
                    GestureDescription.Builder().addStroke(end).build(), null, null
                )
            }
        }
    }

    private fun lastPendingX(): Float =
        if (pending.size >= 2) pending[pending.size - 2] else lastX

    private fun lastPendingY(): Float =
        if (pending.size >= 2) pending[pending.size - 1] else lastY

    /** vitRemote pump(): one continued stroke through all pending points. */
    private fun pump() {
        if (!active || inFlight) return
        if (pending.isEmpty() && !upRequested) return

        val path = Path().apply { moveTo(lastX, lastY) }
        if (pending.isEmpty()) {
            path.lineTo(lastX + 1f, lastY)
            lastX += 1f
        } else {
            var i = 0
            while (i < pending.size) {
                path.lineTo(pending[i], pending[i + 1])
                i += 2
            }
            lastX = pending[pending.size - 2]
            lastY = pending[pending.size - 1]
        }
        pending.clear()

        val coveredMs = if (lastPendingAt > firstPendingAt) {
            lastPendingAt - firstPendingAt
        } else {
            SystemClock.uptimeMillis() - segmentStartedAt
        }
        firstPendingAt = 0L; lastPendingAt = 0L
        // Play slightly faster than real time to eat the dispatch queue delay,
        // but keep enough duration for the app to sample a smooth drag/fling.
        val duration = (coveredMs * 0.72f).toLong().coerceIn(6L, 28L)

        val previous = stroke ?: run { active = false; return }
        val next = runCatching {
            previous.continueStroke(path, 0, duration, !upRequested)
        }.getOrNull() ?: run {
            active = false; stroke = null; return
        }
        if (upRequested) active = false
        dispatch(next)
    }

    private fun dispatch(next: GestureDescription.StrokeDescription): Boolean {
        stroke = next
        inFlight = true
        segmentStartedAt = SystemClock.uptimeMillis()
        val ok = runCatching {
            service.dispatchGesture(
                GestureDescription.Builder().addStroke(next).build(), callback, null
            )
        }.getOrDefault(false)
        if (!ok) {
            inFlight = false
            active = false
            stroke = null
        }
        return ok
    }
}
