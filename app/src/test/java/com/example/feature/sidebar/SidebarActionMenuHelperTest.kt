package com.example.feature.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarActionMenuHelperTest {
    @Test
    fun normalAppsUseTheIconPickerRoute() {
        assertEquals(
            SidebarIconEditRoute.APP_ICON,
            SidebarActionMenuHelper.resolveIconEditRoute("app:com.example.reader", isApp = true)
        )
    }

    @Test
    fun floatingMiniAppsKeepTheirDedicatedEditorRoute() {
        val itemId = "system:${ALL_FLOATING_WINDOWS.first().action}"
        assertEquals(
            SidebarIconEditRoute.FLOATING_MINI_APP,
            SidebarActionMenuHelper.resolveIconEditRoute(itemId, isApp = false)
        )
    }

    @Test
    fun foldersAndLinksDoNotResolveToIconEditorRoutes() {
        assertNull(SidebarActionMenuHelper.resolveIconEditRoute("folder:sample", isApp = false))
        assertNull(SidebarActionMenuHelper.resolveIconEditRoute("link:sample", isApp = false))
    }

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
