package com.example

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.core.IconCacheManager
import com.example.core.LogKeeper
import kotlinx.coroutines.launch
import shura.home.dialogs.PickAppIconDialog
import shura.home.helpers.IconCache

class IconPickerActivity : ComponentActivity() {

    private var targetItemId: String? = null

    private val safImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && !targetItemId.isNullOrEmpty()) {
            val itemId = targetItemId!!
            lifecycleScope.launch {
                val bitmap = IconCacheManager.saveCustomIconFromUri(this@IconPickerActivity, itemId, uri)
                if (bitmap != null) {
                    Toast.makeText(this@IconPickerActivity, "Icon updated & compressed successfully", Toast.LENGTH_SHORT).show()
                    val intent = Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                        putExtra("item_id", itemId)
                    }
                    sendBroadcast(intent)
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(this@IconPickerActivity, "Failed to process image", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            finish()
        }
    }

    private fun showInstalledAppPicker() {
        val targetId = targetItemId ?: return
        if (IconCache.launchers.isNotEmpty()) {
            PickAppIconDialog(this) { selectedBitmap ->
                lifecycleScope.launch {
                    val savedBitmap = IconCacheManager.saveCustomIconFromBitmap(
                        this@IconPickerActivity,
                        targetId,
                        selectedBitmap
                    )
                    if (savedBitmap != null) {
                        Toast.makeText(this@IconPickerActivity, "Launcher app icon copied and saved", Toast.LENGTH_SHORT).show()
                        sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                            putExtra("item_id", targetId)
                        })
                        setResult(Activity.RESULT_OK)
                        finish()
                    } else {
                        Toast.makeText(this@IconPickerActivity, "Unable to save that app icon", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            return
        }
        showInstalledAppPickerFallback()
    }

    /** Fallback for a cold launcher cache; retains the same searchable installed-app choice. */
    private fun showInstalledAppPickerFallback() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installedApps = packageManager.queryIntentActivities(launchIntent, 0)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName
                if (packageName == this@IconPickerActivity.packageName) return@mapNotNull null
                val label = resolveInfo.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                if (label.isBlank()) return@mapNotNull null
                packageName to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }

        if (installedApps.isEmpty()) {
            Toast.makeText(this, "No installed app icons are available", Toast.LENGTH_SHORT).show()
            return
        }

        val density = resources.displayMetrics.density
        val filteredApps = installedApps.toMutableList()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), 0)
        }
        val search = EditText(this).apply {
            hint = "Search installed apps"
            isSingleLine = true
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
        }
        val list = ListView(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filteredApps.map { it.second }.toMutableList())
        list.adapter = adapter
        content.addView(search, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (52 * density).toInt()
        ))
        content.addView(list, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (420 * density).toInt()
        ))

        val dialog = AlertDialog.Builder(this)
            .setTitle("Choose an installed app icon")
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim()?.lowercase().orEmpty()
                val matches = if (query.isEmpty()) installedApps else installedApps.filter {
                    it.second.lowercase().contains(query)
                }
                filteredApps.clear()
                filteredApps.addAll(matches)
                adapter.clear()
                adapter.addAll(matches.map { it.second })
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        list.setOnItemClickListener { _, _, which, _ ->
            val sourcePackage = filteredApps.getOrNull(which)?.first ?: return@setOnItemClickListener
            val targetId = targetItemId ?: return@setOnItemClickListener
            lifecycleScope.launch {
                val bitmap = IconCacheManager.saveCustomIconFromPackage(
                    this@IconPickerActivity,
                    targetId,
                    sourcePackage
                )
                if (bitmap != null) {
                    Toast.makeText(this@IconPickerActivity, "Icon copied and saved", Toast.LENGTH_SHORT).show()
                    sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                        putExtra("item_id", targetId)
                    })
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(this@IconPickerActivity, "Unable to copy that app icon", Toast.LENGTH_SHORT).show()
                }
            }
            dialog.dismiss()
        }
        dialog.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        targetItemId = intent.getStringExtra("item_id")
        if (targetItemId.isNullOrEmpty()) {
            finish()
            return
        }

        val density = resources.displayMetrics.density
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E2E"))
            val pad = (20 * density).toInt()
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val titleView = TextView(this).apply {
            text = "Change Icon"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (16 * density).toInt())
        }
        rootLayout.addView(titleView)

        fun createOptionButton(label: String, iconRes: Int, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val pad = (14 * density).toInt()
                setPadding(pad, pad, pad, pad)
                val bg = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A2A3C"))
                    cornerRadius = 12 * density
                    setStroke(1, Color.parseColor("#44445A"))
                }
                background = bg
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, 0, (12 * density).toInt())
                }

                val iv = ImageView(this@IconPickerActivity).apply {
                    setImageResource(iconRes)
                    setColorFilter(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()).apply {
                        marginEnd = (12 * density).toInt()
                    }
                }
                val tv = TextView(this@IconPickerActivity).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    textSize = 15f
                }
                addView(iv)
                addView(tv)
                setOnClickListener { onClick() }
            }
        }

        // Option 1: Gallery / SAF (Storage Access Framework)
        val galleryBtn = createOptionButton("Select Image from Storage (SAF)", android.R.drawable.ic_menu_gallery) {
            safImageLauncher.launch("image/*")
        }
        rootLayout.addView(galleryBtn)

        // Option 2: Snapshot an installed launcher's icon into this Sidebar element.
        val installedAppBtn = createOptionButton(
            "Choose Icon from Installed App",
            android.R.drawable.ic_menu_view
        ) {
            showInstalledAppPicker()
        }
        rootLayout.addView(installedAppBtn)

        // Option 3: Reset Icon
        val resetBtn = createOptionButton("Reset to Default Icon", android.R.drawable.ic_menu_revert) {
            targetItemId?.let { id ->
                IconCacheManager.evictIcon(this, id)
                sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                    putExtra("item_id", id)
                })
            }
            Toast.makeText(this, "Icon reset to default", Toast.LENGTH_SHORT).show()
            if (intent.getBooleanExtra("DEFER_ICON_RESET", false)) {
                setResult(Activity.RESULT_OK, Intent().putExtra("ICON_RESET", true))
            } else {
                setResult(Activity.RESULT_OK)
            }
            finish()
        }
        rootLayout.addView(resetBtn)

        setContentView(rootLayout)
    }
}
