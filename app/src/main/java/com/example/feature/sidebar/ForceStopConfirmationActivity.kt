package com.example.feature.sidebar

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import com.example.core.LogKeeper
import com.example.utils.AppTrackerHelper

/** Main-process confirmation gate for the Force Stop Apps element. */
class ForceStopConfirmationActivity : Activity() {
    private val confirmationGuard = ForceStopConfirmationGuard()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val containerId = intent.getStringExtra(EXTRA_CONTAINER_ID)?.takeIf { it.isNotBlank() } ?: "sidebar"
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Start Force Stop Apps?")
            .setMessage("This will start the configured app sequence for this Sidebar container. Continue?")
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setPositiveButton("Start") { _, _ ->
                confirmationGuard.confirm {
                    val started = try {
                        AppTrackerHelper.startForceStopSequence(applicationContext, containerId)
                    } catch (e: Exception) {
                        LogKeeper.log(applicationContext, "ForceStopConfirmation", "Could not start sequence: ${e.message}")
                        false
                    }
                    LogKeeper.log(applicationContext, "ForceStopConfirmation", "Confirmed force-stop sequence (container=$containerId, started=$started)")
                }
                finish()
            }
            .create()
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnCancelListener { finish() }
        dialog.setOnDismissListener { if (!isFinishing) finish() }
        dialog.show()
    }

    companion object {
        const val EXTRA_CONTAINER_ID = "force_stop_container_id"
    }
}

/** One-shot guard against duplicate positive-button callbacks for the same dialog. */
internal class ForceStopConfirmationGuard {
    private var consumed = false

    @Synchronized
    fun confirm(onConfirmed: () -> Unit): Boolean {
        if (consumed) return false
        consumed = true
        onConfirmed()
        return true
    }
}
