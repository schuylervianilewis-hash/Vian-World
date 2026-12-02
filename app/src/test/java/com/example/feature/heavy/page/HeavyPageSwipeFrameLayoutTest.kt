package com.example.feature.heavy.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeavyPageSwipeFrameLayoutTest {
    @Test
    fun forwardsOnlyHorizontalDominantGesturesOutsideInteractiveTargets() {
        assertTrue(shouldForwardHeavyPageSwipe(90f, 12f, 16, false))
        assertFalse(shouldForwardHeavyPageSwipe(12f, 90f, 16, false))
        assertFalse(shouldForwardHeavyPageSwipe(20f, 16f, 16, false))
        assertFalse(shouldForwardHeavyPageSwipe(90f, 12f, 16, true))
    }

    @Test
    fun swipeDirectionMatchesViewPagerDelta() {
        assertEquals(1, heavyPageSwipeDirection(-80f))
        assertEquals(-1, heavyPageSwipeDirection(80f))
    }
}
