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
import android.widget.ScrollView
import androidx.activity.ComponentActivity

/**
 * Child page of Add Element for privacy, security, recording-history, and integrated Shield actions.
 * Selecting an option returns its stable element ID; actions execute only when the placed element is tapped.
 */
class PrivacySecurityPickerActivity : ComponentActivity() {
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
            text = "Privacy & Security"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
        }
        toolbar.addView(back)
        toolbar.addView(title)
        root.addView(toolbar)

        val optionsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, (24 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val optionsScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(optionsContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(optionsScroll)

        fun addOption(iconRes: Int, label: String, description: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (16 * density).toInt(),
                    (16 * density).toInt(),
                    (16 * density).toInt(),
                    (16 * density).toInt()
                )
                isClickable = true
                isFocusable = true
                val value = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
                setBackgroundResource(value.resourceId)
                setOnClickListener { action() }
            }
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    (28 * density).toInt(),
                    (28 * density).toInt()
                ).apply { marginEnd = (16 * density).toInt() }
            }
            val textColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val heading = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
            }
            val supporting = TextView(this).apply {
                text = description
                setTextColor(Color.LTGRAY)
                textSize = 12f
                setPadding(0, (4 * density).toInt(), 0, 0)
            }
            textColumn.addView(heading)
            textColumn.addView(supporting)
            row.addView(icon)
            row.addView(textColumn)
            optionsContainer.addView(row)
            optionsContainer.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (1 * density).toInt()
                )
                setBackgroundColor(Color.parseColor("#292929"))
            })
        }

        addOption(
            android.R.drawable.ic_lock_lock,
            "Internet Pause",
            "Add the existing Firewall Internet Pause control to this Sidebar page."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:internet_pause")
                    .putExtra("DISPLAY_NAME", "Internet Pause")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_lock_lock,
            "Privacy Mode",
            "Add the existing Privacy Mode settings shortcut to this Sidebar page."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "settings_shortcut:vian_privacy_mode")
                    .putExtra("DISPLAY_NAME", "Privacy Mode")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_menu_search,
            "RF Radar",
            "Add RF Radar to this Sidebar page. Tap the placed element when you want to scan nearby Wi-Fi and Bluetooth Low Energy broadcasts."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:rf_radar")
                    .putExtra("DISPLAY_NAME", "RF Radar")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_menu_rotate,
            "Next VPN Profile",
            "Switch to the next saved WireGuard profile in VPN tab order without changing the global VPN switch."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:next_vpn_profile")
                    .putExtra("DISPLAY_NAME", "Next VPN Profile")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_lock_lock,
            "Firewall Toggle",
            "Turn the integrated Firewall protection on or off. Internet Pause prevents disabling it while active."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:firewall_toggle")
                    .putExtra("DISPLAY_NAME", "Firewall Toggle")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_menu_preferences,
            "Shield Settings",
            "Open the integrated Firewall and Shield settings."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:shield_settings")
                    .putExtra("DISPLAY_NAME", "Shield Settings")
            )
            finish()
        }

        addOption(
            android.R.drawable.ic_menu_save,
            "Recordings",
            "Browse all saved call and audio recordings."
        ) {
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putExtra("ELEMENT_ID", "system:recordings")
                    .putExtra("DISPLAY_NAME", "Recordings")
            )
            finish()
        }

        setContentView(root)
    }
}
