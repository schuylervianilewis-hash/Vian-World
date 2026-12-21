package shura.home.dialogs

import android.app.Activity
import android.graphics.Bitmap
import android.app.AlertDialog
import shura.home.R

/**
 * One Launcher-styled icon-choice surface shared by Launcher items and Sidebar mini-apps.
 * Callers own image acquisition and persistence so their existing storage formats stay separate.
 */
object LauncherIconPickerDialog {
    fun show(
        activity: Activity,
        onChooseImage: () -> Unit,
        onIconSelected: (Bitmap) -> Unit,
        onReset: () -> Unit,
        onChooseApp: (() -> Unit)? = null
    ) {
        val options = arrayOf(
            activity.getString(R.string.choose_from_gallery),
            activity.getString(R.string.choose_from_apps),
            activity.getString(R.string.choose_from_symbols),
            activity.getString(R.string.reset_to_default_icon)
        )

        AlertDialog.Builder(activity)
            .setTitle(R.string.change_icon)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> onChooseImage()
                    1 -> if (onChooseApp != null) onChooseApp() else PickAppIconDialog(activity, onIconSelected)
                    2 -> PickSymbolDialog(activity, onIconSelected)
                    3 -> onReset()
                }
            }
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .show()
    }
}
