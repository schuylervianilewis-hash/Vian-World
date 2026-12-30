package com.example.feature.sidebar
import com.example.feature.system_hub.VianSideAccessibilityService
import com.example.core.AppWidgetHelper
import com.example.feature.system_hub.DisplayHandler
import com.example.feature.system_hub.MediaVolumeHandler
import com.example.feature.system_hub.QuickTileHandler

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import kotlin.math.max
import android.widget.ScrollView
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.LinearLayout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class GridWidgetItem(
    val id: String,
    var cols: Int = 2,
    var rows: Int = 2,
    var x: Int = 0,
    var y: Int = 0
)

class WidgetsGridPageView(
    context: Context,
    private val pageId: String,
    private val scope: CoroutineScope,
    private val containerId: String = "sidebar",
    private val onClose: (() -> Unit)? = null,
    private val onHeightChanged: (Int) -> Unit
) : FrameLayout(context), SidebarPageControllable {

    var themeBackgroundDrawable: android.graphics.drawable.GradientDrawable? = null
        private set

    fun applyThemeBackground(bgColor: Int = 0, isRight: Boolean = true) {
        val finalColor = if (bgColor != 0) {
            bgColor
        } else {
            val opacity = prefs.getFloat("handle_${containerId}_sidebar_transparency", prefs.getFloat("sidebar_transparency", 0.9f))
            val alphaInt = (opacity * 255).toInt().coerceIn(0, 255)
            val colorHex = prefs.getString("handle_${containerId}_sidebar_color", prefs.getString("sidebar_color", "#1E1E2E")) ?: "#1E1E2E"
            val baseColor = try { Color.parseColor(colorHex) } catch (e: Exception) { Color.parseColor("#1E1E2E") }
            val r = Color.red(baseColor)
            val g = Color.green(baseColor)
            val b = Color.blue(baseColor)
            Color.argb(alphaInt, r, g, b)
        }

        val density = try { resources?.displayMetrics?.density ?: 1f } catch (_: Throwable) { 1f }
        val radius = 16f * density
        val bgDrawable = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(finalColor)
            cornerRadii = if (isRight) {
                floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, radius, radius)
            } else {
                floatArrayOf(0f, 0f, 0f, 0f, radius, radius, 0f, 0f)
            }
        }
        themeBackgroundDrawable = bgDrawable
        background = bgDrawable
    }

    private val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)

    private val appsManagerKey = run {
        val isolated = "wg_${containerId}_${pageId}"
        if (!prefs.contains(isolated) && prefs.contains("wg_${pageId}")) {
            val legacy = prefs.getString("wg_${pageId}", null)
            if (legacy != null) {
                prefs.edit().putString(isolated, legacy).apply()
            }
        }
        isolated
    }

    private val appsManager = SidebarAppsManager(context, prefs, scope, appsManagerKey) {
        post { loadWidgets() }
    }

    private val gridLayout = FrameLayout(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        clipChildren = false
        clipToPadding = false
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "WIDGET_ADDED_TO_GRID" || intent?.action == "UPDATE_GRID") {
                val targetPageId = intent.getStringExtra("PAGE_ID")
                val targetContainerId = intent.getStringExtra("CONTAINER_ID")
                if (targetPageId == pageId && (targetContainerId == null || targetContainerId == containerId)) {
                    val widgetId = intent.getIntExtra("WIDGET_ID", -1)
                    if (widgetId != -1) {
                        addWidgetIdToPrefs(widgetId)
                    }
                    val elementId = intent.getStringExtra("ELEMENT_ID")
                    if (elementId != null) {
                        addElementIdToPrefs(elementId)
                    }
                    loadWidgets()
                }
            }
        }
    }

    init {
        appsManager.ensureLoaded()
        com.example.core.LogKeeper.writeLog("WidgetsGrid", "Opened widgets grid page")
        clipChildren = false
        clipToPadding = false
        val scrollView = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            clipChildren = false
            clipToPadding = false
            addView(gridLayout)
        }
        addView(scrollView)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && oldw != w) {
            post { loadWidgets() }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        AppWidgetHelper.startListening(context)
        post { loadWidgets() }
        val filter = IntentFilter()
        filter.addAction("WIDGET_ADDED_TO_GRID")
        filter.addAction("UPDATE_GRID")
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        try {
            context.unregisterReceiver(receiver)
        } catch (e: Exception) {}
    }

    private fun getWidgetsPrefKey(): String {
        val isolatedKey = "handle_${containerId}_widgets_grid_$pageId"
        if (prefs.contains(isolatedKey)) return isolatedKey
        if (containerId.startsWith("handle_")) {
            val altKey = "${containerId}_widgets_grid_$pageId"
            if (prefs.contains(altKey)) {
                val altVal = prefs.getString(altKey, null)
                if (altVal != null) {
                    prefs.edit().putString(isolatedKey, altVal).apply()
                }
                return isolatedKey
            }
        }
        val legacyKey = "widgets_grid_$pageId"
        if (prefs.contains(legacyKey) && (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")) {
            val legacyVal = prefs.getString(legacyKey, null)
            if (legacyVal != null) {
                prefs.edit().putString(isolatedKey, legacyVal).apply()
            }
            return isolatedKey
        }
        return isolatedKey
    }

    private fun getWidgetsColsPrefKey(): String {
        val isolatedKey = "handle_${containerId}_widgets_grid_cols_$pageId"
        if (prefs.contains(isolatedKey)) return isolatedKey
        if (containerId.startsWith("handle_")) {
            val altKey = "${containerId}_widgets_grid_cols_$pageId"
            if (prefs.contains(altKey)) {
                val altCols = prefs.getInt(altKey, 3)
                prefs.edit().putInt(isolatedKey, altCols).apply()
                return isolatedKey
            }
        }
        val legacyKey = "widgets_grid_cols_$pageId"
        if (prefs.contains(legacyKey) && (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")) {
            val legacyCols = prefs.getInt(legacyKey, 3)
            prefs.edit().putInt(isolatedKey, legacyCols).apply()
            return isolatedKey
        }
        return isolatedKey
    }

    private fun getWidgetItems(): List<GridWidgetItem> {
        val jsonStr = prefs.getString(getWidgetsPrefKey(), "[]") ?: "[]"
        val arr = JSONArray(jsonStr)
        val list = mutableListOf<GridWidgetItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            if (obj != null) {
                val idStr = if (obj.has("id")) {
                    val rawId = obj.get("id")
                    if (rawId is Int) "widget:$rawId" else rawId.toString()
                } else ""
                if (idStr.isNotEmpty()) {
                    list.add(GridWidgetItem(
                        idStr,
                        obj.optInt("cols", 2),
                        obj.optInt("rows", 2),
                        obj.optInt("x", 0),
                        obj.optInt("y", 0)
                    ))
                }
            } else {
                val id = arr.optInt(i, -1)
                if (id != -1) {
                    list.add(GridWidgetItem("widget:$id", 2, 2, 0, 0))
                }
            }
        }
        return list
    }

    private fun saveWidgetItems(items: List<GridWidgetItem>) {
        val existingItems = getWidgetItems()
        val lockedIdentityChanged = com.example.core.SidebarElementLockStore.hasLockedElementMutation(
            context, existingItems.map { it.id }, items.map { it.id }
        )
        val lockedIds = com.example.core.SidebarElementLockStore.findLockedOrContainingLockedElements(
            context, existingItems.map { it.id }
        )
        val lockedLayoutChanged = existingItems.any { oldItem ->
            if (oldItem.id !in lockedIds) false
            else items.firstOrNull {
                shura.home.helpers.AppLockManager.getSidebarElementLockKey(it.id) ==
                    shura.home.helpers.AppLockManager.getSidebarElementLockKey(oldItem.id)
            } != oldItem
        }
        if (lockedIdentityChanged || lockedLayoutChanged) {
            android.widget.Toast.makeText(context, "Unlock this Sidebar element before changing its position or layout", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val arr = JSONArray()
        items.forEach { 
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("cols", it.cols)
            obj.put("rows", it.rows)
            obj.put("x", it.x)
            obj.put("y", it.y)
            arr.put(obj)
        }
        prefs.edit().putString(getWidgetsPrefKey(), arr.toString()).apply()
    }

    private fun addWidgetIdToPrefs(widgetId: Int) {
        val items = getWidgetItems().toMutableList()
        if (items.none { it.id == "widget:$widgetId" || it.id.startsWith("widget:$widgetId:") }) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val info = appWidgetManager.getAppWidgetInfo(widgetId)
            val totalCols = prefs.getInt(getWidgetsColsPrefKey(), 3)
            val density = context.resources.displayMetrics.density
            val cellW = if (width > 0) width / totalCols else (60 * density).toInt()
            val (cols, rows) = com.example.calculateWidgetSpan(info, totalCols, cellW, density)
            var targetY = 0
            for (it in items) {
                targetY = maxOf(targetY, it.y + it.rows)
            }
            items.add(GridWidgetItem("widget:$widgetId", cols, rows, 0, targetY))
            saveWidgetItems(items)
            com.example.core.LogKeeper.writeLog("WidgetsGrid", "Added widget:$widgetId (${cols}x${rows}) to page $pageId")
        }
    }
    
    private fun addElementIdToPrefs(elementId: String) {
        val items = getWidgetItems().toMutableList()
        if (items.none { it.id == elementId }) {
            var cols = 1
            var rows = 1
            if (elementId.startsWith("widget:")) {
                val wId = elementId.removePrefix("widget:").substringBefore(":").toIntOrNull()
                try {
                    val parts = elementId.split(":", limit = 3)
                    if (parts.size >= 3) {
                        val json = JSONObject(parts[2])
                        if (json.has("cols")) cols = json.getInt("cols")
                        if (json.has("rows")) rows = json.getInt("rows")
                    }
                } catch (e: Exception) {}
                if (wId != null && (cols <= 1 || rows <= 1)) {
                    val appWidgetManager = AppWidgetManager.getInstance(context)
                    val info = appWidgetManager.getAppWidgetInfo(wId)
                    val totalCols = prefs.getInt(getWidgetsColsPrefKey(), 3)
                    val density = context.resources.displayMetrics.density
                    val cellW = if (width > 0) width / totalCols else (60 * density).toInt()
                    val (calcCols, calcRows) = com.example.calculateWidgetSpan(info, totalCols, cellW, density)
                    cols = maxOf(cols, calcCols)
                    rows = maxOf(rows, calcRows)
                }
            }
            var targetY = 0
            for (it in items) {
                targetY = maxOf(targetY, it.y + it.rows)
            }
            items.add(GridWidgetItem(elementId, cols, rows, 0, targetY))
            saveWidgetItems(items)
            com.example.core.LogKeeper.writeLog("WidgetsGrid", "Added element:$elementId (${cols}x${rows}) to page $pageId")
        }
    }

    fun getCurrentHeightPx(): Int {
        if (gridLayout.childCount == 0) {
            return 0
        }
        val lpHeight = gridLayout.layoutParams?.height ?: 0
        if (lpHeight > 0) return lpHeight
        
        gridLayout.measure(
            View.MeasureSpec.makeMeasureSpec(context.resources.displayMetrics.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return gridLayout.measuredHeight
    }

    private fun loadWidgets() {
        if (width == 0) {
            return
        }
        gridLayout.removeAllViews()
        val totalCols = prefs.getInt(getWidgetsColsPrefKey(), 3)
        
        val gridWidth = width
        val cellWidth = gridWidth / totalCols
        val cellHeight = cellWidth 
        
        val items = getWidgetItems()
        if (items.isEmpty()) {
            val density = context.resources.displayMetrics.density
            val emptyHeight = (120 * density).toInt()
            val emptyView = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val pad = (16 * density).toInt()
                setPadding(pad, pad, pad, pad)
                val tv = TextView(context).apply {
                    text = "Empty Widget Grid\nTap to add widgets"
                    setTextColor(Color.LTGRAY)
                    textSize = 13f
                    gravity = Gravity.CENTER
                }
                addView(tv)
                setOnClickListener {
                    onEditClicked()
                }
            }
            gridLayout.addView(emptyView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, emptyHeight))
            gridLayout.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, emptyHeight)
            onHeightChanged(emptyHeight)
            return
        }
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHelper.getHost(context)
            
            
            var maxHeight = 0
            for (item in items) {
                try {
                    if (item.id.startsWith("widget:")) {
                        val wId = item.id.removePrefix("widget:").substringBefore(":").toIntOrNull() ?: continue
                        val info = appWidgetManager.getAppWidgetInfo(wId)
                        if (info != null) {
                            val hostView = host.createView(context, wId, info)
                            hostView.setPadding(0, 0, 0, 0)
                            hostView.clipChildren = false
                            hostView.clipToPadding = false
                            
                            val density = context.resources.displayMetrics.density
                            val cellWidthDp = if (cellWidth > 0) (cellWidth / density).toInt() else 60
                            val cellHeightDp = if (cellHeight > 0) (cellHeight / density).toInt() else 60
                            
                            val minWdp = if (android.os.Build.VERSION.SDK_INT >= 16 && info.minResizeWidth > 0) {
                                minOf(info.minWidth, info.minResizeWidth)
                            } else {
                                info.minWidth
                            }
                            val minHdp = if (android.os.Build.VERSION.SDK_INT >= 16 && info.minResizeHeight > 0) {
                                minOf(info.minHeight, info.minResizeHeight)
                            } else {
                                info.minHeight
                            }
                            val reqCols = if (cellWidthDp > 0 && minWdp > 0) Math.ceil(minWdp.toDouble() / cellWidthDp).toInt() else 1
                            val reqRows = if (cellHeightDp > 0 && minHdp > 0) Math.ceil(minHdp.toDouble() / cellHeightDp).toInt() else 1
                            
                            val wCols = minOf(totalCols, maxOf(item.cols, reqCols))
                            val wRows = maxOf(item.rows, reqRows)
                            
                            val widgetWidth = cellWidth * wCols
                            val widgetHeight = cellHeight * wRows
                            
                            val params = FrameLayout.LayoutParams(widgetWidth, widgetHeight).apply {
                                leftMargin = item.x * cellWidth
                                topMargin = item.y * cellHeight
                            }
                            gridLayout.addView(hostView, params)
                            com.example.core.SidebarElementLockStore.installWidgetInteractionGuard(
                                context, hostView, item.id,
                                info.loadLabel(context.packageManager).toString(), containerId
                            )
                            
                            hostView.post {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN) {
                                    val curDensity = context.resources.displayMetrics.density
                                    val wDp = if (hostView.width > 0) (hostView.width / curDensity).toInt() else (widgetWidth / curDensity).toInt()
                                    val hDp = if (hostView.height > 0) (hostView.height / curDensity).toInt() else (widgetHeight / curDensity).toInt()
                                    hostView.updateAppWidgetSize(null, wDp, hDp, wDp, hDp)
                                }
                            }
                            maxHeight = max(maxHeight, item.y * cellHeight + widgetHeight)
                            
                            hostView.setOnLongClickListener {
                                val menuItems = listOf(
                                    SidebarActionMenuHelper.ActionMenuItem(
                                        title = "App Info",
                                        iconResId = android.R.drawable.ic_menu_info_details
                                    ) {
                                        try {
                                            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = android.net.Uri.parse("package:${info.provider.packageName}")
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {}
                                    },
                                    SidebarActionMenuHelper.ActionMenuItem(
                                        title = "Remove",
                                        iconResId = android.R.drawable.ic_menu_delete
                                    ) {
                                        val newItems = items.toMutableList()
                                        newItems.removeAll { it.id == item.id }
                                        saveWidgetItems(newItems)
                                        context.sendBroadcast(Intent("WIDGET_ADDED_TO_GRID").apply {
                                            putExtra("PAGE_ID", pageId)
                                            putExtra("CONTAINER_ID", containerId)
                                            setPackage(context.packageName)
                                        })
                                    }
                                )
                                SidebarActionMenuHelper.showForElement(
                                    anchorView = hostView,
                                    elementId = item.id,
                                    elementTitle = info.loadLabel(context.packageManager).toString(),
                                    items = menuItems
                                )
                                true
                            }
                        }
                    } else {
                        val parsed = appsManager.parseId(item.id)
                        if (parsed != null) {
                            val elementView = android.view.LayoutInflater.from(context).inflate(com.example.R.layout.item_sidebar_app, null, false)
                            val icon = elementView.findViewById<android.widget.ImageView>(com.example.R.id.app_icon)
                            val label = elementView.findViewById<android.widget.TextView>(com.example.R.id.app_label)
                            
                            label.text = parsed.label
                            
                            scope.launch {
                                val bmp = appsManager.getIconBitmap(item.id)
                                if (bmp != null) {
                                    icon.setImageBitmap(bmp)
                                }
                            }
                            
                            elementView.setOnClickListener {
                                val shouldCloseSidebar = SidebarLaunchDisposition
                                    .shouldCloseSidebarAfterSuccessfulLaunch(parsed)
                                com.example.core.SidebarElementLockStore.dispatchClickIfLocked(
                                    context,
                                    item.id,
                                    parsed.label,
                                    containerId,
                                    closeSidebar = shouldCloseSidebar
                                ) {
                                    val handled = com.example.feature.element.ElementActionDispatcher.execute(
                                        context = context,
                                        item = parsed,
                                        containerId = containerId
                                    )
                                    com.example.core.LogKeeper.log(
                                        context,
                                        "SidebarElementDismissal",
                                        "WIDGETS_GRID_LAUNCH route=${parsed::class.java.simpleName} element=${item.id} handled=$handled closeRequested=$shouldCloseSidebar"
                                    )
                                    if (shouldCloseSidebar && handled) {
                                        onClose?.invoke()
                                            ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                    } else if (shouldCloseSidebar) {
                                        com.example.core.LogKeeper.log(
                                            context,
                                            "SidebarElementDismissal",
                                            "WIDGETS_GRID_CLOSE_SKIPPED_FAILED_LAUNCH element=${item.id}"
                                        )
                                    }
                                }
                            }
                            elementView.setOnLongClickListener {
                                SidebarActionMenuHelper.showForElement(
                                    anchorView = elementView,
                                    elementId = item.id,
                                    elementTitle = parsed.label,
                                    items = emptyList()
                                )
                                true
                            }
                            
                            val wCols = minOf(item.cols, totalCols)
                            val wRows = item.rows
                            
                            val params = FrameLayout.LayoutParams(cellWidth * wCols, cellHeight * wRows).apply {
                                leftMargin = item.x * cellWidth
                                topMargin = item.y * cellHeight
                            }
                            gridLayout.addView(elementView, params)
                            maxHeight = max(maxHeight, item.y * cellHeight + cellHeight * wRows)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            gridLayout.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, maxHeight)
            onHeightChanged(getCurrentHeightPx())
    }

    override fun onEditClicked() {
        val intent = android.content.Intent(context, com.example.WidgetsGridEditActivity::class.java).apply {
            putExtra("PAGE_ID", pageId)
            putExtra("CONTAINER_ID", containerId)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        EditNavigation.launch(context, intent)
        onClose?.invoke()
        context.sendBroadcast(android.content.Intent("com.example.CLOSE_SIDEBAR"))
    }
}
