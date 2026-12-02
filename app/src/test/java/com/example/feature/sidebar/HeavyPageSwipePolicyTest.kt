package com.example.feature.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeavyPageSwipePolicyTest {
    @Test
    fun horizontalDominantDragIsForwarded() {
        assertTrue(HeavyPageSwipePolicy.isHorizontalSwipe(-80f, 12f, 16))
        assertTrue(HeavyPageSwipePolicy.isHorizontalSwipe(80f, -12f, 16))
    }

    @Test
    fun verticalOrSmallDragIsNotForwarded() {
        assertFalse(HeavyPageSwipePolicy.isHorizontalSwipe(12f, 80f, 16))
        assertFalse(HeavyPageSwipePolicy.isHorizontalSwipe(10f, 2f, 16))
    }

    @Test
    fun directionMatchesViewPagerSwipeConvention() {
        assertEquals(1, HeavyPageSwipePolicy.directionForDeltaX(-20f))
        assertEquals(-1, HeavyPageSwipePolicy.directionForDeltaX(20f))
    }
}
