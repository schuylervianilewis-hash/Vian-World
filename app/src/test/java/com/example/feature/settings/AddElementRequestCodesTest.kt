package com.example.feature.settings

import org.junit.Assert.assertNotEquals
import org.junit.Test

class AddElementRequestCodesTest {
    @Test
    fun folderEditorAndPrivacyPickerUseDifferentResultChannels() {
        assertNotEquals(
            "Privacy selections must not enter the Folder save-result handler",
            AddElementRequestCodes.NEW_FOLDER_EDITOR,
            AddElementRequestCodes.PRIVACY_SECURITY_PICKER
        )
    }
}