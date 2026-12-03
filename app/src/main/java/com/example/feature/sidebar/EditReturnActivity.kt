package com.example.feature.sidebar

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.example.core.LogKeeper

/**
 * Transparent root of an isolated task used only when an overlay launches an editor.
 * It deliberately remains underneath the editor and finishes as soon as that editor returns.
 */
class EditReturnActivity : Activity() {

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return

        val target = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EditNavigation.EXTRA_TARGET_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(EditNavigation.EXTRA_TARGET_INTENT) as? Intent
        }

        if (target == null) {
            LogKeeper.log(this, "EditNavigation", "Return task started without an editor target")
            finish()
            return
        }

        target.flags = EditNavigation.normalizeTargetFlags(target.flags)
        LogKeeper.log(
            this,
            "EditNavigation",
            "Return task opened ${target.component?.className ?: "editor"}"
        )
        try {
            startActivityForResult(target, EditNavigation.REQUEST_EDITOR)
        } catch (error: Exception) {
            LogKeeper.logError(this, "EditNavigation", "Could not open editor target", error)
            finish()
        }
    }

    @Deprecated("Deprecated in Android, retained for compatibility with the existing Activity result contract")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == EditNavigation.REQUEST_EDITOR) {
            LogKeeper.log(this, "EditNavigation", "Editor returned; restoring previous task")
            finish()
            overridePendingTransition(0, 0)
        }
    }
}
