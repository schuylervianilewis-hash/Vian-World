package com.example.feature.sidebar

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test

class SidebarActivityLauncherTest {
    @Test
    fun activityCallersKeepTheirExistingTask() {
        assertEquals(0, SidebarActivityLauncher.launchFlagsForTesting(hasActivityContext = true))
    }

    @Test
    fun serviceAndApplicationCallersUseAnIsolatedTask() {
        assertEquals(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            SidebarActivityLauncher.launchFlagsForTesting(hasActivityContext = false)
        )
    }
}
