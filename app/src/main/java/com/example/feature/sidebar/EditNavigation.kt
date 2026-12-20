package com.example.feature.sidebar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.example.core.LogKeeper

/**
 * Keeps editor Back navigation attached to the screen that launched the editor.
 *
 * Activity callers launch directly in their existing task. Overlay/service callers have no
 * Activity back stack, so they use an isolated transparent task whose root remains underneath
 * the editor until it returns. The root then finishes, revealing the task that was underneath
 * the overlay before editing began.
 */
object EditNavigation {
    const val EXTRA_TARGET_INTENT = "com.example.extra.EDIT_RETURN_TARGET"
    internal const val REQUEST_EDITOR = 0xE17

    private val taskSteeringFlags =
        Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TASK or
            Intent.FLAG_ACTIVITY_TASK_ON_HOME or
            Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
            Intent.FLAG_ACTIVITY_CLEAR_WHEN_TASK_RESET or
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT

    internal fun normalizeTargetFlags(flags: Int): Int =
        flags and taskSteeringFlags.inv()

    fun launch(context: Context, targetIntent: Intent) {
        val target = Intent(targetIntent).apply {
            flags = normalizeTargetFlags(flags)
        }
        val callerActivity = context.findActivity()
        val routeMetadata = "pageIdPresent=${!target.getStringExtra("PAGE_ID").isNullOrBlank()} " +
            "containerIdPresent=${!target.getStringExtra("CONTAINER_ID").isNullOrBlank()} " +
            "folderUuidPresent=${!target.getStringExtra("FOLDER_UUID").isNullOrBlank()} " +
            "itemIdPresent=${!target.getStringExtra("item_id").isNullOrBlank()} " +
            "pwaIdPresent=${!target.getStringExtra("PWA_ID").isNullOrBlank()} " +
            "editElementIdPresent=${!target.getStringExtra("EDIT_ELEMENT_ID").isNullOrBlank()}"
        if (callerActivity != null) {
            LogKeeper.writeLog(
                "EditNavigation",
                "Launching ${target.component?.className ?: "editor"} in caller task; $routeMetadata"
            )
            callerActivity.startActivity(target)
            return
        }

        val returnIntent = Intent(context, EditReturnActivity::class.java).apply {
            putExtra(EXTRA_TARGET_INTENT, target)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        LogKeeper.writeLog(
            "EditNavigation",
            "Launching ${target.component?.className ?: "editor"} through isolated return task; $routeMetadata"
        )
        context.startActivity(returnIntent)
    }

    private fun Context.findActivity(): Activity? {
        var current: Context = this
        while (true) {
            if (current is Activity) return current
            if (current !is ContextWrapper) return null
            val next = current.baseContext
            if (next == null || next === current) return null
            current = next
        }
    }
}
