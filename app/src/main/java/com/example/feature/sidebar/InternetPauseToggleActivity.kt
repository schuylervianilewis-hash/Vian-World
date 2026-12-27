package com.example.feature.sidebar

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import net.kollnig.missioncontrol.data.InternetPauseManager
import java.util.concurrent.Executors

/**
 * Handles VPN consent and service readiness for the Internet Pause grid toggle.
 *
 * Provider IPC is serialized on a dedicated worker. The main thread only owns
 * lifecycle/UI state and never waits for the default-process VPN service.
 */
class InternetPauseToggleActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var deadline = 0L
    private var enableFlowStarted = false
    private var preparationStarted = false
    @Volatile private var pauseRequestSubmitted = false
    @Volatile private var cancelRequested = false
    private var operationInFlight = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || operationInFlight || cancelRequested)
                return

            operationInFlight = true
            val permissionGranted = VpnService.prepare(applicationContext) == null
            worker.execute {
                val state = InternetPauseManager.getStateSnapshot(applicationContext)
                val vpnReady = InternetPauseManager.isVpnReadyState(state, permissionGranted)
                var requestAccepted: Boolean? = null
                var cleanupSucceeded = true

                if (vpnReady && !pauseRequestSubmitted) {
                    requestAccepted = InternetPauseManager.setPaused(applicationContext, true)
                    if (requestAccepted == true) {
                        // Publish before posting to main so queued cancellation
                        // cannot miss a request accepted by the provider.
                        pauseRequestSubmitted = true
                    } else {
                        cleanupSucceeded =
                            InternetPauseManager.cancelPausePreparation(applicationContext)
                    }
                }

                val applied = InternetPauseManager.isAppliedState(state)
                val timedOut = SystemClock.elapsedRealtime() >= deadline
                if (timedOut && !applied && requestAccepted != false) {
                    cleanupSucceeded = if (pauseRequestSubmitted)
                        InternetPauseManager.setPaused(applicationContext, false)
                    else
                        InternetPauseManager.cancelPausePreparation(applicationContext)
                }

                handler.post {
                    operationInFlight = false
                    if (isFinishing || isDestroyed || cancelRequested)
                        return@post

                    if (requestAccepted == false) {
                        finishWithMessage(
                            if (cleanupSucceeded) "Internet Pause could not be activated"
                            else "Internet Pause failed; firewall recovery needs attention"
                        )
                        return@post
                    }
                    if (applied) {
                        finishWithMessage("Internet Pause is ON")
                        return@post
                    }
                    if (timedOut) {
                        finishWithMessage(
                            "Firewall did not become ready. Internet Pause was not confirmed."
                        )
                        return@post
                    }
                    handler.postDelayed(this, POLL_INTERVAL_MS)
                }
            }
        }
    }

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (VpnService.prepare(this) == null) {
            beginPreparation()
        } else {
            cancelPreparationAsync("VPN permission is required for Internet Pause")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                cancelPreparationAsync("Internet Pause cancelled")
            }
        })

        if (savedInstanceState?.getBoolean(STATE_ENABLE_FLOW, false) == true) {
            enableFlowStarted = true
            preparationStarted = savedInstanceState.getBoolean(STATE_PREPARATION_STARTED, false)
            pauseRequestSubmitted = savedInstanceState.getBoolean(STATE_PAUSE_REQUEST_SUBMITTED, false)
            deadline = savedInstanceState.getLong(STATE_DEADLINE, 0L)
            if (preparationStarted) {
                if (deadline <= SystemClock.elapsedRealtime())
                    deadline = SystemClock.elapsedRealtime() + PREPARATION_TIMEOUT_MS
                handler.post(pollRunnable)
            }
            return
        }

        // Initial active-state check and OFF request are provider IPC too.
        operationInFlight = true
        worker.execute {
            val state = InternetPauseManager.getStateSnapshot(applicationContext)
            val stateValid = InternetPauseManager.isStateSnapshotValid(state)
            val wasActive = stateValid && state?.getBoolean("active", false) == true
            val restored = stateValid && (!wasActive
                || InternetPauseManager.setPaused(applicationContext, false))
            handler.post {
                operationInFlight = false
                if (isFinishing || isDestroyed || cancelRequested)
                    return@post
                if (!stateValid) {
                    finishWithMessage("Could not verify firewall state. Internet Pause was not changed.")
                    return@post
                }
                if (wasActive) {
                    finishWithMessage(
                        if (restored) "Internet restored"
                        else "Could not restore the previous firewall state"
                    )
                } else {
                    startEnableFlow()
                }
            }
        }
    }

    private fun startEnableFlow() {
        if (cancelRequested || isFinishing)
            return
        enableFlowStarted = true
        val consentIntent: Intent? = VpnService.prepare(this)
        if (consentIntent != null) {
            try {
                vpnConsentLauncher.launch(consentIntent)
            } catch (_: Exception) {
                cancelPreparationAsync("Unable to request VPN permission")
            }
        } else {
            beginPreparation()
        }
    }

    private fun beginPreparation() {
        if (operationInFlight || isFinishing || cancelRequested)
            return
        operationInFlight = true
        worker.execute {
            val prepared = InternetPauseManager.prepareVpnForPause(applicationContext)
            handler.post {
                operationInFlight = false
                if (isFinishing || isDestroyed || cancelRequested)
                    return@post
                if (!prepared) {
                    cancelPreparationAsync("Firewall could not be started for Internet Pause")
                    return@post
                }
                preparationStarted = true
                deadline = SystemClock.elapsedRealtime() + PREPARATION_TIMEOUT_MS
                handler.removeCallbacks(pollRunnable)
                handler.post(pollRunnable)
            }
        }
    }

    private fun cancelPreparationAsync(message: String) {
        cancelRequested = true
        handler.removeCallbacks(pollRunnable)
        // The single-thread executor orders cleanup after any in-flight provider
        // operation, including a pause request whose UI callback has not run.
        worker.execute {
            val restored = if (pauseRequestSubmitted)
                InternetPauseManager.setPaused(applicationContext, false)
            else
                InternetPauseManager.cancelPausePreparation(applicationContext)
            handler.post {
                if (isFinishing || isDestroyed)
                    return@post
                finishWithMessage(
                    if (restored) message else "$message. Firewall recovery needs attention."
                )
            }
        }
    }

    private fun finishWithMessage(message: String) {
        handler.removeCallbacks(pollRunnable)
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_ENABLE_FLOW, enableFlowStarted && !isFinishing)
        outState.putBoolean(STATE_PREPARATION_STARTED, preparationStarted)
        outState.putBoolean(STATE_PAUSE_REQUEST_SUBMITTED, pauseRequestSubmitted)
        outState.putLong(STATE_DEADLINE, deadline)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        worker.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val POLL_INTERVAL_MS = 350L
        const val PREPARATION_TIMEOUT_MS = 45_000L
        const val STATE_ENABLE_FLOW = "internet_pause_enable_flow"
        const val STATE_PREPARATION_STARTED = "internet_pause_preparation_started"
        const val STATE_PAUSE_REQUEST_SUBMITTED = "internet_pause_request_submitted"
        const val STATE_DEADLINE = "internet_pause_deadline"
    }
}
