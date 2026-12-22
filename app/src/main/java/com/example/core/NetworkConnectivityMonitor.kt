package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * The status-bar speed number is meaningful only while Android's default network
 * is validated. CHECKING and DISCONNECTED intentionally share the same icon.
 */
internal enum class NetworkIndicatorState {
    CHECKING,
    DISCONNECTED,
    CONNECTED
}

internal object NetworkIndicatorStatePolicy {
    fun resolve(
        defaultNetworkState: NetworkIndicatorState,
        internetPauseRequested: Boolean,
        wireGuardBlocked: Boolean
    ): NetworkIndicatorState {
        return if (internetPauseRequested || wireGuardBlocked) {
            NetworkIndicatorState.DISCONNECTED
        } else {
            defaultNetworkState
        }
    }

    fun shouldShowStopIcon(state: NetworkIndicatorState): Boolean =
        state != NetworkIndicatorState.CONNECTED

    fun shouldDispatchStateChange(
        current: NetworkIndicatorState,
        next: NetworkIndicatorState,
        forceRefresh: Boolean
    ): Boolean = current != next || forceRefresh
}

/**
 * Tracks the validated Android default network, not the presence of a Wi-Fi
 * interface or a nonzero TrafficStats sample. The default callback naturally
 * follows Wi-Fi/mobile handovers; a short grace period avoids flashing a stop
 * icon while Android is replacing the active network.
 */
internal class DefaultNetworkConnectivityMonitor(
    context: Context,
    private val onStateChanged: (NetworkIndicatorState) -> Unit
) {
    companion object {
        private const val TAG = "NetSpeedConnectivity"
        private const val HANDOVER_GRACE_MS = 750L
    }

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    var state: NetworkIndicatorState = NetworkIndicatorState.CHECKING
        private set

    private var started = false
    private var activeNetwork: Network? = null
    private var pendingTransition: Runnable? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handler.post {
                if (!started) return@post
                activeNetwork = network
                scheduleState(NetworkIndicatorState.CHECKING, HANDOVER_GRACE_MS)
            }
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            handler.post {
                if (!started || activeNetwork != network) return@post
                if (isValidated(capabilities)) {
                    setState(NetworkIndicatorState.CONNECTED)
                } else {
                    val next = if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
                        NetworkIndicatorState.DISCONNECTED
                    } else {
                        NetworkIndicatorState.CHECKING
                    }
                    scheduleState(next, HANDOVER_GRACE_MS)
                }
            }
        }

        override fun onLost(network: Network) {
            handler.post {
                if (!started || activeNetwork != network) return@post
                activeNetwork = null
                scheduleState(NetworkIndicatorState.DISCONNECTED, HANDOVER_GRACE_MS)
            }
        }

        override fun onUnavailable() {
            handler.post {
                if (!started) return@post
                activeNetwork = null
                scheduleState(NetworkIndicatorState.DISCONNECTED, HANDOVER_GRACE_MS)
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        try {
            connectivityManager.registerDefaultNetworkCallback(callback)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to register the default-network callback", error)
            handler.post { if (started) setState(NetworkIndicatorState.DISCONNECTED) }
            return
        }
        handler.post {
            if (started) refreshFromActiveNetwork()
        }
    }

    /** Re-check after app-owned blocking state changes without polling. */
    fun refresh() {
        handler.post {
            // A network may remain CONNECTED while an app-owned blocker changes.
            // Re-emit the current network state so the service recomputes the
            // combined Pause/WireGuard policy even when Android reports no
            // underlying connectivity transition.
            if (started) refreshFromActiveNetwork(forceNotifyIfUnchanged = true)
        }
    }

    fun stop() {
        if (!started) return
        started = false
        pendingTransition?.let(handler::removeCallbacks)
        pendingTransition = null
        activeNetwork = null
        try {
            connectivityManager.unregisterNetworkCallback(callback)
        } catch (_: RuntimeException) {
            // The callback may already have been unregistered by system teardown.
        }
    }

    private fun refreshFromActiveNetwork(forceNotifyIfUnchanged: Boolean = false) {
        val network = connectivityManager.activeNetwork
        if (network == null) {
            activeNetwork = null
            scheduleState(NetworkIndicatorState.DISCONNECTED, HANDOVER_GRACE_MS, forceNotifyIfUnchanged)
            return
        }

        activeNetwork = network
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        if (isValidated(capabilities)) {
            setState(NetworkIndicatorState.CONNECTED, forceNotifyIfUnchanged)
        } else {
            val next = if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true) {
                NetworkIndicatorState.DISCONNECTED
            } else {
                NetworkIndicatorState.CHECKING
            }
            scheduleState(next, HANDOVER_GRACE_MS, forceNotifyIfUnchanged)
        }
    }

    private fun isValidated(capabilities: NetworkCapabilities?): Boolean {
        if (capabilities == null) return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
    }

    private fun scheduleState(
        next: NetworkIndicatorState,
        delayMs: Long,
        notifyIfUnchanged: Boolean = false
    ) {
        pendingTransition?.let(handler::removeCallbacks)
        pendingTransition = null
        if (delayMs <= 0L) {
            setState(next)
            return
        }
        val transition = Runnable {
            if (started) {
                pendingTransition = null
                setState(next, notifyIfUnchanged)
            }
        }
        pendingTransition = transition
        handler.postDelayed(transition, delayMs)
    }

    private fun setState(next: NetworkIndicatorState, notifyIfUnchanged: Boolean = false) {
        pendingTransition?.let(handler::removeCallbacks)
        pendingTransition = null
        if (!NetworkIndicatorStatePolicy.shouldDispatchStateChange(state, next, notifyIfUnchanged)) return
        state = next
        onStateChanged(next)
    }
}
