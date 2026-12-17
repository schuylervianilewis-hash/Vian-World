package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarActionMenuHelperTest {
    @Test
    fun recognizesEveryFloatingMiniAppActionWithOptionalSuffix() {
        ALL_FLOATING_WINDOWS.forEach { miniApp ->
            assertTrue(
                "Canonical ID should be recognized for ${miniApp.action}",
                SidebarActionMenuHelper.isFloatingMiniAppElementId("system:${miniApp.action}")
            )
            assertTrue(
                "Suffixed ID should be recognized for ${miniApp.action}",
                SidebarActionMenuHelper.isFloatingMiniAppElementId("system:${miniApp.action}:saved")
            )
        }
    }

    @Test
    fun rejectsNonFloatingActionsAndOtherElementTypes() {
        assertFalse(SidebarActionMenuHelper.isFloatingMiniAppElementId("system:home"))
        assertFalse(SidebarActionMenuHelper.isFloatingMiniAppElementId("system:readerish"))
        assertFalse(SidebarActionMenuHelper.isFloatingMiniAppElementId("app:com.example.reader"))
        assertFalse(SidebarActionMenuHelper.isFloatingMiniAppElementId("folder:reader"))
    }
}
