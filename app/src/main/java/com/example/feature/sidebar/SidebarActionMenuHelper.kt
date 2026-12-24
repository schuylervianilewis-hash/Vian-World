package com.example.feature.sidebar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import org.fossify.commons.helpers.ensureBackgroundThread
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView

/**
 * Unified action popup menu helper for Sidebar elements and folders.
 * Enforces consistent visual style across HybridGridPageView, AppsPageView, and WidgetsGridPageView:
 * - White pill background (Color.WHITE)
 * - Black symbol/icon (Color.BLACK)
 * - Black text (Color.BLACK)
 * - Uniform pill height (38dp)
 * - Uniform width (140dp)
 * - Pill corner radius (19dp)
 * - Uniform horizontal padding (14dp)
 * - Vertically aligned icon (18dp) + text (14sp)
 * - Consistent vertical margins (6dp)
 */
internal enum class SidebarIconEditRoute {
    FLOATING_MINI_APP,
    APP_ICON
}

object SidebarActionMenuHelper {

    /**
     * Floating mini-app element IDs may carry a serialized suffix after the canonical action.
     * Classify by the canonical action so every catalogue item behaves consistently in all grids.
     */
    internal fun resolveIconEditRoute(itemId: String, isApp: Boolean): SidebarIconEditRoute? = when {
        isFloatingMiniAppElementId(itemId) -> SidebarIconEditRoute.FLOATING_MINI_APP
        isApp -> SidebarIconEditRoute.APP_ICON
        else -> null
    }

    fun isFloatingMiniAppElementId(itemId: String): Boolean {
        val canonicalId = com.example.feature.element.SidebarElementInstanceId.unwrap(itemId)
        if (!canonicalId.startsWith("system:")) return false
        val action = canonicalId.removePrefix("system:").substringBefore(':')
        return action.isNotBlank() && ALL_FLOATING_WINDOWS.any { it.action == action }
    }

    data class ActionMenuItem(
        val title: String,
        val iconResId: Int? = null,
        val onClick: () -> Unit
    )

    /**
     * Lock-aware long-press menu. A locked element exposes only Unlock; unlocked elements
     * retain their existing actions plus Lock.
     */
    fun showForElement(
        anchorView: View,
        elementId: String,
        elementTitle: String,
        items: List<ActionMenuItem>,
        preferredX: Int? = null,
        preferredY: Int? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        val context = anchorView.context
        ensureBackgroundThread {
            val locked = try {
                com.example.core.SidebarElementLockStore.isLocked(context, elementId)
            } catch (_: Exception) {
                true
            }
            Handler(Looper.getMainLooper()).post {
                val visibleItems = if (locked) {
                    listOf(
                        ActionMenuItem("Unlock", android.R.drawable.ic_menu_revert) {
                            ensureBackgroundThread {
                                val stillLocked = try {
                                    com.example.core.SidebarElementLockStore.isLocked(context, elementId)
                                } catch (_: Exception) {
                                    true
                                }
                                Handler(Looper.getMainLooper()).post {
                                    if (stillLocked) {
                                        try {
                                            context.startActivity(
                                                android.content.Intent(context, SidebarElementLaunchActivity::class.java)
                                                    .putExtra(SidebarElementLaunchActivity.EXTRA_ELEMENT_ID, elementId)
                                                    .putExtra(SidebarElementLaunchActivity.EXTRA_ELEMENT_TITLE, elementTitle)
                                                    .putExtra(SidebarElementLaunchActivity.EXTRA_UNLOCK_ONLY, true)
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        } catch (_: Exception) {
                                            android.widget.Toast.makeText(context, "Unable to unlock this Sidebar element", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        android.widget.Toast.makeText(context, "This Sidebar element is already unlocked", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    )
                } else {
                    val lockAction = ActionMenuItem("Lock", android.R.drawable.ic_lock_lock) {
                        ensureBackgroundThread {
                            val stillLocked = try {
                                com.example.core.SidebarElementLockStore.isLocked(context, elementId)
                            } catch (_: Exception) {
                                true
                            }
                            Handler(Looper.getMainLooper()).post {
                                if (stillLocked) {
                                    android.widget.Toast.makeText(context, "This Sidebar element is already locked", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    ensureBackgroundThread {
                                        try {
                                            val changed = com.example.core.SidebarElementLockStore.setLocked(context, elementId, elementTitle, true)
                                            Handler(Looper.getMainLooper()).post {
                                                val message = if (changed) "Sidebar element locked" else "Could not lock this Sidebar element"
                                                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        } catch (_: Exception) {
                                            Handler(Looper.getMainLooper()).post {
                                                android.widget.Toast.makeText(context, "Could not lock this Sidebar element", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    listOf(lockAction) + items.map { item ->
                        ActionMenuItem(item.title, item.iconResId) {
                            ensureBackgroundThread {
                                val stillLocked = try {
                                    com.example.core.SidebarElementLockStore.isLocked(context, elementId)
                                } catch (_: Exception) {
                                    true
                                }
                                Handler(Looper.getMainLooper()).post {
                                    if (stillLocked) {
                                        android.widget.Toast.makeText(context, "Unlock this Sidebar element before editing or moving it", android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        item.onClick()
                                    }
                                }
                            }
                        }
                    }
                }
                if (visibleItems.isNotEmpty()) {
                    show(anchorView, visibleItems, preferredX, preferredY, onDismiss)
                }
            }
        }
    }

    fun show(
        anchorView: View,
        items: List<ActionMenuItem>,
        preferredX: Int? = null,
        preferredY: Int? = null,
        onDismiss: (() -> Unit)? = null
    ): PopupWindow {
        val context = anchorView.context
        val density = context.resources.displayMetrics.density

        val pillWidthPx = (176 * density).toInt()
        val pillHeightPx = (52 * density).toInt()
        val cornerRadiusPx = 26f * density
        val padHorizontalPx = (18 * density).toInt()
        val iconSizePx = (24 * density).toInt()
        val marginVerticalPx = (8 * density).toInt()

        val rootLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
        }

        var popup: PopupWindow? = null

        items.forEachIndexed { index, item ->
            val pillLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(pillWidthPx, pillHeightPx).apply {
                    setMargins(0, if (index == 0) 0 else marginVerticalPx, 0, 0)
                }

                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = cornerRadiusPx
                    setColor(Color.WHITE)
                    setStroke((1 * density).toInt(), Color.parseColor("#E0E0E0"))
                }
                background = bg
                setPadding(padHorizontalPx, 0, padHorizontalPx, 0)
                isClickable = true
                isFocusable = true

                // Icon
                if (item.iconResId != null && item.iconResId != 0) {
                    val iconView = ImageView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(iconSizePx, iconSizePx).apply {
                            marginEnd = (14 * density).toInt()
                        }
                        setImageResource(item.iconResId)
                        setColorFilter(Color.BLACK)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    addView(iconView)
                }

                // Text
                val textView = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    text = item.title
                    setTextColor(Color.BLACK)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                }
                addView(textView)

                setOnClickListener {
                    popup?.dismiss()
                    item.onClick()
                }
            }
            rootLayout.addView(pillLayout)
        }

        rootLayout.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)

        val popupWindow = PopupWindow(
            rootLayout,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                windowLayoutType = WindowManager.LayoutParams.TYPE_PHONE
            }
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            elevation = 12f * density
            setOnDismissListener {
                onDismiss?.invoke()
            }
        }
        popup = popupWindow

        val location = IntArray(2)
        anchorView.getLocationOnScreen(location)
        val x = preferredX ?: location[0]
        var y = preferredY ?: (location[1] - rootLayout.measuredHeight)
        if (y < 0) {
            y = location[1] + anchorView.height
        }

        popupWindow.showAtLocation(anchorView, Gravity.NO_GRAVITY, x, y)
        return popupWindow
    }
}
