package com.example.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTrackerHelperCandidateTest {

    @Test
    fun includesRecentForegroundAndBackgroundEventsButRejectsStaleOrFutureEvents() {
        val latestLifecycle = linkedMapOf(
            "foreground" to (1 to 900L),
            "background" to (2 to 950L),
            "stale" to (3 to 799L),
            "future" to (4 to 1_001L)
        )

        val actual = AppTrackerHelper.selectRecentCandidateTimes(
            latestLifecycle = latestLifecycle,
            windowStart = 800L,
            now = 1_000L
        )

        assertEquals(
            linkedMapOf("foreground" to 900L, "background" to 950L),
            actual
        )
    }
}
