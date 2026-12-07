package com.example.feature.sidebar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.example.core.LogKeeper

/**
 * Launches app-owned full-screen destinations from Sidebar without reusing the app's
 * existing launcher task when the caller is a Service/application context.
 *
 * An isolated task lets Back return to the task that was foreground before Sidebar opened.
 * Activity callers keep the normal in-task navigation stack.
 */
object SidebarActivityLauncher {
    internal fun launchFlagsForTesting(hasActivityContext: Boolean): Int =
        if (hasActivityContext) 0 else {
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        }

    fun launch(context: Context, intent: Intent) {
        val activity = findActivity(context)
        val separateTask = activity == null
        if (activity != null) {
            activity.startActivity(intent)
        } else {
            intent.addFlags(launchFlagsForTesting(hasActivityContext = false))
            context.startActivity(intent)
        }
        LogKeeper.log(
            context,
            "SidebarActivityLaunch",
            "LAUNCH target=" + intent.component?.className.orEmpty() +
                " separateTask=" + separateTask
        )
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            // Test contexts and a few custom wrappers may have no base context.
            // Treat those as non-Activity contexts instead of dereferencing null.
            val base = current.baseContext ?: break
            if (base === current) break
            current = base
        }
        return current as? Activity
    }
}
