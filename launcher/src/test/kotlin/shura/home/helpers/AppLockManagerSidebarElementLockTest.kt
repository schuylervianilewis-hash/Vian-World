package shura.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerSidebarElementLockTest {
    @Test
    fun canonicalizesElementsWithStableUnderlyingIds() {
        assertEquals("folder:folder-1", SidebarElementLockPolicy.canonicalElementId("folder:folder-1:{\"name\":\"A\"}"))
        assertEquals("link:link-1", SidebarElementLockPolicy.canonicalElementId("link:link-1:{\"url\":\"https://a.test\"}"))
        assertEquals("spacer:spacer-1", SidebarElementLockPolicy.canonicalElementId("spacer:spacer-1:{\"heightDp\":40}"))
        assertEquals("widget:42", SidebarElementLockPolicy.canonicalElementId("widget:42:{\"label\":\"Calendar\"}"))
        assertEquals("popup_widget:43", SidebarElementLockPolicy.canonicalElementId("popup_widget:43"))
        assertEquals("app:com.example.reader", SidebarElementLockPolicy.canonicalElementId("app:com.example.reader:{\"label\":\"Reader\"}"))
        assertEquals("pwa:offline-1", SidebarElementLockPolicy.canonicalElementId("pwa:offline-1:{\"label\":\"Offline\"}"))
        assertEquals("quick_call:call-1", SidebarElementLockPolicy.canonicalElementId("quick_call:call-1"))
    }

    @Test
    fun identityWithoutUuidRetainsFullSerializedId() {
        val first = "intent:Read%20later:https%3A%2F%2Fa.test:icon-a"
        val changed = "intent:Read%20later:https%3A%2F%2Fb.test:icon-a"
        assertEquals(first, SidebarElementLockPolicy.canonicalElementId(first))
        assertFalse(SidebarElementLockPolicy.getLockKey(first) == SidebarElementLockPolicy.getLockKey(changed))
        assertEquals("system:firewall_toggle", SidebarElementLockPolicy.canonicalElementId("system:firewall_toggle"))
    }

    @Test
    fun sidebarLocksAlwaysRequireFreshAuthentication() {
        val key = SidebarElementLockPolicy.getLockKey("folder:folder-1:{}")
        assertTrue(SidebarElementLockPolicy.isLockKey(key))
        assertTrue(SidebarElementLockPolicy.shouldRequireFreshAuthentication(key, true, false, true))
        assertTrue(SidebarElementLockPolicy.shouldRequireFreshAuthentication(key, true, true, true))
        assertTrue(SidebarElementLockPolicy.shouldRequireFreshAuthentication(key, true, false, false))
    }

    @Test
    fun ordinaryAppLocksKeepGlobalSwitchAndSessionSemantics() {
        assertFalse(SidebarElementLockPolicy.shouldRequireFreshAuthentication("com.example.app", false, true, false))
        assertFalse(SidebarElementLockPolicy.shouldRequireFreshAuthentication("com.example.app", true, false, false))
        assertFalse(SidebarElementLockPolicy.shouldRequireFreshAuthentication("com.example.app", true, true, true))
        assertTrue(SidebarElementLockPolicy.shouldRequireFreshAuthentication("com.example.app", true, true, false))
    }
}
