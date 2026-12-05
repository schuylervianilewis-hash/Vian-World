package com.example.feature.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.example.feature.language.LanguageFeatureSettings

/**
 * Child picker for floating-window mini-app elements.
 * Selection returns to AddElementActivity so its existing placement/session flow stays authoritative.
 */
class FloatingWindowMiniAppsPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (56 * density).toInt()
            )
            setBackgroundColor(Color.parseColor("#1DB954"))
        }
        val back = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_revert)
            setColorFilter(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                (24 * density).toInt(),
                (24 * density).toInt()
            ).apply { marginEnd = (16 * density).toInt() }
            setOnClickListener { finish() }
        }
        val title = TextView(this).apply {
            text = "Floating Window Mini-Apps"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
        }
        toolbar.addView(back)
        toolbar.addView(title)
        root.addView(toolbar)

        val languageSettings = LanguageFeatureSettings.getInstance(this)
        val pageId = intent.getStringExtra("PAGE_ID")
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: "sidebar"
        val isHybridGrid = intent.getBooleanExtra("IS_HYBRID_GRID", false)

        fun addOption(
            iconRes: Int,
            label: String,
            elementId: String,
            enabled: Boolean = true,
            tintIcon: Boolean = true
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (16 * density).toInt(),
                    (12 * density).toInt(),
                    (16 * density).toInt(),
                    (12 * density).toInt()
                )
                isClickable = enabled
                isFocusable = enabled
                alpha = if (enabled) 1f else 0.42f
                val value = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
                setBackgroundResource(value.resourceId)
                if (enabled) {
                    setOnClickListener {
                        if (elementId == "system:test_notes") {
                            com.example.core.LogKeeper.log(
                                this@FloatingWindowMiniAppsPickerActivity,
                                "MiniAppLaunchRouting",
                                "ROUTING_DIAG: ELEMENT_PICKER_ITEM_CLICKED elementId=system:test_notes isHybrid=$isHybridGrid pageId=$pageId containerId=$containerId"
                            )
                        }
                        if (intent.getBooleanExtra("KEEP_CHILD_PICKER_OPEN", false)) {
                            // The parent owns placement; this child stays visible for the next choice.
                            sendBroadcast(
                                Intent(AddElementActivity.ACTION_ADD_ELEMENT_CHILD_SELECTION)
                                    .setPackage(packageName)
                                    .putExtra("ELEMENT_ID", elementId)
                                    .putExtra("DISPLAY_NAME", label)
                            )
                        } else {
                            setResult(
                                Activity.RESULT_OK,
                                Intent()
                                    .putExtra("ELEMENT_ID", elementId)
                                    .putExtra("DISPLAY_NAME", label)
                            )
                            finish()
                        }
                    }
                }
            }
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                if (tintIcon) setColorFilter(Color.WHITE)
                alpha = if (enabled) 1f else 0.42f
                layoutParams = LinearLayout.LayoutParams(
                    (24 * density).toInt(),
                    (24 * density).toInt()
                ).apply { marginEnd = (16 * density).toInt() }
            }
            val text = TextView(this).apply {
                this.text = label
                setTextColor(Color.WHITE)
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                alpha = if (enabled) 1f else 0.42f
            }
            row.addView(icon)
            row.addView(text)
            root.addView(row)
            root.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (1 * density).toInt()
                )
                setBackgroundColor(Color.parseColor("#222222"))
            })
        }

        addOption(
            android.R.drawable.ic_menu_search,
            "Dictionary",
            "system:dictionary_floating",
            languageSettings.isDictionaryEnabled()
        )
        addOption(
            android.R.drawable.ic_menu_compass,
            "Translation",
            "system:translation_floating",
            languageSettings.isTranslationEnabled()
        )
        addOption(
            com.example.R.drawable.ic_literader_launcher,
            "eBook Reader",
            "system:ebook_reader",
            tintIcon = false
        )
        addOption(
            android.R.drawable.ic_menu_edit,
            "Note",
            "system:test_notes"
        )

        setContentView(root)
    }
}
