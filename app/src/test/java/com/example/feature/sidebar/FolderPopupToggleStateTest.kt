package com.example.feature.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderPopupToggleStateTest {
    @Test
    fun tappingSameFolderTogglesClosedAndCanReopen() {
        val state = FolderPopupToggleState()
        assertEquals(FolderPopupTapAction.OPEN, state.onFolderTapped("folder-a"))
        assertEquals("folder-a", state.activeFolderId)
        assertEquals(FolderPopupTapAction.CLOSE, state.onFolderTapped("folder-a"))
        assertNull(state.activeFolderId)
        assertEquals(FolderPopupTapAction.OPEN, state.onFolderTapped("folder-a"))
        assertEquals("folder-a", state.activeFolderId)
    }

    @Test
    fun tappingAnotherFolderSwitchesAndOldDismissCannotClearIt() {
        val state = FolderPopupToggleState()
        assertEquals(FolderPopupTapAction.OPEN, state.onFolderTapped("folder-a"))
        assertEquals(FolderPopupTapAction.SWITCH, state.onFolderTapped("folder-b"))
        assertEquals("folder-b", state.activeFolderId)
        state.onPopupDismissed("folder-a")
        assertEquals("folder-b", state.activeFolderId)
        state.onPopupDismissed("folder-b")
        assertNull(state.activeFolderId)
    }
}
