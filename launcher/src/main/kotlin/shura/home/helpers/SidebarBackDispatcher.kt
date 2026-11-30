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
    private const val METHOD_START_SERVICE = "start_service_if_configured"
    private const val EXTRA_HANDLED = "handled"
    private const val EXTRA_SERVICE_REQUESTED = "service_requested"

    fun ensureServiceStarted(context: Context): Boolean {
        return try {
            context.contentResolver.call(BACK_URI, METHOD_START_SERVICE, null, null)
                ?.getBoolean(EXTRA_SERVICE_REQUESTED, false) == true
        } catch (_: Exception) {
            false
        }
    }

    fun dispatchBack(context: Context): Boolean {
        return try {
            context.contentResolver.call(BACK_URI, METHOD_DISPATCH_BACK, null, null)
                ?.getBoolean(EXTRA_HANDLED, false) == true
        } catch (_: Exception) {
            false
        }
    }
}
