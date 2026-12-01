package com.example.feature.sidebar

/**
 * A non-focusable PopupWindow may dismiss on an outside tap and deliver that same tap
 * to the underlying folder tile. Suppress only an immediate same-folder pass-through;
 * a tap on another folder remains available to switch directly to it.
 */
internal class FolderPopupDismissTapGuard(
    private val suppressionWindowMillis: Long = 180L
) {
    private var dismissedFolderId: String? = null
    private var dismissedAtMillis: Long = 0L

    fun recordDismissed(folderId: String, nowMillis: Long) {
        dismissedFolderId = folderId
        dismissedAtMillis = nowMillis
    }

    fun consumePassThroughTap(folderId: String, nowMillis: Long): Boolean {
        val shouldConsume = dismissedFolderId == folderId &&
            nowMillis >= dismissedAtMillis &&
            nowMillis - dismissedAtMillis <= suppressionWindowMillis
        clear()
        return shouldConsume
    }

    fun clear() {
        dismissedFolderId = null
        dismissedAtMillis = 0L
    }
}
