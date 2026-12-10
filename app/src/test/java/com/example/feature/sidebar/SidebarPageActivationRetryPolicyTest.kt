package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarPageActivationRetryPolicyTest {
    @Test
    fun retriesUntilSelectedHolderAppearsOrBoundIsReached() {
        assertTrue(SidebarPageActivationRetryPolicy.shouldRetry(false, 0, true, false))
        assertTrue(SidebarPageActivationRetryPolicy.shouldRetry(false, 11, true, false))
        assertFalse(SidebarPageActivationRetryPolicy.shouldRetry(false, 12, true, false))
        assertFalse(SidebarPageActivationRetryPolicy.shouldRetry(true, 0, true, false))
        assertFalse(SidebarPageActivationRetryPolicy.shouldRetry(false, 0, false, false))
        assertFalse(SidebarPageActivationRetryPolicy.shouldRetry(false, 0, true, true))
    }
}
