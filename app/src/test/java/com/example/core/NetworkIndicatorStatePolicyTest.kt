package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkIndicatorStatePolicyTest {
    @Test
    fun validatedNetworkShowsNumberEvenWhenTrafficIsIdle() {
        val state = NetworkIndicatorStatePolicy.resolve(
            NetworkIndicatorState.CONNECTED,
            internetPauseRequested = false,
            wireGuardBlocked = false
        )

        assertEquals(NetworkIndicatorState.CONNECTED, state)
        assertFalse(NetworkIndicatorStatePolicy.shouldShowStopIcon(state))
    }

    @Test
    fun checkingAndDisconnectedBothUseStopIcon() {
        assertTrue(NetworkIndicatorStatePolicy.shouldShowStopIcon(NetworkIndicatorState.CHECKING))
        assertTrue(NetworkIndicatorStatePolicy.shouldShowStopIcon(NetworkIndicatorState.DISCONNECTED))
    }

    @Test
    fun internetPauseOverridesValidatedDefaultNetwork() {
        val state = NetworkIndicatorStatePolicy.resolve(
            NetworkIndicatorState.CONNECTED,
            internetPauseRequested = true,
            wireGuardBlocked = false
        )

        assertEquals(NetworkIndicatorState.DISCONNECTED, state)
        assertTrue(NetworkIndicatorStatePolicy.shouldShowStopIcon(state))
    }

    @Test
    fun wireGuardFailClosedStateOverridesValidatedDefaultNetwork() {
        val state = NetworkIndicatorStatePolicy.resolve(
            NetworkIndicatorState.CONNECTED,
            internetPauseRequested = false,
            wireGuardBlocked = true
        )

        assertEquals(NetworkIndicatorState.DISCONNECTED, state)
        assertTrue(NetworkIndicatorStatePolicy.shouldShowStopIcon(state))
    }

    @Test
    fun explicitRefreshReemitsUnchangedNetworkStateToRecomputeBlockingPolicy() {
        assertTrue(
            NetworkIndicatorStatePolicy.shouldDispatchStateChange(
                NetworkIndicatorState.CONNECTED,
                NetworkIndicatorState.CONNECTED,
                forceRefresh = true
            )
        )
        assertFalse(
            NetworkIndicatorStatePolicy.shouldDispatchStateChange(
                NetworkIndicatorState.CONNECTED,
                NetworkIndicatorState.CONNECTED,
                forceRefresh = false
            )
        )
    }

    @Test
    fun validatedNetworkReturnsToNumberAfterBlockingStateClears() {
        val state = NetworkIndicatorStatePolicy.resolve(
            NetworkIndicatorState.CONNECTED,
            internetPauseRequested = false,
            wireGuardBlocked = false
        )

        assertEquals(NetworkIndicatorState.CONNECTED, state)
        assertFalse(NetworkIndicatorStatePolicy.shouldShowStopIcon(state))
    }
}
