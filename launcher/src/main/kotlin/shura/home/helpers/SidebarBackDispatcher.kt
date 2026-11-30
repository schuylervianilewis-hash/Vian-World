package shura.home.helpers

import android.content.Context
import android.net.Uri

/**
 * Synchronous Back handoff from the launcher (:home) process to Sidebar's main process.
 * A process-local callback cannot bridge these processes, so the app module exposes a
 * same-UID, non-exported ContentProvider endpoint.
 */
object SidebarBackDispatcher {
    private val BACK_URI: Uri = Uri.parse("content://shura.el.viabhronicat.sidebar.back")
    private const val METHOD_DISPATCH_BACK = "dispatch_back"
    private const val EXTRA_HANDLED = "handled"

    fun dispatchBack(context: Context): Boolean {
        return try {
            context.contentResolver.call(BACK_URI, METHOD_DISPATCH_BACK, null, null)
                ?.getBoolean(EXTRA_HANDLED, false) == true
        } catch (_: Exception) {
            false
        }
    }
}
