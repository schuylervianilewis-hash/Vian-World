package com.example.feature.sidebar

internal enum class FolderPopupTapAction { OPEN, SWITCH, CLOSE }

internal class FolderPopupToggleState {
    var activeFolderId: String? = null
        private set

    fun onFolderTapped(folderId: String): FolderPopupTapAction {
        require(folderId.isNotBlank())
        val previous = activeFolderId
        return when {
            previous == null -> {
                activeFolderId = folderId
                FolderPopupTapAction.OPEN
            }
            previous == folderId -> {
                activeFolderId = null
                FolderPopupTapAction.CLOSE
            }
            else -> {
                activeFolderId = folderId
                FolderPopupTapAction.SWITCH
            }
        }
    }

    fun onPopupDismissed(folderId: String) {
        if (activeFolderId == folderId) activeFolderId = null
    }

    fun clear() {
        activeFolderId = null
    }
}
