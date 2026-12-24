package com.example.feature.sidebar

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.core.IconCacheManager
import com.example.core.LogKeeper
import com.example.feature.element.ElementIdParser
import java.io.File
import kotlinx.coroutines.launch
import shura.home.dialogs.LauncherIconPickerDialog

/**
 * A real edit surface for a Sidebar floating mini-app.
 *
 * The action itself is fixed; icon selection/reset lives inside this editor rather than
 * being exposed as a separate long-press menu action. Icon choices use the same Launcher
 * picker UI while Sidebar continues to persist icons under its own element ID.
 */
class FloatingMiniAppEditActivity : ComponentActivity() {
    private var itemId: String? = null
    private lateinit var iconPreview: ImageView
    private var iconSaveInProgress = false

    private val galleryPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = itemId
        if (uri != null && !id.isNullOrBlank() && !iconSaveInProgress) {
            iconSaveInProgress = true
            lifecycleScope.launch {
                try {
                    if (com.example.core.SidebarElementLockStore.isLockedBlocking(this@FloatingMiniAppEditActivity, id)) {
                        Toast.makeText(this@FloatingMiniAppEditActivity, "Unlock this Sidebar element before changing its icon", Toast.LENGTH_SHORT).show()
                        finish()
                        return@launch
                    }
                    val saved = IconCacheManager.saveCustomIconFromUri(this@FloatingMiniAppEditActivity, id, uri)
                    if (saved != null) {
                        notifyIconUpdated(id)
                        Toast.makeText(this@FloatingMiniAppEditActivity, "Icon updated", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@FloatingMiniAppEditActivity, "Failed to process image", Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    iconSaveInProgress = false
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        itemId = intent.getStringExtra(EXTRA_ITEM_ID)

        val parsed = itemId?.let { ElementIdParser.parse(this, it) }
        if (!itemId.isNullOrBlank() && com.example.core.SidebarElementLockStore.isLockedBlocking(this, itemId!!)) {
            Toast.makeText(this, "Unlock this Sidebar element before editing it", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val itemIdPresent = !itemId.isNullOrBlank()
        val isFloatingMiniApp = itemId?.let(SidebarActionMenuHelper::isFloatingMiniAppElementId) == true
        val parsedSystemAction = parsed is SidebarItem.SystemAction
        if (!itemIdPresent || !isFloatingMiniApp || !parsedSystemAction) {
            LogKeeper.writeLog(
                "EditNavigation",
                "FloatingMiniAppEdit rejected itemIdPresent=$itemIdPresent floatingMiniApp=$isFloatingMiniApp parsedSystemAction=$parsedSystemAction"
            )
            finish()
            return
        }

        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((20 * density).toInt(), (20 * density).toInt(), (20 * density).toInt(), (20 * density).toInt())
            setBackgroundColor(Color.parseColor("#1E1E2E"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val title = TextView(this).apply {
            text = "Edit floating mini-app"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val label = TextView(this).apply {
            text = parsed.label
            setTextColor(Color.LTGRAY)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, (8 * density).toInt(), 0, (18 * density).toInt())
        }
        root.addView(label)

        iconPreview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding((8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 16 * density
                setColor(Color.parseColor("#2A2A3C"))
                setStroke((1 * density).toInt(), Color.parseColor("#44445A"))
            }
        }
        root.addView(iconPreview, LinearLayout.LayoutParams(
            (88 * density).toInt(),
            (88 * density).toInt()
        ).apply {
            bottomMargin = (20 * density).toInt()
        })

        val changeIcon = Button(this).apply {
            text = "Change Icon"
            setOnClickListener {
                if (iconSaveInProgress) {
                    Toast.makeText(this@FloatingMiniAppEditActivity, "Please wait for the icon to finish saving", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val id = itemId ?: return@setOnClickListener
                LauncherIconPickerDialog.show(
                    activity = this@FloatingMiniAppEditActivity,
                    onChooseImage = { galleryPicker.launch("image/*") },
                    onIconSelected = { bitmap ->
                        if (iconSaveInProgress) {
                            Toast.makeText(this@FloatingMiniAppEditActivity, "Please wait for the icon to finish saving", Toast.LENGTH_SHORT).show()
                        } else {
                            iconSaveInProgress = true
                            lifecycleScope.launch {
                                try {
                                    if (com.example.core.SidebarElementLockStore.isLockedBlocking(this@FloatingMiniAppEditActivity, id)) {
                                        Toast.makeText(this@FloatingMiniAppEditActivity, "Unlock this Sidebar element before changing its icon", Toast.LENGTH_SHORT).show()
                                        finish()
                                        return@launch
                                    }
                                    val saved = IconCacheManager.saveCustomIconFromBitmap(
                                        this@FloatingMiniAppEditActivity,
                                        id,
                                        bitmap
                                    )
                                    if (saved != null) {
                                        notifyIconUpdated(id)
                                        Toast.makeText(this@FloatingMiniAppEditActivity, "Icon updated", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(this@FloatingMiniAppEditActivity, "Unable to save that icon", Toast.LENGTH_SHORT).show()
                                    }
                                } finally {
                                    iconSaveInProgress = false
                                }
                            }
                        }
                    },
                    onReset = {
                        if (com.example.core.SidebarElementLockStore.isLockedBlocking(this@FloatingMiniAppEditActivity, id)) {
                            Toast.makeText(this@FloatingMiniAppEditActivity, "Unlock this Sidebar element before changing its icon", Toast.LENGTH_SHORT).show()
                            finish()
                            return@show
                        }
                        IconCacheManager.removeCustomIcon(this@FloatingMiniAppEditActivity, id)
                        notifyIconUpdated(id)
                        Toast.makeText(this@FloatingMiniAppEditActivity, "Icon reset to default", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
        root.addView(changeIcon, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val done = Button(this).apply {
            text = "Done"
            setOnClickListener { finish() }
        }
        root.addView(done, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (10 * density).toInt()
        })

        setContentView(root)
        refreshIconPreview()
    }

    override fun finish() {
        if (iconSaveInProgress) {
            Toast.makeText(this, "Please wait for the icon to finish saving", Toast.LENGTH_SHORT).show()
            return
        }
        super.finish()
    }

    private fun notifyIconUpdated(id: String) {
        sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
            putExtra("item_id", id)
        })
        refreshIconPreview()
    }

    private fun refreshIconPreview() {
        val id = itemId ?: return
        val customFile: File = IconCacheManager.getCustomIconFile(this, id)
        val customBitmap = if (customFile.isFile && customFile.length() > 0L) {
            BitmapFactory.decodeFile(customFile.absolutePath)
        } else null

        if (customBitmap != null) {
            iconPreview.setImageBitmap(customBitmap)
        } else {
            val parsed = ElementIdParser.parse(this, id) as? SidebarItem.SystemAction
            if (parsed != null) iconPreview.setImageResource(parsed.iconResId)
            else iconPreview.setImageResource(android.R.drawable.ic_menu_view)
        }
    }

    companion object {
        const val EXTRA_ITEM_ID = "item_id"
    }
}
