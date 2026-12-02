package com.example.feature.sidebar

/**
 * Captures whether a page-owned popup was open when an outside gesture began.
 * PopupWindow can dismiss itself before the touch shield receives ACTION_UP, so the
 * snapshot must survive until that gesture completes.
 */
internal class SidebarOutsideGestureSnapshot {
    private var popupWasOpenAtStart = false

    fun begin(popupWasOpen: Boolean) {
        popupWasOpenAtStart = popupWasOpen
    }

    fun finish(): Boolean {
        val result = popupWasOpenAtStart
        popupWasOpenAtStart = false
        return result
    }

    fun cancel() {
        popupWasOpenAtStart = false
    }
}
