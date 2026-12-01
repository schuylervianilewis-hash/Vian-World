package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderPopupDismissTapGuardTest {
    @Test
    fun consumesOnlyImmediatePassThroughTapOnDismissedFolder() {
        val guard = FolderPopupDismissTapGuard()
        guard.recordDismissed("folder-a", 100L)
        assertTrue(guard.consumePassThroughTap("folder-a", 120L))
        assertFalse(guard.consumePassThroughTap("folder-a", 130L))
    }

    @Test
    fun anotherFolderCanStillOpenOnTheDismissTap() {
        val guard = FolderPopupDismissTapGuard()
        guard.recordDismissed("folder-a", 100L)
        assertFalse(guard.consumePassThroughTap("folder-b", 120L))
        assertFalse(guard.consumePassThroughTap("folder-a", 130L))
    }

    @Test
    fun sameFolderTapIsAllowedAfterSuppressionWindow() {
        val guard = FolderPopupDismissTapGuard()
        guard.recordDismissed("folder-a", 100L)
        assertFalse(guard.consumePassThroughTap("folder-a", 281L))
    }
}
