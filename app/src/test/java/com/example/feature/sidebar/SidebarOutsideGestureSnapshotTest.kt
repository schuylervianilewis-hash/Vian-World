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

    @Test
    fun justDismissedPopupRemainsRecognizableForUnderlyingShieldDispatch() {
        val grace = TransientUiDismissGrace(graceMillis = 250L)
        grace.markDismissed(1_000L)
        assertTrue(grace.isRecent(1_249L))
        assertFalse(grace.isRecent(1_251L))
        grace.clear()
        assertFalse(grace.isRecent(1_100L))
    }
}
