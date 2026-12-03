package com.example.feature.system_hub

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnittingAutoCaptureGateTest {

    @Test
    fun emitsOnlyOnceWhileConditionsRemainReady() {
        val gate = KnittingAutoCaptureGate()
        assertTrue(gate.evaluate(true))
        gate.complete(true)
        repeat(20) { assertFalse(gate.evaluate(true)) }
        assertEquals(1, gate.count())
    }

    @Test
    fun requiresConditionsToLeaveAndReturnBeforeRearming() {
        val gate = KnittingAutoCaptureGate()
        assertTrue(gate.evaluate(true))
        gate.complete(true)
        assertFalse(gate.evaluate(false))
        assertFalse(gate.evaluate(true))
        assertTrue(gate.evaluate(true))
        gate.complete(true)
        assertEquals(2, gate.count())
    }

    @Test
    fun neverExceedsThreeSuccessfulCaptures() {
        val gate = KnittingAutoCaptureGate()
        repeat(3) { index ->
            assertTrue(gate.evaluate(true))
            gate.complete(true)
            if (index < 2) {
                assertFalse(gate.evaluate(false))
                assertFalse(gate.evaluate(true))
            }
        }
        assertEquals(3, gate.count())
        assertFalse(gate.evaluate(false))
        assertFalse(gate.evaluate(true))
    }

    @Test
    fun failedCaptureDoesNotConsumeSuccessfulPhotoQuota() {
        val gate = KnittingAutoCaptureGate()
        assertTrue(gate.evaluate(true))
        gate.complete(false)
        assertFalse(gate.evaluate(true))
        assertFalse(gate.evaluate(false))
        assertFalse(gate.evaluate(true))
        assertTrue(gate.evaluate(true))
        gate.complete(true)
        assertEquals(1, gate.count())
    }

    private fun assertEquals(expected: Int, actual: Int) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
