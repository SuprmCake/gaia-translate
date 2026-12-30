package com.ttamng97.snaptranslate.overlay

/**
 * Percent -> rendering plan for the magnifier lens (0.2.9).
 *
 * Android alpha itself cannot exceed 255. Values above 100 therefore do
 * not pretend to create alpha 300/510: the finished lens group is drawn
 * in several SRC_OVER passes. If a captured/composited pixel effectively
 * reaches the canvas at only ~50% alpha, repeated passes accumulate it
 * (50% -> 75% -> 87.5% -> 93.75%) instead of leaving the page ghost.
 */
object LensOpacity {
    const val MIN_PERCENT = 40
    const val MAX_PERCENT = 200

    /** 40 -> 102, 50 -> 128, 100..200 -> 255 (alpha hard cap). */
    fun alphaForPercent(percent: Int): Int =
        (percent.coerceIn(MIN_PERCENT, 100) * 255 + 50) / 100

    /**
     * Total group passes: 40..100 -> 1, 105..135 -> 2,
     * 140..165 -> 3, 170..200 -> 4. The extra passes are the actual
     * meaning of the reinforced 100..200 part of the slider.
     */
    fun passesForPercent(percent: Int): Int = when {
        percent <= 100 -> 1
        percent <= 135 -> 2
        percent <= 165 -> 3
        else -> 4
    }

    /** Mild contrast only above 100: 200 -> 1.10, never a harsh boost. */
    fun contrastForPercent(percent: Int): Float =
        1f + (percent.coerceIn(100, MAX_PERCENT) - 100) / 1000f

    /** Effective alpha when alpha [a] (0..255) is applied twice SRC_OVER. */
    fun doubleAppliedAlpha(a: Int): Int {
        val x = a.coerceIn(0, 255)
        return x + (255 - x) * x / 255
    }
}
