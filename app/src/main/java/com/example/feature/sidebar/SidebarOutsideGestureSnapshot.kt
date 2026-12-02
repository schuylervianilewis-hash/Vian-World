package com.example.feature.sidebar

/**
 * Remembers a just-dismissed popup briefly because PopupWindow may process its outside-touch
 * dismissal before the underlying full-screen shield receives ACTION_DOWN.
 */
internal class TransientUiDismissGrace(private val graceMillis: Long = 250L) {
    private var dismissedAtUptimeMs: Long? = null

    fun markDismissed(uptimeMillis: Long) {
        dismissedAtUptimeMs = uptimeMillis
    }

    fun clear() {
        dismissedAtUptimeMs = null
    }

    fun isRecent(uptimeMillis: Long): Boolean {
        val dismissedAt = dismissedAtUptimeMs ?: return false
        return uptimeMillis >= dismissedAt && uptimeMillis - dismissedAt <= graceMillis
    }
}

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
