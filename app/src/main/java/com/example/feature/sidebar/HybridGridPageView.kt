package com.example.feature.sidebar
import com.example.feature.system_hub.VianSideAccessibilityService
import com.example.core.AppWidgetHelper
import com.example.core.OverlaySyncManager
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
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import kotlin.math.max
import android.widget.ScrollView
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.GridLayoutManager

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject


class HybridGridPageView(
    context: Context,
    private val pageId: String,
    private val scope: CoroutineScope,
    private val containerId: String = "sidebar",
    private val onClose: (() -> Unit)? = null,
    private val onDimSidebar: ((Boolean) -> Unit)? = null,
    private val onHeightChanged: (Int) -> Unit
) : FrameLayout(context), SidebarPageControllable {

    private val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
    private var activeFolderPopup: PopupWindow? = null
    private val folderPopupToggleState = FolderPopupToggleState()
    private val folderPopupDismissTapGuard = FolderPopupDismissTapGuard()
    private val widgetConsumerTag = "hybrid-grid:" + containerId + ":" + pageId
    private var widgetListeningAcquired = false
    private var isPageSelected = true
    private var renderPosted = false
    private var gridReceiverRegistered = false
    private var forceRenderPending = false
    private var hasRenderedGrid = false
    private var lastRenderedItems: List<GridWidgetItem>? = null
    private var lastRenderedWidth = -1
    private var lastRenderedColumns = -1
    private val scrollPositionPrefKey = "handle_${containerId}_page_${pageId}_hybrid_scroll_y"
    private var savedScrollY = prefs.getInt(scrollPositionPrefKey, 0)
    private var gridAttachedAtElapsed = 0L
    private var firstGridFrameLogged = false
    private var activeFolderOpenedAtElapsed = 0L

    private val appsManagerKey = run {
        val isolated = "hg_${containerId}_${pageId}"
        if (!prefs.contains(isolated) && prefs.contains("hg_${pageId}")) {
            val legacy = prefs.getString("hg_${pageId}", null)
            if (legacy != null) {
                prefs.edit().putString(isolated, legacy).apply()
            }
        }
        isolated
    }

    private val appsManager = SidebarAppsManager(context, prefs, scope, appsManagerKey) {
        // Structural changes are detected by the render signature; icon broadcasts force refresh separately.
        loadWidgets()
    }

    private val gridLayout = FrameLayout(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        clipChildren = false
        clipToPadding = false
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "ELEMENT_ADDED_TO_HYBRID" || intent?.action == "UPDATE_GRID") {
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
                    loadWidgets(force = true)
                }
            } else if (intent?.action == "com.example.UPDATE_SIDEBAR_ICONS") {
                refreshElementIconsOnly()
            }
        }
    }

    private val scrollView = ScrollView(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        clipChildren = false
        clipToPadding = false
        addView(gridLayout)
    }

    init {
        appsManager.ensureLoaded()
        com.example.core.LogKeeper.writeLog("HybridGrid", "Opened widgets grid page")
        com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_VIEW_CREATED")
        clipChildren = false
        clipToPadding = false
        addView(scrollView)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && oldw != w) {
            loadWidgets()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        gridAttachedAtElapsed = android.os.SystemClock.elapsedRealtime()
        firstGridFrameLogged = false
        com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_ATTACHED")
        com.example.core.LogKeeper.logMemorySnapshot(context, "sidebar-grid-attached")
        registerGridReceiver()
        loadWidgets()
    }

    override fun onDetachedFromWindow() {
        onPageUnselected()
        unregisterGridReceiver()
        super.onDetachedFromWindow()
        appsManager.destroy()
        gridLayout.removeAllViews()
    }

    private fun registerGridReceiver() {
        if (!isPageSelected || gridReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction("ELEMENT_ADDED_TO_HYBRID")
            addAction("UPDATE_GRID")
            addAction("com.example.UPDATE_SIDEBAR_ICONS")
        }
        try {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            gridReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun unregisterGridReceiver() {
        if (!gridReceiverRegistered) return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {}
        gridReceiverRegistered = false
    }

    override fun onBackPressed(): Boolean {
        val popup = activeFolderPopup
        if (popup?.isShowing == true || folderPopupToggleState.activeFolderId != null) {
            dismissActiveFolderPopup()
            return true
        }
        activeFolderPopup = null
        return false
    }

    override fun onPageSelected() {
        isPageSelected = true
        registerGridReceiver()
        syncWidgetHostListening()
        if (!hasRenderedGrid) {
            loadWidgets()
        } else {
            val h = getCurrentHeightPx()
            if (h > 0) onHeightChanged(h)
        }
    }

    override fun onPageUnselected() {
        if (!isPageSelected) {
            dismissActiveFolderPopup()
            unregisterGridReceiver()
            syncWidgetHostListening()
            return
        }
        isPageSelected = false
        dismissActiveFolderPopup()
        unregisterGridReceiver()
        if (hasRenderedGrid) {
            savedScrollY = scrollView.scrollY
            prefs.edit().putInt(scrollPositionPrefKey, savedScrollY).apply()
        }
        // AppWidgetHostViews and rendered elements are expensive; release them off-screen.
        val releasedWidgetCount = getWidgetItems().count { it.id.startsWith("widget:") || it.id.startsWith("popup_widget:") }
        com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_PAGE_UNSELECTED releasedViews=${gridLayout.childCount} widgetViews=$releasedWidgetCount")
        gridLayout.removeAllViews()
        com.example.core.LogKeeper.logMemorySnapshot(context, "sidebar-grid-page-unselected")
        hasRenderedGrid = false
        syncWidgetHostListening()
    }

    private fun syncWidgetHostListening() {
        val needsWidgetHost = isPageSelected && getWidgetItems().any {
            it.id.startsWith("widget:") || it.id.startsWith("popup_widget:")
        }
        if (needsWidgetHost && !widgetListeningAcquired) {
            AppWidgetHelper.acquireListening(context, widgetConsumerTag)
            widgetListeningAcquired = true
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_WIDGET_HOST_ACQUIRED")
        } else if (!needsWidgetHost && widgetListeningAcquired) {
            AppWidgetHelper.releaseListening(widgetConsumerTag)
            widgetListeningAcquired = false
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_WIDGET_HOST_RELEASED")
        }
    }

    override fun onTrimMemory(level: Int) {
        com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_TRIM_MEMORY level=$level selected=$isPageSelected childViews=${gridLayout.childCount}")
        appsManager.trimMemory(level)
        if (!isPageSelected) {
            gridLayout.removeAllViews()
            hasRenderedGrid = false
        }
    }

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

    private fun getGridPrefKey(): String {
        val isolatedKey = "handle_${containerId}_hybrid_grid_$pageId"
        if (prefs.contains(isolatedKey)) return isolatedKey
        if (containerId.startsWith("handle_")) {
            val altKey = "${containerId}_hybrid_grid_$pageId"
            if (prefs.contains(altKey)) {
                val altVal = prefs.getString(altKey, null)
                if (altVal != null) {
                    prefs.edit().putString(isolatedKey, altVal).apply()
                }
                return isolatedKey
            }
        }
        val legacyKey = "hybrid_grid_$pageId"
        if (prefs.contains(legacyKey) && (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")) {
            val legacyVal = prefs.getString(legacyKey, null)
            if (legacyVal != null) {
                prefs.edit().putString(isolatedKey, legacyVal).apply()
            }
            return isolatedKey
        }
        return isolatedKey
    }

    private fun getGridColsPrefKey(): String {
        val isolatedKey = "handle_${containerId}_hybrid_grid_cols_$pageId"
        if (prefs.contains(isolatedKey)) return isolatedKey
        if (containerId.startsWith("handle_")) {
            val altKey = "${containerId}_hybrid_grid_cols_$pageId"
            if (prefs.contains(altKey)) {
                val altCols = prefs.getInt(altKey, 3)
                prefs.edit().putInt(isolatedKey, altCols).apply()
                return isolatedKey
            }
        }
        val legacyKey = "hybrid_grid_cols_$pageId"
        if (prefs.contains(legacyKey) && (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")) {
            val legacyCols = prefs.getInt(legacyKey, 3)
            prefs.edit().putInt(isolatedKey, legacyCols).apply()
            return isolatedKey
        }
        return isolatedKey
    }

    private fun getGridModifiedPrefKey(): String {
        val isolatedKey = "handle_${containerId}_hybrid_grid_modified_$pageId"
        if (prefs.contains(isolatedKey)) return isolatedKey
        if (containerId.startsWith("handle_")) {
            val altKey = "${containerId}_hybrid_grid_modified_$pageId"
            if (prefs.contains(altKey)) {
                val altMod = prefs.getBoolean(altKey, false)
                prefs.edit().putBoolean(isolatedKey, altMod).apply()
                return isolatedKey
            }
        }
        val legacyKey = "hybrid_grid_modified_$pageId"
        if (prefs.contains(legacyKey) && (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")) {
            val legacyMod = prefs.getBoolean(legacyKey, false)
            prefs.edit().putBoolean(isolatedKey, legacyMod).apply()
            return isolatedKey
        }
        return isolatedKey
    }

    private fun getWidgetItems(): List<GridWidgetItem> = getWidgetItems(normalize = true)

    private fun getWidgetItems(normalize: Boolean): List<GridWidgetItem> {
        val gridKey = getGridPrefKey()
        val modKey = getGridModifiedPrefKey()
        var jsonStr = prefs.getString(gridKey, null)
        val isModified = prefs.getBoolean(modKey, false)
        if (jsonStr == null || (jsonStr == "[]" && pageId == "default_hybrid" && !isModified)) {
            if (pageId == "default_hybrid") {
                jsonStr = """[{"id": "system:ebook_reader", "cols": 1, "rows": 1, "x": 0, "y": 0}, {"id": "system:log_keeper", "cols": 1, "rows": 1, "x": 1, "y": 0}]"""
            } else {
                jsonStr = "[]"
            }
        }
        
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
                        obj.optInt("cols", 1),
                        obj.optInt("rows", 1),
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
        // Repair entries written by older placement code with the wrong column
        // count. Keep their order and IDs, but move invalid cells back inside the
        // page's configured grid before rendering.
        if (!normalize) return list
        val totalCols = com.example.feature.element.ElementPlacementHelper
            .resolveHybridGridColumns(prefs, pageId, containerId)
        val normalized = com.example.feature.element.ElementPlacementHelper
            .normalizeItemsToColumns(list, totalCols)
        if (normalized != list) {
            saveWidgetItems(normalized)
            com.example.core.LogKeeper.writeLog(
                "HybridGrid",
                "Reflowed out-of-bounds/overlapping items for page $pageId to $totalCols columns"
            )
        }
        return normalized
    }

    private fun saveWidgetItems(items: List<GridWidgetItem>) {
        val existingItems = getWidgetItems(normalize = false)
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
        val gridKey = getGridPrefKey()
        val modKey = getGridModifiedPrefKey()
        val json = arr.toString()
        val editor = prefs.edit().putString(gridKey, json).putBoolean(modKey, true)
        if (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1") {
            editor.putString("hybrid_grid_$pageId", json)
                .putBoolean("hybrid_grid_modified_$pageId", true)
        }
        editor.apply()
        syncWidgetHostListening()
        com.example.core.LogKeeper.writeLog("HybridGrid", "Saved ${items.size} items to prefs for container $containerId, page $pageId")
    }

    private fun addWidgetIdToPrefs(widgetId: Int) {
        val items = getWidgetItems().toMutableList()
        if (items.none { it.id == "widget:$widgetId" || it.id.startsWith("widget:$widgetId:") }) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val info = appWidgetManager.getAppWidgetInfo(widgetId)
            val totalCols = prefs.getInt(getGridColsPrefKey(), 3)
            val density = context.resources.displayMetrics.density
            val cellW = if (width > 0) width / totalCols else (60 * density).toInt()
            val (cols, rows) = com.example.calculateWidgetSpan(info, totalCols, cellW, density)
            var targetY = 0
            for (it in items) {
                targetY = maxOf(targetY, it.y + it.rows)
            }
            items.add(GridWidgetItem("widget:$widgetId", cols, rows, 0, targetY))
            saveWidgetItems(items)
            com.example.core.LogKeeper.writeLog("HybridGrid", "Added widget:$widgetId (${cols}x${rows}) to page $pageId")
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
                    val totalCols = prefs.getInt(getGridColsPrefKey(), 3)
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
            com.example.core.LogKeeper.writeLog("HybridGrid", "Added element:$elementId (${cols}x${rows}) to page $pageId")
        }
    }

    fun getCurrentHeightPx(): Int {
        val lpHeight = gridLayout.layoutParams?.height ?: 0
        if (lpHeight > 0) return lpHeight
        if (gridLayout.childCount == 0) {
            val density = context.resources.displayMetrics.density
            return (140 * density).toInt()
        }
        gridLayout.measure(
            View.MeasureSpec.makeMeasureSpec(context.resources.displayMetrics.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return gridLayout.measuredHeight
    }

    fun loadWidgets(force: Boolean = false) {
        if (!isPageSelected) {
            forceRenderPending = forceRenderPending || force
            return
        }
        forceRenderPending = forceRenderPending || force
        if (renderPosted) return
        renderPosted = true
        post {
            renderPosted = false
            if (!isPageSelected) return@post
            val shouldForce = forceRenderPending
            forceRenderPending = false
            renderWidgetsNow(shouldForce)
        }
    }

    private fun renderWidgetsNow(force: Boolean) {
        val renderStartedAt = android.os.SystemClock.elapsedRealtime()
        val effectiveWidth = if (width > 0) width else layoutParams?.width?.takeIf { it > 0 } ?: measuredWidth.takeIf { it > 0 } ?: 0
        if (effectiveWidth <= 0) {
            // Wait for a real size-change callback instead of posting an unbounded retry loop.
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_WAITING_FOR_SIZE")
            return
        }
        val totalCols = prefs.getInt(getGridColsPrefKey(), 3)
        
        val gridWidth = effectiveWidth
        val cellWidth = gridWidth / totalCols
        val cellHeight = cellWidth 
        
        val items = getWidgetItems()
        val widgetItemCount = items.count { it.id.startsWith("widget:") || it.id.startsWith("popup_widget:") }
        val folderItemCount = items.count { it.id.startsWith("folder:") }
        com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_RENDER_START itemCount=${items.size} widgetCount=$widgetItemCount folderCount=$folderItemCount")
        if (!force && hasRenderedGrid && effectiveWidth == lastRenderedWidth &&
            totalCols == lastRenderedColumns && items == lastRenderedItems
        ) {
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_RENDER_SKIPPED unchanged=true")
            return
        }
        gridLayout.removeAllViews()
        if (items.isEmpty()) {
            hasRenderedGrid = true
            lastRenderedWidth = effectiveWidth
            lastRenderedColumns = totalCols
            lastRenderedItems = items
            savedScrollY = 0
            prefs.edit().putInt(scrollPositionPrefKey, 0).apply()
            scrollView.post { if (isPageSelected) scrollView.scrollTo(0, 0) }
            val density = context.resources.displayMetrics.density
            val emptyHeight = (140 * density).toInt()
            gridLayout.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, emptyHeight)
            val heightKey = "handle_${containerId}_hybrid_grid_height_$pageId"
            prefs.edit().putInt(heightKey, emptyHeight).apply()
            OverlaySyncManager.syncInt(context, heightKey, emptyHeight)
            onHeightChanged(emptyHeight)
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_RENDER_READY durationMs=${android.os.SystemClock.elapsedRealtime() - renderStartedAt} itemCount=0 widgetCount=0 folderCount=0 iconViews=0")
            logFirstGridFrame(0)
            return
        }
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHelper.getHost(context)
            
            
            var maxHeight = 0
            for (item in items) {
                try {
                    if (item.id.startsWith("widget:")) {
                        val wId = item.id.removePrefix("widget:").substringBefore(":").toIntOrNull() ?: continue
                        val info = if (wId >= 0) appWidgetManager.getAppWidgetInfo(wId) else null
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
                                                data = android.net.Uri.parse("package:" + info.provider.packageName)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                        }
                                    },
                                    SidebarActionMenuHelper.ActionMenuItem(
                                        title = "Remove",
                                        iconResId = android.R.drawable.ic_menu_delete
                                    ) {
                                        val newItems = items.toMutableList()
                                        newItems.removeAll { it.id == item.id }
                                        saveWidgetItems(newItems)
                                        context.sendBroadcast(Intent("ELEMENT_ADDED_TO_HYBRID").apply {
                                            putExtra("PAGE_ID", pageId)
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
                        } else {
                            // A restored widget keeps its grid cell and provider hint,
                            // but its old AppWidget ID is never reused on this device.
                            val widgetWidth = cellWidth * item.cols.coerceIn(1, totalCols)
                            val widgetHeight = cellHeight * item.rows.coerceIn(1, 12)
                            val providerHint = item.id.split(":", limit = 3).getOrNull(2).orEmpty()
                            val placeholder = TextView(context).apply {
                                text = if (providerHint.isBlank()) {
                                    "Widget needs rebind\\nRemove and add it again"
                                } else {
                                    "Widget needs rebind\\n${providerHint.substringBefore("/")}"
                                }
                                gravity = Gravity.CENTER
                                textAlignment = View.TEXT_ALIGNMENT_CENTER
                                textSize = 12f
                                setTextColor(Color.WHITE)
                                setPadding(12, 8, 12, 8)
                                setBackgroundColor(Color.DKGRAY)
                            }
                            val params = FrameLayout.LayoutParams(widgetWidth, widgetHeight).apply {
                                leftMargin = item.x * cellWidth
                                topMargin = item.y * cellHeight
                            }
                            gridLayout.addView(placeholder, params)
                            maxHeight = max(maxHeight, item.y * cellHeight + widgetHeight)
                            placeholder.setOnLongClickListener {
                                val menuItems = listOf(
                                    SidebarActionMenuHelper.ActionMenuItem(
                                        title = "Remove",
                                        iconResId = android.R.drawable.ic_menu_delete
                                    ) {
                                        val newItems = items.toMutableList()
                                        newItems.removeAll { it.id == item.id }
                                        gridLayout.removeView(placeholder)
                                        saveWidgetItems(newItems)
                                        context.sendBroadcast(Intent("ELEMENT_ADDED_TO_HYBRID").apply {
                                            putExtra("PAGE_ID", pageId)
                                        })
                                    }
                                )
                                SidebarActionMenuHelper.showForElement(
                                    anchorView = placeholder,
                                    elementId = item.id,
                                    elementTitle = providerHint.substringBefore("/").ifBlank { "Widget" },
                                    items = menuItems
                                )
                                true
                            }
                        }
                    } else {
                        val parsed = appsManager.parseId(item.id)
                        if (parsed != null) {
                            val elementView = android.view.LayoutInflater.from(context).inflate(com.example.R.layout.item_sidebar_app, null, false)
                            elementView.tag = item.id
                            val icon = elementView.findViewById<android.widget.ImageView>(com.example.R.id.app_icon)
                            val label = elementView.findViewById<android.widget.TextView>(com.example.R.id.app_label)
                            icon.maxWidth = Int.MAX_VALUE
                            icon.maxHeight = Int.MAX_VALUE
                            val lp = icon.layoutParams as android.widget.LinearLayout.LayoutParams
                            lp.height = 0
                            lp.weight = 1f
                            icon.layoutParams = lp
                            
                            label.text = parsed.label
                            
                            val isForceStop = (parsed is SidebarItem.SystemAction && parsed.action == "force_stop_running_apps")
                            label.alpha = 1.0f

                            val isInternetPause = parsed is SidebarItem.SystemAction && parsed.action == "internet_pause"
                            if (isInternetPause) {
                                InternetPauseTileBinder.bind(context, elementView, icon)
                            } else {
                                appsManager.bindIcon(item.id, icon, prefs, scope) {
                                    appsManager.bindIcon(item.id, icon, prefs, scope) {}
                                }
                            }
                            
                            elementView.setOnClickListener {
                                com.example.core.SidebarElementLockStore.dispatchClickIfLocked(
                                    context, item.id, parsed.label, containerId,
                                    closeSidebar = parsed !is SidebarItem.Folder && parsed !is SidebarItem.PopupWidget &&
                                        parsed !is SidebarItem.VolumeAction && parsed !is SidebarItem.DisplayAction &&
                                        parsed !is SidebarItem.QuickTile && !isInternetPause
                                ) {
                                when (parsed) {
                                    is SidebarItem.App -> {
                                        val intent = context.packageManager.getLaunchIntentForPackage(parsed.packageName)
                                        if (intent != null) {
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            try {
                                                com.example.core.LogKeeper.writeLog("HybridGrid", "Launch app: ${parsed.packageName}")
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                com.example.core.LogKeeper.writeLog("HybridGrid", "Error launching app: ${e.message}")
                                            }
                                        }
                                    }
                                    is SidebarItem.PageWindow -> {
                                        com.example.core.LogKeeper.writeLog("HybridGrid", "Toggle page window: ${parsed.pageType}")
                                        com.example.feature.miniapps.MiniAppManager.toggleApp(context, parsed.pageType)
                                    }
                                    is SidebarItem.FloatingTrigger -> {
                                        com.example.feature.floating.trigger.FloatingTriggerManager
                                            .getInstance(context)
                                            .handleSidebarTriggerItem(parsed)
                                    }
                                    is SidebarItem.Folder -> {
                                        showFolderPopup(elementView, parsed, appsManager)
                                    }
                                    is SidebarItem.PopupWidget -> {
                                        showWidgetPopup(elementView, parsed)
                                    }
                                    is SidebarItem.Link -> {
                                        com.example.feature.element.ElementActionDispatcher.execute(context, parsed)
                                    }
                                    is SidebarItem.Pwa -> {
                                        com.example.feature.element.ElementActionDispatcher.execute(context, parsed)
                                    }
                                    is SidebarItem.QuickTile -> {
                                        com.example.core.LogKeeper.writeLog("HybridGrid", "QuickTile action: ${parsed.action}")
                                        QuickTileHandler.handleQuickTileAction(context, parsed.action)
                                    }
                                    is SidebarItem.IntentAction -> {
                                        try {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "IntentAction: ${parsed.label}")
                                            val intent = Intent.parseUri(parsed.uri, Intent.URI_INTENT_SCHEME)
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Error launching intent: ${e.message}")
                                        }
                                    }
                                    is SidebarItem.SystemAction -> {
                                        com.example.feature.element.ElementActionDispatcher.handleSystemAction(context, parsed.action, containerId)
                                    }
                                    is SidebarItem.VolumeAction -> {
                                        try {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Volume action: ${parsed.stream}_${parsed.action}")
                                            MediaVolumeHandler.handleVolumeAction(context, parsed.stream, parsed.action)
                                        } catch (e: Exception) {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Volume action err: ${e.message}")
                                        }
                                    }
                                    is SidebarItem.MediaAction -> {
                                        try {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Media action: ${parsed.action}")
                                            MediaVolumeHandler.handleMediaAction(context, parsed.action)
                                        } catch (e: Exception) {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Media action err: ${e.message}")
                                        }
                                    }
                                    is SidebarItem.DisplayAction -> {
                                        try {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Display action: ${parsed.action}")
                                            DisplayHandler.handleDisplayAction(context, parsed.action)
                                        } catch (e: Exception) {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Display action err: ${e.message}")
                                        }
                                    }
                                    is SidebarItem.SettingsShortcut -> {
                                        val settingsIntent = when (parsed.action) {
                                            "wifi" -> Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                                            "bluetooth" -> Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                            "display" -> Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
                                            "sound" -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
                                            "location" -> Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                            "apps" -> Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS)
                                            "security" -> Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                                            "battery" -> Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                            "date" -> Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
                                            else -> Intent(android.provider.Settings.ACTION_SETTINGS)
                                        }
                                        settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        try {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Settings shortcut: ${parsed.action}")
                                            context.startActivity(settingsIntent)
                                        } catch (e: Exception) {
                                            com.example.core.LogKeeper.writeLog("HybridGrid", "Settings shortcut err: ${e.message}")
                                        }
                                    }
                                    else -> {}
                                }
                                val closeRequested = parsed !is SidebarItem.Folder &&
                                    parsed !is SidebarItem.PopupWidget &&
                                    parsed !is SidebarItem.VolumeAction &&
                                    parsed !is SidebarItem.DisplayAction &&
                                    parsed !is SidebarItem.QuickTile && !isInternetPause
                                com.example.core.LogKeeper.log(
                                    context, "SidebarElementDismissal",
                                    "GRID_LAUNCH route=" + parsed::class.java.simpleName +
                                        " element=" + item.id + " closeRequested=" + closeRequested
                                )
                                if (closeRequested) {
                                    com.example.core.LogKeeper.log(context, "SidebarElementDismissal", "GRID_CLOSE_REQUESTED element=" + item.id)
                                    onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                }
                                }
                            }
                            
                            elementView.setOnLongClickListener {
                                val menuItems = mutableListOf<SidebarActionMenuHelper.ActionMenuItem>()
                                if (parsed is SidebarItem.App) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "App Info",
                                            iconResId = android.R.drawable.ic_menu_info_details
                                        ) {
                                            try {
                                                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = android.net.Uri.parse("package:${parsed.packageName}")
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                            } catch (_: Exception) {}
                                        }
                                    )
                                }
                                val isForceStop = (parsed is SidebarItem.SystemAction && parsed.action == "force_stop_running_apps")
                                if (isForceStop) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.AppTrackerSettingsActivity::class.java).apply {
                                                putExtra("MODE", "force_stop_only")
                                                putExtra("CONTAINER_ID", containerId)
                                                putExtra("SIDEBAR_ELEMENT_ID", item.id)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                if (parsed is SidebarItem.Folder) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.SidebarEditActivity::class.java).apply {
                                                putExtra("FOLDER_UUID", parsed.uuid)
                                                putExtra("FOLDER_FULL_ID", parsed.id)
                                                putExtra("PAGE_ID", pageId)
                                                putExtra("CONTAINER_ID", containerId)
                                                putExtra("HANDLE_ID", containerId)
                                                putExtra("PAGE_TYPE", "hybrid_grid")
                                                putExtra("IS_HYBRID_GRID", true)
                                                putExtra("FOLDER_COMMIT_DIRECT", true)
                                                putExtra("FOLDER_PARENT_HYBRID_GRID", true)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                val isPwa = parsed is SidebarItem.Pwa || item.id.startsWith("pwa:")
                                if (isPwa) {
                                    val pwaId = if (parsed is SidebarItem.Pwa) parsed.pwaId else item.id.removePrefix("pwa:")
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.feature.pwa.PwaEditActivity::class.java).apply {
                                                putExtra("PWA_ID", pwaId)
                                                putExtra("SIDEBAR_ELEMENT_ID", item.id)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                val isLink = parsed is SidebarItem.Link || item.id.startsWith("link:")
                                if (isLink) {
                                    val linkElementId = if (parsed is SidebarItem.Link) parsed.id else item.id
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.feature.settings.LinkPickerActivity::class.java).apply {
                                                putExtra("EDIT_ELEMENT_ID", linkElementId)
                                                putExtra("CONTAINER_ID", containerId)
                                                putExtra("PAGE_ID", pageId)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                val isApp = parsed is SidebarItem.App
                                val iconEditRoute = SidebarActionMenuHelper.resolveIconEditRoute(item.id, isApp)
                                val isFloatingMiniApp = iconEditRoute == SidebarIconEditRoute.FLOATING_MINI_APP
                                if (isFloatingMiniApp) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.feature.sidebar.FloatingMiniAppEditActivity::class.java).apply {
                                                putExtra("item_id", item.id)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                if (iconEditRoute == SidebarIconEditRoute.APP_ICON) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Edit",
                                            iconResId = android.R.drawable.ic_menu_edit
                                        ) {
                                            val intent = Intent(context, com.example.IconPickerActivity::class.java).apply {
                                                putExtra("item_id", item.id)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            EditNavigation.launch(context, intent)
                                            onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                                        }
                                    )
                                }
                                val customIconFile = java.io.File(context.filesDir, "custom_icons/${item.id.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.webp")
                                if (customIconFile.exists() && parsed !is SidebarItem.Folder && !isFloatingMiniApp) {
                                    menuItems.add(
                                        SidebarActionMenuHelper.ActionMenuItem(
                                            title = "Reset Icon",
                                            iconResId = android.R.drawable.ic_menu_revert
                                        ) {
                                            val file = java.io.File(context.filesDir, "custom_icons/${item.id.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.webp")
                                            if (file.exists()) file.delete()
                                            appsManager.iconCache.remove("custom_${item.id}")
                                            appsManager.iconCache.remove(item.id)
                                            context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                                                putExtra("item_id", item.id)
                                            })
                                        }
                                    )
                                }
                                menuItems.add(
                                    SidebarActionMenuHelper.ActionMenuItem(
                                        title = "Remove",
                                        iconResId = android.R.drawable.ic_menu_delete
                                    ) {
                                        val newItems = items.toMutableList()
                                        newItems.removeAll { it.id == item.id }
                                        saveWidgetItems(newItems)
                                        context.sendBroadcast(Intent("ELEMENT_ADDED_TO_HYBRID").apply { putExtra("PAGE_ID", pageId) })
                                    }
                                )

                                SidebarActionMenuHelper.showForElement(
                                    anchorView = elementView,
                                    elementId = item.id,
                                    elementTitle = parsed.label,
                                    items = menuItems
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
            hasRenderedGrid = true
            lastRenderedWidth = effectiveWidth
            lastRenderedColumns = totalCols
            lastRenderedItems = items
            scrollView.post {
                if (isPageSelected && hasRenderedGrid) {
                    scrollView.scrollTo(0, savedScrollY)
                }
            }
            val finalH = getCurrentHeightPx()
            val heightKey = "handle_${containerId}_hybrid_grid_height_$pageId"
            prefs.edit().putInt(heightKey, finalH).apply()
            OverlaySyncManager.syncInt(context, heightKey, finalH)
            onHeightChanged(finalH)
            val iconViewCount = (0 until gridLayout.childCount).count { index ->
                gridLayout.getChildAt(index).findViewById<android.widget.ImageView>(com.example.R.id.app_icon) != null
            }
            com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_RENDER_READY durationMs=${android.os.SystemClock.elapsedRealtime() - renderStartedAt} itemCount=${items.size} widgetCount=$widgetItemCount folderCount=$folderItemCount iconViews=$iconViewCount")
            logFirstGridFrame(iconViewCount)
            com.example.core.LogKeeper.logMemorySnapshot(context, "sidebar-grid-render-ready")
        }

    private fun logFirstGridFrame(iconViewCount: Int) {
        if (firstGridFrameLogged) return
        gridLayout.post {
            if (!firstGridFrameLogged && isPageSelected && isAttachedToWindow) {
                firstGridFrameLogged = true
                val sinceAttach = if (gridAttachedAtElapsed > 0L) android.os.SystemClock.elapsedRealtime() - gridAttachedAtElapsed else -1L
                val drawableCount = (0 until gridLayout.childCount).count { index ->
                    gridLayout.getChildAt(index).findViewById<android.widget.ImageView>(com.example.R.id.app_icon)?.drawable != null
                }
                com.example.core.LogKeeper.log(context, "SidebarPerf", "GRID_FIRST_FRAME sinceAttachMs=$sinceAttach iconViews=$iconViewCount iconsWithDrawable=$drawableCount")
            }
        }
    }

    /**
     * Icon broadcasts update the already-rendered element views in place. Structural grid
     * changes still go through the coalesced render path; an off-screen grid is rebuilt on
     * selection and therefore does not need an icon-only pass while its children are released.
     */
    private fun refreshElementIconsOnly() {
        if (!isPageSelected) return
        for (index in 0 until gridLayout.childCount) {
            val child = gridLayout.getChildAt(index)
            val itemId = child.tag as? String ?: continue
            val icon = child.findViewById<android.widget.ImageView>(com.example.R.id.app_icon) ?: continue
            appsManager.bindIcon(itemId, icon, prefs, scope) {}
        }
    }

    private fun dismissActiveFolderPopup() {
        val popup = activeFolderPopup
        val hadPopupState = popup != null || folderPopupToggleState.activeFolderId != null
        activeFolderPopup = null
        folderPopupToggleState.clear()
        folderPopupDismissTapGuard.clear()
        if (popup?.isShowing == true) popup.dismiss()
        if (hadPopupState) onDimSidebar?.invoke(false)
    }

    private fun showFolderPopup(anchor: View, folder: SidebarItem.Folder, appsManager: SidebarAppsManager) {
        if (folderPopupDismissTapGuard.consumePassThroughTap(folder.id, android.os.SystemClock.uptimeMillis())) {
            com.example.core.LogKeeper.writeLog("HybridGrid", "Consumed same-folder pass-through tap after popup dismissal")
            return
        }
        val tapAction = folderPopupToggleState.onFolderTapped(folder.id)
        val currentPopup = activeFolderPopup
        if (tapAction == FolderPopupTapAction.CLOSE) {
            activeFolderPopup = null
            if (currentPopup?.isShowing == true) currentPopup.dismiss()
            onDimSidebar?.invoke(false)
            com.example.core.LogKeeper.writeLog("HybridGrid", "Folder popup toggled closed")
            return
        }
        if (currentPopup != null) {
            activeFolderPopup = null
            if (currentPopup.isShowing) currentPopup.dismiss()
            if (tapAction != FolderPopupTapAction.SWITCH) onDimSidebar?.invoke(false)
        }

        activeFolderOpenedAtElapsed = android.os.SystemClock.elapsedRealtime()
        com.example.core.LogKeeper.log(context, "SidebarPerf", "FOLDER_OPEN_REQUEST childCount=${folder.items.size}")
        val density = context.resources.displayMetrics.density
        val popupView = FrameLayout(context)
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels
        val popupItems = folder.items.filter { appsManager.parseId(it) != null }
        val recyclerView = RecyclerView(context).apply {
            setPadding(0, 0, 0, 0)
            clipToPadding = false
            clipChildren = false
        }

        // Match the real Hybrid Grid cell that opened this folder. Regular Hybrid Grid
        // elements use square cells sized from page width / column count, and their icons
        // expand into that cell while retaining item_sidebar_app's 8dp inner padding.
        val configuredCols = prefs.getInt(getGridColsPrefKey(), 3).coerceAtLeast(1)
        val fallbackGridWidth = width.takeIf { it > 0 } ?: screenWidth
        val fallbackCellWidth = (fallbackGridWidth / configuredCols).coerceAtLeast(1)
        val cellWidthPx = anchor.width.takeIf { it > 0 } ?: fallbackCellWidth
        val cellHeightPx = anchor.height.takeIf { it > 0 } ?: cellWidthPx
        val maxCols = (if (folder.popupColumns > 0) folder.popupColumns else configuredCols).coerceAtLeast(1)
        val requestedCols = if (popupItems.isEmpty()) 1 else minOf(popupItems.size, maxCols)
        val maxColsOnScreen = (screenWidth / cellWidthPx).coerceAtLeast(1)
        val validCols = requestedCols.coerceAtLeast(1).coerceAtMost(maxColsOnScreen)
        recyclerView.layoutManager = GridLayoutManager(context, validCols)
        popupView.addView(recyclerView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val popupOpacity = prefs.getFloat("handle_${containerId}_sidebar_transparency", prefs.getFloat("sidebar_transparency", 0.9f))
        val colorHex = prefs.getString("handle_${containerId}_sidebar_color", prefs.getString("sidebar_color", "#1E1E2E")) ?: "#1E1E2E"
        val baseColor = try { Color.parseColor(colorHex) } catch(e: Exception) { Color.parseColor("#1E1E2E") }
        val alphaInt = (popupOpacity * 255).toInt().coerceIn(0, 255)
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        val popupBg = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(Color.argb(alphaInt, r, g, b))
            setStroke((1 * density).toInt(), Color.argb(80, 255, 255, 255))
            cornerRadius = 16 * density
        }
        popupView.background = popupBg

        // Size to the rows that contain real, parseable items. A saved popupRows value
        // must not reserve blank rows or clip items when the folder contents have changed.
        val displayRows = if (popupItems.isEmpty()) 1 else
            Math.ceil(popupItems.size.toDouble() / validCols).toInt().coerceAtLeast(1)
        val totalWidth = (validCols * cellWidthPx).coerceAtMost(screenWidth).coerceAtLeast(1)
        val totalHeight = (displayRows * cellHeightPx).coerceAtMost(screenHeight).coerceAtLeast(1)
        popupView.layoutParams = ViewGroup.LayoutParams(totalWidth, totalHeight)

        var popupWindow: PopupWindow? = null
        var dismissedByOutsideTouch = false

        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val view = android.view.LayoutInflater.from(context).inflate(com.example.R.layout.item_sidebar_app, parent, false)
                // Mirror normal Hybrid Grid items: fill the available cell with the icon,
                // while retaining the shared layout's 8dp padding on every side.
                val icon = view.findViewById<android.widget.ImageView>(com.example.R.id.app_icon)
                icon.maxWidth = Int.MAX_VALUE
                icon.maxHeight = Int.MAX_VALUE
                val iconLayoutParams = icon.layoutParams as LinearLayout.LayoutParams
                iconLayoutParams.height = 0
                iconLayoutParams.weight = 1f
                icon.layoutParams = iconLayoutParams
                view.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellHeightPx)
                return object : RecyclerView.ViewHolder(view) {}
            }
            override fun getItemCount() = popupItems.size
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val itemId = popupItems[position]
                val parsed = appsManager.parseId(itemId) ?: return
                val icon = holder.itemView.findViewById<android.widget.ImageView>(com.example.R.id.app_icon)
                val label = holder.itemView.findViewById<android.widget.TextView>(com.example.R.id.app_label)
                label.text = parsed.label
                
                appsManager.bindIcon(itemId, icon, prefs, scope) {}
                
                holder.itemView.setOnClickListener {
                    com.example.core.SidebarElementLockStore.dispatchClickIfLocked(
                        context, itemId, parsed.label, containerId, closeSidebar = false,
                        onLocked = { popupWindow?.dismiss() }
                    ) {
                    when (parsed) {
                        is SidebarItem.App -> {
                            val intent = context.packageManager.getLaunchIntentForPackage(parsed.packageName)
                            if (intent != null) {
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                try {
                                    com.example.core.LogKeeper.writeLog("HybridGrid", "Launch folder app: ${parsed.packageName}")
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    com.example.core.LogKeeper.writeLog("HybridGrid", "Error launching folder app: ${e.message}")
                                }
                                popupWindow?.dismiss()
                            }
                        }
                        is SidebarItem.PageWindow -> {
                            com.example.core.LogKeeper.writeLog("HybridGrid", "Toggle folder page window: ${parsed.pageType}")
                            com.example.feature.miniapps.MiniAppManager.toggleApp(context, parsed.pageType)
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.Link -> {
                            com.example.feature.element.ElementActionDispatcher.execute(context, parsed)
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.Pwa -> {
                            com.example.feature.element.ElementActionDispatcher.execute(context, parsed)
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.QuickTile -> {
                            com.example.core.LogKeeper.writeLog("HybridGrid", "Folder QuickTile: ${parsed.action}")
                            QuickTileHandler.handleQuickTileAction(context, parsed.action)
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.IntentAction -> {
                            try {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder IntentAction: ${parsed.label}")
                                val intent = Intent.parseUri(parsed.uri, Intent.URI_INTENT_SCHEME)
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Error folder intent: ${e.message}")
                            }
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.SystemAction -> {
                            com.example.feature.element.ElementActionDispatcher.handleSystemAction(context, parsed.action)
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.VolumeAction -> {
                            try {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Volume action: ${parsed.stream}_${parsed.action}")
                                MediaVolumeHandler.handleVolumeAction(context, parsed.stream, parsed.action)
                            } catch (e: Exception) {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Volume action err: ${e.message}")
                            }
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.MediaAction -> {
                            try {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Media action: ${parsed.action}")
                                MediaVolumeHandler.handleMediaAction(context, parsed.action)
                            } catch (e: Exception) {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Media action err: ${e.message}")
                            }
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.DisplayAction -> {
                            try {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Display action: ${parsed.action}")
                                DisplayHandler.handleDisplayAction(context, parsed.action)
                            } catch (e: Exception) {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Display action err: ${e.message}")
                            }
                            popupWindow?.dismiss()
                        }
                        is SidebarItem.SettingsShortcut -> {
                            val settingsIntent = when (parsed.action) {
                                "wifi" -> Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                                "bluetooth" -> Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                "display" -> Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
                                "sound" -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
                                "location" -> Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                "apps" -> Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS)
                                "security" -> Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                                "battery" -> Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                "date" -> Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
                                else -> Intent(android.provider.Settings.ACTION_SETTINGS)
                            }
                            settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Settings shortcut: ${parsed.action}")
                                context.startActivity(settingsIntent)
                            } catch (e: Exception) {
                                com.example.core.LogKeeper.writeLog("HybridGrid", "Folder Settings shortcut err: ${e.message}")
                            }
                            popupWindow?.dismiss()
                        }
                        else -> {}
                    }
                    }
                }
                
                holder.itemView.setOnLongClickListener {
                    val menuItems = mutableListOf<SidebarActionMenuHelper.ActionMenuItem>()
                    if (parsed is SidebarItem.App) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "App Info",
                                iconResId = android.R.drawable.ic_menu_info_details
                            ) {
                                try {
                                    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = android.net.Uri.parse("package:${parsed.packageName}")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                    popupWindow?.dismiss()
                                } catch (_: Exception) {}
                            }
                        )
                    }
                    val isForceStop = (parsed is SidebarItem.SystemAction && parsed.action == "force_stop_running_apps")
                    if (isForceStop) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, com.example.AppTrackerSettingsActivity::class.java).apply {
                                    putExtra("MODE", "force_stop_only")
                                    putExtra("CONTAINER_ID", containerId)
                                    putExtra("SIDEBAR_ELEMENT_ID", itemId)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                                onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                            }
                        )
                    }
                    if (parsed is SidebarItem.Folder) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, com.example.SidebarEditActivity::class.java).apply {
                                    putExtra("FOLDER_UUID", parsed.uuid)
                                    putExtra("FOLDER_FULL_ID", parsed.id)
                                    putExtra("PAGE_ID", pageId)
                                    putExtra("CONTAINER_ID", containerId)
                                    putExtra("HANDLE_ID", containerId)
                                    putExtra("PAGE_TYPE", "hybrid_grid")
                                                putExtra("IS_HYBRID_GRID", true)
                                    putExtra("FOLDER_COMMIT_DIRECT", true)
                                    putExtra("FOLDER_PARENT_HYBRID_GRID", true)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                                onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                            }
                        )
                    }
                    val isPwa = parsed is SidebarItem.Pwa || itemId.startsWith("pwa:")
                    if (isPwa) {
                        val pwaId = if (parsed is SidebarItem.Pwa) parsed.pwaId else itemId.removePrefix("pwa:")
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, com.example.feature.pwa.PwaEditActivity::class.java).apply {
                                    putExtra("PWA_ID", pwaId)
                                    putExtra("SIDEBAR_ELEMENT_ID", itemId)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                                onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                            }
                        )
                    }
                    val isLink = parsed is SidebarItem.Link || itemId.startsWith("link:")
                    if (isLink) {
                        val linkElementId = if (parsed is SidebarItem.Link) parsed.id else itemId
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, com.example.feature.settings.LinkPickerActivity::class.java).apply {
                                    putExtra("EDIT_ELEMENT_ID", linkElementId)
                                    putExtra("CONTAINER_ID", containerId)
                                    putExtra("PAGE_ID", pageId)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                                onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                            }
                        )
                    }
                    val isApp = parsed is SidebarItem.App
                    val iconEditRoute = SidebarActionMenuHelper.resolveIconEditRoute(itemId, isApp)
                    val isFloatingMiniApp = iconEditRoute == SidebarIconEditRoute.FLOATING_MINI_APP
                    if (isFloatingMiniApp) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, FloatingMiniAppEditActivity::class.java).apply {
                                    putExtra(FloatingMiniAppEditActivity.EXTRA_ITEM_ID, itemId)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                                onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
                            }
                        )
                    }
                    if (iconEditRoute == SidebarIconEditRoute.APP_ICON) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Edit",
                                iconResId = android.R.drawable.ic_menu_edit
                            ) {
                                val intent = Intent(context, com.example.IconPickerActivity::class.java).apply {
                                    putExtra("item_id", itemId)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                EditNavigation.launch(context, intent)
                                popupWindow?.dismiss()
                            }
                        )
                    }
                    val customIconFile = java.io.File(context.filesDir, "custom_icons/${itemId.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.webp")
                    if (customIconFile.exists() && parsed !is SidebarItem.Folder && !isFloatingMiniApp) {
                        menuItems.add(
                            SidebarActionMenuHelper.ActionMenuItem(
                                title = "Reset Icon",
                                iconResId = android.R.drawable.ic_menu_revert
                            ) {
                                val file = java.io.File(context.filesDir, "custom_icons/${itemId.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.webp")
                                if (file.exists()) file.delete()
                                appsManager.iconCache.remove("custom_${itemId}")
                                appsManager.iconCache.remove(itemId)
                                context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                                    putExtra("item_id", itemId)
                                })
                                popupWindow?.dismiss()
                            }
                        )
                    }
                    menuItems.add(
                        SidebarActionMenuHelper.ActionMenuItem(
                            title = "Remove",
                            iconResId = android.R.drawable.ic_menu_delete
                        ) {
                            appsManager.removeItem(itemId)
                            popupWindow?.dismiss()
                        }
                    )

                    val loc = IntArray(2)
                    holder.itemView.getLocationOnScreen(loc)
                    SidebarActionMenuHelper.showForElement(
                        anchorView = holder.itemView,
                        elementId = itemId,
                        elementTitle = parsed.label,
                        items = menuItems,
                        preferredX = loc[0] + holder.itemView.width / 4,
                        preferredY = loc[1] + holder.itemView.height / 2
                    )
                    true
                }
            }
        }
        recyclerView.adapter = adapter

        popupWindow = PopupWindow(popupView, totalWidth, totalHeight, false).apply {
            // Keep clicks enabled without stealing focus from the current IME target.
            isFocusable = false
            isTouchable = true
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            softInputMode = android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED or
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                windowLayoutType = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                windowLayoutType = android.view.WindowManager.LayoutParams.TYPE_PHONE
            }
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            setTouchInterceptor { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) {
                    dismissedByOutsideTouch = true
                }
                false
            }
            setOnDismissListener {
                if (activeFolderPopup === popupWindow) {
                    activeFolderPopup = null
                    folderPopupToggleState.onPopupDismissed(folder.id)
                    if (dismissedByOutsideTouch) {
                        folderPopupDismissTapGuard.recordDismissed(folder.id, android.os.SystemClock.uptimeMillis())
                    }
                    onDimSidebar?.invoke(false)
                }
                val duration = if (activeFolderOpenedAtElapsed > 0L) android.os.SystemClock.elapsedRealtime() - activeFolderOpenedAtElapsed else -1L
                com.example.core.LogKeeper.log(context, "SidebarPerf", "FOLDER_POPUP_DISMISSED durationMs=$duration")
                activeFolderOpenedAtElapsed = 0L
            }
        }
        activeFolderPopup = popupWindow

        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val anchorX = location[0]
        val anchorY = location[1]
        var x = if (anchorX > screenWidth / 2) anchorX - totalWidth else anchorX + anchor.width
        x = x.coerceIn(0, (screenWidth - totalWidth).coerceAtLeast(0))
        var y = anchorY - (totalHeight / 2) + (anchor.height / 2)
        y = y.coerceIn(0, (screenHeight - totalHeight).coerceAtLeast(0))

        onDimSidebar?.invoke(true)
        popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        com.example.core.LogKeeper.log(context, "SidebarPerf", "FOLDER_POPUP_SHOWN rows=$displayRows columns=$validCols childCount=${popupItems.size}")
    }

    private fun showWidgetPopup(anchor: View, widget: SidebarItem.PopupWidget) {
        val density = context.resources.displayMetrics.density
        val popupView = FrameLayout(context)
        
        val padding = (8 * density).toInt()
        popupView.setPadding(padding, padding, padding, padding)

        val popupOpacity = prefs.getFloat("handle_${containerId}_sidebar_transparency", prefs.getFloat("sidebar_transparency", 0.9f))
        val colorHex = prefs.getString("handle_${containerId}_sidebar_color", prefs.getString("sidebar_color", "#1E1E2E")) ?: "#1E1E2E"
        val baseColor = try { Color.parseColor(colorHex) } catch(e: Exception) { Color.parseColor("#1E1E2E") }
        val alphaInt = (popupOpacity * 255).toInt().coerceIn(0, 255)
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        val popupBg = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(Color.argb(alphaInt, r, g, b))
            setStroke((1 * density).toInt(), Color.argb(80, 255, 255, 255))
            cornerRadius = 16 * density
        }
        popupView.background = popupBg
        
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val host = com.example.core.AppWidgetHelper.getHost(context)
        val info = appWidgetManager.getAppWidgetInfo(widget.widgetId)
        
        var popupWindow: PopupWindow? = null
        if (info != null) {
            val hostView = host.createView(context, widget.widgetId, info)
            hostView.setPadding(0, 0, 0, 0)
            
            val minW = info.minWidth
            val minH = info.minHeight
            val w = if (minW > 0) minW else (200 * density).toInt()
            val h = if (minH > 0) minH else (200 * density).toInt()
            
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN) {
                hostView.updateAppWidgetSize(null, (w / density).toInt(), (h / density).toInt(), (w / density).toInt(), (h / density).toInt())
            }
            
            val params = FrameLayout.LayoutParams(w, h)
            popupView.addView(hostView, params)
        }

        popupView.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val totalWidth = popupView.measuredWidth
        val totalHeight = popupView.measuredHeight

        popupWindow = PopupWindow(
            popupView,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                windowLayoutType = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                windowLayoutType = android.view.WindowManager.LayoutParams.TYPE_PHONE
            }
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            setOnDismissListener {
                onDimSidebar?.invoke(false)
            }
        }
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val anchorX = location[0]
        val anchorY = location[1]
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels
        var x = anchorX
        if (anchorX > screenWidth / 2) {
            x = anchorX - totalWidth
        } else {
            x = anchorX + anchor.width
        }
        var y = anchorY - (totalHeight / 2) + (anchor.height / 2)
        if (y < 0) y = 0
        if (y + totalHeight > screenHeight) y = screenHeight - totalHeight
        onDimSidebar?.invoke(true)
        popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
    }

    override fun onEditClicked() {
        val intent = android.content.Intent(context, com.example.HybridGridEditActivity::class.java).apply {
            putExtra("PAGE_ID", pageId)
            putExtra("CONTAINER_ID", containerId)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        EditNavigation.launch(context, intent)
        onClose?.invoke() ?: com.example.feature.sidebar.SidebarManager.getInstance(context).closeSidebar()
        context.sendBroadcast(android.content.Intent("com.example.CLOSE_SIDEBAR"))
    }
}
