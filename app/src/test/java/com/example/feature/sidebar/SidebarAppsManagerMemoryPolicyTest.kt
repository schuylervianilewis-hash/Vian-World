package com.example.feature.sidebar

import android.content.ComponentCallbacks2
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarAppsManagerMemoryPolicyTest {

    @Test
    fun ordinaryUiHiddenDoesNotEvictWarmIcons() {
        assertFalse(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
            )
        )
    }

    @Test
    fun runningLowAndCriticalPressureEvictIcons() {
        assertTrue(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
            )
        )
        assertTrue(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            )
        )
    }

    @Test
    fun backgroundPressureEvictsIcons() {
        assertTrue(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            )
        )
        assertTrue(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_COMPLETE
            )
        )
    }

    @Test
    fun moderateRunningPressureKeepsWarmIcons() {
        assertFalse(
            SidebarAppsManager.shouldEvictIconCacheForTrimLevel(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE
            )
        )
    }
}
