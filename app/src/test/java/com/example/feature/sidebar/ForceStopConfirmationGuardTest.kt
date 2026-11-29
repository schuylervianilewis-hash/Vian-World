package com.example.feature.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForceStopConfirmationGuardTest {
    @Test
    fun confirmedSequenceCanOnlyStartOnce() {
        val guard = ForceStopConfirmationGuard()
        var starts = 0
        assertTrue(guard.confirm { starts++ })
        assertFalse(guard.confirm { starts++ })
        assertFalse(guard.confirm { starts++ })
        assertEquals(1, starts)
    }
}
