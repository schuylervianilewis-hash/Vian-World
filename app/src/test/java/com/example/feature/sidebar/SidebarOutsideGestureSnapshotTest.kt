package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarOutsideGestureSnapshotTest {
    @Test
    fun popupDismissedByPopupWindowStillConsumesTheWholeOutsideGesture() {
        val snapshot = SidebarOutsideGestureSnapshot()
        snapshot.begin(popupWasOpen = true)
        // The popup can disappear before ACTION_UP; the original state still wins.
        assertTrue(snapshot.finish())
        assertFalse(snapshot.finish())
    }

    @Test
    fun noPopupAtGestureStartAllowsSidebarClose() {
        val snapshot = SidebarOutsideGestureSnapshot()
        snapshot.begin(popupWasOpen = false)
        assertFalse(snapshot.finish())
    }

    @Test
    fun cancelledGestureDoesNotLeakPopupStateIntoNextGesture() {
        val snapshot = SidebarOutsideGestureSnapshot()
        snapshot.begin(popupWasOpen = true)
        snapshot.cancel()
        snapshot.begin(popupWasOpen = false)
        assertFalse(snapshot.finish())
    }
}
