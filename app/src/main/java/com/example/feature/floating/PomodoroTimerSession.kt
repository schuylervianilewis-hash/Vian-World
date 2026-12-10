package com.example.feature.floating

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.core.LogKeeper
import java.util.Locale

enum class PomodoroPhase(val durationMs: Long, val label: String) {
    FOCUS(25L * 60L * 1000L, "Focus"),
    BREAK(5L * 60L * 1000L, "Break")
}

enum class PomodoroTimerStatus {
    RUNNING,
    PAUSED,
    AWAITING_ACK
}

data class PomodoroTimerSnapshot(
    val phase: PomodoroPhase,
    val status: PomodoroTimerStatus,
    val remainingMs: Long
) {
    val timeText: String
        get() {
            val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
            return String.format(Locale.US, "%02d:%02d", totalSeconds / 60L, totalSeconds % 60L)
        }
}

/**
 * Small, deterministic Pomodoro state machine. It owns no Android resources and stores no state.
 * The live session wrapper supplies elapsedRealtime and schedules only while the mini-app exists.
 */
class PomodoroTimerStateMachine(
    private val nowElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val focusDurationMs: Long = PomodoroPhase.FOCUS.durationMs,
    private val breakDurationMs: Long = PomodoroPhase.BREAK.durationMs
) {
    var phase: PomodoroPhase = PomodoroPhase.FOCUS
        private set
    var status: PomodoroTimerStatus = PomodoroTimerStatus.RUNNING
        private set

    private var deadlineElapsedMs: Long = nowElapsedMs() + focusDurationMs
    private var pausedRemainingMs: Long = focusDurationMs

    fun remainingMs(): Long = when (status) {
        PomodoroTimerStatus.RUNNING -> (deadlineElapsedMs - nowElapsedMs()).coerceAtLeast(0L)
        PomodoroTimerStatus.PAUSED -> pausedRemainingMs.coerceAtLeast(0L)
        PomodoroTimerStatus.AWAITING_ACK -> 0L
    }

    fun snapshot(): PomodoroTimerSnapshot = PomodoroTimerSnapshot(
        phase = phase,
        status = status,
        remainingMs = remainingMs()
    )

    /** Returns true only on the transition into the acknowledgement state. */
    fun refresh(): Boolean {
        if (status != PomodoroTimerStatus.RUNNING || nowElapsedMs() < deadlineElapsedMs) {
            return false
        }
        pausedRemainingMs = 0L
        status = PomodoroTimerStatus.AWAITING_ACK
        return true
    }

    /** Pause/resume never acknowledges a completed phase or starts a rest automatically. */
    fun togglePauseResume() {
        refresh()
        when (status) {
            PomodoroTimerStatus.RUNNING -> {
                pausedRemainingMs = remainingMs()
                status = PomodoroTimerStatus.PAUSED
            }
            PomodoroTimerStatus.PAUSED -> {
                deadlineElapsedMs = nowElapsedMs() + pausedRemainingMs
                status = PomodoroTimerStatus.RUNNING
            }
            PomodoroTimerStatus.AWAITING_ACK -> Unit
        }
    }

    /** Starts the next 25/5 minute phase only after an explicit user choice. */
    fun startNextPhase(): Boolean {
        refresh()
        if (status != PomodoroTimerStatus.AWAITING_ACK) return false
        phase = if (phase == PomodoroPhase.FOCUS) PomodoroPhase.BREAK else PomodoroPhase.FOCUS
        pausedRemainingMs = durationFor(phase)
        deadlineElapsedMs = nowElapsedMs() + pausedRemainingMs
        status = PomodoroTimerStatus.RUNNING
        return true
    }

    /** Compatibility entry point: pause/resume while active, acknowledge only on explicit tap. */
    fun toggle() {
        refresh()
        if (status == PomodoroTimerStatus.AWAITING_ACK) startNextPhase() else togglePauseResume()
    }

    private fun durationFor(value: PomodoroPhase): Long =
        if (value == PomodoroPhase.FOCUS) focusDurationMs else breakDurationMs
}

/**
 * One in-process session per floating Pomodoro instance. No service, alarm scheduling,
 * notification, snapshot persistence, or boot recovery is used. Folding keeps this small
 * session alive; explicit close clears it.
 */
class PomodoroTimerSession internal constructor(
    val instanceId: String,
    private val stateMachine: PomodoroTimerStateMachine = PomodoroTimerStateMachine(),
    private val handler: Handler = Handler(Looper.getMainLooper())
) {
    private val observers = LinkedHashSet<(PomodoroTimerSnapshot) -> Unit>()
    private var tickRunnable: Runnable? = null
    private var alertRunnable: Runnable? = null
    private var toneGenerator: ToneGenerator? = null
    private var released = false

    init {
        LogKeeper.writeLog("PomodoroTimerSession", "SESSION_STARTED phase=FOCUS")
        scheduleTick()
    }

    fun snapshot(): PomodoroTimerSnapshot = stateMachine.snapshot()

    fun addObserver(observer: (PomodoroTimerSnapshot) -> Unit) {
        if (released) return
        observers.add(observer)
        observer(snapshot())
    }

    fun removeObserver(observer: (PomodoroTimerSnapshot) -> Unit) {
        observers.remove(observer)
    }

    fun togglePauseResume() {
        if (released) return
        val previousStatus = stateMachine.status
        val previousPhase = stateMachine.phase
        stateMachine.togglePauseResume()
        if (previousStatus == PomodoroTimerStatus.RUNNING && stateMachine.status == PomodoroTimerStatus.PAUSED) {
            LogKeeper.writeLog("PomodoroTimerSession", "TIMER_PAUSED phase=${previousPhase.name}")
        } else if (previousStatus == PomodoroTimerStatus.PAUSED && stateMachine.status == PomodoroTimerStatus.RUNNING) {
            LogKeeper.writeLog("PomodoroTimerSession", "TIMER_RESUMED phase=${previousPhase.name}")
        }
        if (stateMachine.status == PomodoroTimerStatus.RUNNING) scheduleTick() else cancelTick()
        notifyObservers()
    }

    fun startNextPhase(): Boolean {
        if (released || !stateMachine.startNextPhase()) return false
        stopAlert()
        LogKeeper.writeLog("PomodoroTimerSession", "PHASE_ACKNOWLEDGED next=${stateMachine.phase.name}")
        scheduleTick()
        notifyObservers()
        return true
    }

    /** Compatibility entry point for existing callers. */
    fun toggle() {
        if (stateMachine.status == PomodoroTimerStatus.AWAITING_ACK) startNextPhase()
        else togglePauseResume()
    }

    fun clear() {
        if (released) return
        released = true
        LogKeeper.writeLog("PomodoroTimerSession", "SESSION_CLEARED")
        cancelTick()
        stopAlert()
        observers.clear()
    }

    private fun scheduleTick() {
        cancelTick()
        if (released || stateMachine.status != PomodoroTimerStatus.RUNNING) return
        val runnable = Runnable {
            tickRunnable = null
            if (released) return@Runnable
            if (stateMachine.refresh()) {
                LogKeeper.writeLog("PomodoroTimerSession", "PHASE_COMPLETED phase=${stateMachine.phase.name}")
                startAlert()
            }
            notifyObservers()
            if (stateMachine.status == PomodoroTimerStatus.RUNNING) scheduleTick()
        }
        tickRunnable = runnable
        handler.postDelayed(runnable, TICK_INTERVAL_MS)
    }

    private fun cancelTick() {
        tickRunnable?.let(handler::removeCallbacks)
        tickRunnable = null
    }

    private fun startAlert() {
        if (released || alertRunnable != null) return
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 78)
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, ALERT_TONE_MS)
        } catch (_: Throwable) {
            toneGenerator = null
        }
        val releaseAlert = Runnable {
            alertRunnable = null
            try { toneGenerator?.release() } catch (_: Throwable) {}
            toneGenerator = null
        }
        alertRunnable = releaseAlert
        handler.postDelayed(releaseAlert, ALERT_RELEASE_DELAY_MS)
    }

    private fun stopAlert() {
        alertRunnable?.let(handler::removeCallbacks)
        alertRunnable = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Throwable) {}
        toneGenerator = null
    }

    private fun notifyObservers() {
        if (released) return
        val value = snapshot()
        observers.toList().forEach { observer ->
            try { observer(value) } catch (_: Throwable) {}
        }
    }

    companion object {
        private const val TICK_INTERVAL_MS = 1000L
        private const val ALERT_TONE_MS = 420
        private const val ALERT_RELEASE_DELAY_MS = 1000L
    }
}

object PomodoroTimerRegistry {
    private val sessions = LinkedHashMap<String, PomodoroTimerSession>()

    @Synchronized
    fun getOrCreate(instanceId: String): PomodoroTimerSession {
        return sessions[instanceId] ?: PomodoroTimerSession(instanceId).also {
            sessions[instanceId] = it
        }
    }

    @Synchronized
    fun peek(instanceId: String): PomodoroTimerSession? = sessions[instanceId]

    @Synchronized
    fun contains(instanceId: String): Boolean = sessions.containsKey(instanceId)

    fun clear(instanceId: String) {
        val removed = synchronized(this) { sessions.remove(instanceId) }
        removed?.clear()
    }

    @Synchronized
    fun resetForTesting() {
        val old = sessions.values.toList()
        sessions.clear()
        old.forEach { it.clear() }
    }
}
