package com.ttamng97.snaptranslate

import com.ttamng97.snaptranslate.overlay.LensOpacity
import org.junit.Assert.assertEquals
import org.junit.Test

class LensOpacityTest {
    @Test fun hundredPercentIsExactMaximum() {
        assertEquals(255, LensOpacity.alphaForPercent(100))
    }
    @Test fun mappingIsMonotonicAndClamped() {
        assertEquals(102, LensOpacity.alphaForPercent(40))
        assertEquals(128, LensOpacity.alphaForPercent(50))
        assertEquals(102, LensOpacity.alphaForPercent(0))
        assertEquals(255, LensOpacity.alphaForPercent(150))
        assertEquals(255, LensOpacity.alphaForPercent(200))
        var prev = -1
        for (p in 40..100) {
            val a = LensOpacity.alphaForPercent(p)
            assert(a > prev || p == 40) { "not monotonic at $p" }
            prev = a
        }
    }
    @Test fun doubleApplicationInflatesAlpha() {
        // Why 0.2.8 applies alpha once: disc+bitmap at 40% looked like 64%.
        assertEquals(163, LensOpacity.doubleAppliedAlpha(102))
        assertEquals(255, LensOpacity.doubleAppliedAlpha(255))
    }
    @Test fun reinforcedScaleAddsPasses() {
        assertEquals(1, LensOpacity.passesForPercent(40))
        assertEquals(1, LensOpacity.passesForPercent(100))
        assertEquals(2, LensOpacity.passesForPercent(135))
        assertEquals(3, LensOpacity.passesForPercent(165))
        assertEquals(4, LensOpacity.passesForPercent(200))
    }