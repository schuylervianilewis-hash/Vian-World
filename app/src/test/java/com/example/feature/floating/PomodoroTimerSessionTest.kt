package com.example.feature.floating

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroTimerSessionTest {
    @Test
    fun focusCompletionWaitsForAcknowledgementBeforeStartingBreak() {
        var now = 0L
        val machine = PomodoroTimerStateMachine(nowElapsedMs = { now })

        assertEquals(PomodoroPhase.FOCUS, machine.snapshot().phase)
        assertEquals(PomodoroTimerStatus.RUNNING, machine.snapshot().status)
        assertEquals(25L * 60L * 1000L, machine.remainingMs())

        now += 25L * 60L * 1000L
        assertTrue(machine.refresh())
        assertEquals(PomodoroTimerStatus.AWAITING_ACK, machine.snapshot().status)
        assertEquals(PomodoroPhase.FOCUS, machine.snapshot().phase)
        assertEquals(0L, machine.remainingMs())

        assertFalse(machine.refresh())
        machine.toggle()
        assertEquals(PomodoroPhase.BREAK, machine.snapshot().phase)
        assertEquals(PomodoroTimerStatus.RUNNING, machine.snapshot().status)
        assertEquals(5L * 60L * 1000L, machine.remainingMs())
    }

    @Test
    fun breakAcknowledgementStartsNextFocusCycle() {
        var now = 0L
        val machine = PomodoroTimerStateMachine(nowElapsedMs = { now })
        now += 25L * 60L * 1000L
        machine.refresh()
        machine.toggle()

        now += 5L * 60L * 1000L
        assertTrue(machine.refresh())
        assertEquals(PomodoroPhase.BREAK, machine.snapshot().phase)
        assertEquals(PomodoroTimerStatus.AWAITING_ACK, machine.snapshot().status)

        machine.toggle()
        assertEquals(PomodoroPhase.FOCUS, machine.snapshot().phase)
        assertEquals(25L * 60L * 1000L, machine.remainingMs())
    }

    @Test
    fun pauseAndResumePreserveRemainingDuration() {
        var now = 0L
        val machine = PomodoroTimerStateMachine(nowElapsedMs = { now })
        now += 3L * 60L * 1000L
        machine.toggle()
        val pausedRemaining = machine.remainingMs()
        assertEquals(22L * 60L * 1000L, pausedRemaining)
        assertEquals(PomodoroTimerStatus.PAUSED, machine.snapshot().status)

        now += 10L * 60L * 1000L
        assertEquals(pausedRemaining, machine.remainingMs())
        machine.toggle()
        assertEquals(PomodoroTimerStatus.RUNNING, machine.snapshot().status)
        assertEquals(pausedRemaining, machine.remainingMs())

        now += pausedRemaining
        assertTrue(machine.refresh())
        assertEquals(PomodoroTimerStatus.AWAITING_ACK, machine.snapshot().status)
    }

    @Test
    fun pauseResumeDoesNotAutomaticallyAcknowledgeCompletedFocus() {
        var now = 0L
        val machine = PomodoroTimerStateMachine(nowElapsedMs = { now })
        now += 25L * 60L * 1000L
        assertTrue(machine.refresh())

        machine.togglePauseResume()
        assertEquals(PomodoroPhase.FOCUS, machine.snapshot().phase)
        assertEquals(PomodoroTimerStatus.AWAITING_ACK, machine.snapshot().status)

        assertTrue(machine.startNextPhase())
        assertEquals(PomodoroPhase.BREAK, machine.snapshot().phase)
        assertEquals(5L * 60L * 1000L, machine.remainingMs())
    }

    @Test
    fun restOnlyStartsAfterExplicitAcknowledgementAndThenReturnsToFocus() {
        var now = 0L
        val machine = PomodoroTimerStateMachine(nowElapsedMs = { now })
        now += 25L * 60L * 1000L
        machine.refresh()
        assertTrue(machine.startNextPhase())
        now += 5L * 60L * 1000L
        assertTrue(machine.refresh())
        assertEquals(PomodoroTimerStatus.AWAITING_ACK, machine.snapshot().status)
        assertTrue(machine.startNextPhase())
        assertEquals(PomodoroPhase.FOCUS, machine.snapshot().phase)
        assertEquals(25L * 60L * 1000L, machine.remainingMs())
    }
}
