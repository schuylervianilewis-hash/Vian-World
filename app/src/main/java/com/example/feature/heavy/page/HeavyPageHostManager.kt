package com.example.feature.heavy.page

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import com.example.core.LogKeeper
import com.example.core.WindowBounds
import com.example.core.ipc.HeavyCommand
import com.example.core.ipc.HeavyEvent
import com.example.core.ipc.HeavyEventType
import com.example.core.ipc.HeavyProcessHost
import com.example.core.ipc.HeavyPageHostIdentity
import com.example.core.AppWidgetHelper
import com.example.core.PageManager
import com.example.core.SidebarPage
import com.example.core.ipc.IpcErrorCode
import com.example.core.ipc.IpcResult
import com.example.feature.sidebar.AppTrackerPageView
import com.example.feature.sidebar.AppsPageView
import com.example.feature.sidebar.CalculatorPageView
import com.example.feature.sidebar.CompassPageView
import com.example.feature.sidebar.HybridGridPageView
import com.example.feature.sidebar.MediaPlayerPageView
import com.example.feature.sidebar.NotificationPageView
import com.example.feature.sidebar.ResourcesTrackerPageView
import com.example.feature.sidebar.SchedulerPageView
import com.example.feature.sidebar.SidebarAppsManager
import com.example.feature.sidebar.WidgetPageView
import com.example.feature.sidebar.WidgetsGridPageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * HeavyPageHostManager: Heavy-process runtime manager for hosting non-home Sidebar page views.
 *
 * Runs exclusively in :heavy.
 * When Main selects a Heavy-owned page (e.g. Calculator, Hybrid Grid), HeavyPageHostManager:
 * 1. Instantiates the real PageView (e.g. CalculatorPageView, HybridGridPageView) using Heavy's Context.
 * 2. On API 30+, embeds it via SurfaceControlViewHost without any TYPE_APPLICATION_OVERLAY window.
 * 3. On legacy API 26-29, mounts it into a dedicated TYPE_APPLICATION_OVERLAY window.
 * 4. Keeps Calculator and Hybrid Grids fully interactive (touches handled in :heavy) without polluting Main process heap.
 * 5. Unmounts and tears down cleanly when navigated away or when Sidebar closes.
 */
class HeavyPageHostManager private constructor(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hostScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val activeWindows = ConcurrentHashMap<String, PageWindowHolder>()
    private val activeEmbeddedHosts = ConcurrentHashMap<String, EmbeddedHostHolder>()
    private val activePopupPageIds = ConcurrentHashMap<String, Boolean>()
    private val lastReportedHeights = ConcurrentHashMap<String, Int>()

    private val syncReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != com.example.core.OverlaySyncManager.ACTION_SYNC_PREF) return

            val key = intent.getStringExtra(com.example.core.OverlaySyncManager.EXTRA_KEY) ?: ""
            val value = intent.getStringExtra(com.example.core.OverlaySyncManager.EXTRA_VALUE) ?: ""
            val type = intent.getStringExtra(com.example.core.OverlaySyncManager.EXTRA_TYPE) ?: ""
            val prefName = intent.getStringExtra(com.example.core.OverlaySyncManager.EXTRA_PREF_NAME) ?: "FloatingReaderPrefs"

            if (type == "SYNC_BULK_FILE") {
                val path = intent.getStringExtra(com.example.core.OverlaySyncManager.EXTRA_BULK_FILE_PATH)
                val pending = goAsync()
                if (path.isNullOrBlank()) {
                    pending.finish()
                    return
                }
                hostScope.launch {
                    try {
                        val applied = withContext(Dispatchers.IO) {
                            runCatching {
                                com.example.core.OverlaySyncManager.applyBulkFile(context, prefName, path)
                            }.onFailure {
                                android.util.Log.e("HeavyPageHostManager", "Could not apply bulk preference sync file", it)
                            }.getOrDefault(false)
                        }
                        if (applied) {
                            refreshActiveEmbeddedPages()
                            com.example.core.IconCacheManager.invalidateMemoryCache()
                            context.sendBroadcast(
                                Intent("com.example.UPDATE_SIDEBAR_ICONS").setPackage(context.packageName)
                            )
                        }
                    } finally {
                        pending.finish()
                    }
                }
                return
            }

            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            when (type) {
                "STRING" -> editor.putString(key, value)
                "INT" -> editor.putInt(key, value.toIntOrNull() ?: 0)
                "BOOLEAN" -> editor.putBoolean(key, value.toBoolean())
                "FLOAT" -> editor.putFloat(key, value.toFloatOrNull() ?: 0f)
                "STRING_SET" -> {
                    val set = if (value.isEmpty()) emptySet() else value.split("|||").toSet()
                    editor.putStringSet(key, set)
                }
                "REMOVE" -> editor.remove(key)
            }
            editor.commit()

            if (type == "RELOAD_ALL" || key.contains("app_tracker") || key.contains("whitelist")) {
                refreshActiveEmbeddedPages()
            }
        }
    }

    private fun refreshActiveEmbeddedPages() {
        for (holder in activeEmbeddedHosts.values) {
            (holder.pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageSelected()
        }
    }

    init {
        try {
            val filter = IntentFilter(com.example.core.OverlaySyncManager.ACTION_SYNC_PREF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(syncReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(syncReceiver, filter)
            }
        } catch (_: Throwable) {}
    }

    private data class PageWindowHolder(
        val hostId: String,
        val containerId: String,
        val pageId: String,
        val pageType: String,
        val containerView: FrameLayout,
        val layoutParams: WindowManager.LayoutParams,
        var isAttached: Boolean = false,
        var isRevealed: Boolean = false
    )

    private class EmbeddedHostHolder(
        val hostId: String,
        val containerId: String,
        val pageId: String,
        val pageType: String,
        val host: Any, // SurfaceControlViewHost on API 30+
        val pageView: View,
        var width: Int,
        var height: Int
    )

    fun getActivePageCount(): Int = activeWindows.size + activeEmbeddedHosts.size

    /**
     * Mounts a Heavy-owned page view over the given screen coordinates.
     * Defensive and idempotent: if the page is already mounted, updates its bounds
     * without destroying or recreating the existing View.
     */
    fun mountPage(command: HeavyCommand): IpcResult {
        val pageId = command.payload["pageId"] ?: command.targetId ?: ""
        val containerId = command.payload["containerId"] ?: "sidebar"
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        val pageType = command.payload["pageType"] ?: ""
        val x = command.payload["x"]?.toIntOrNull() ?: 0
        val y = command.payload["y"]?.toIntOrNull() ?: 0
        val width = command.payload["width"]?.toIntOrNull() ?: 0
        val height = command.payload["height"]?.toIntOrNull() ?: 0
        val readyToShow = command.payload["readyToShow"] == "true"

        if (pageId.isEmpty() || pageType.isEmpty() || width <= 0 || height <= 0) {
            return IpcResult.error(
                IpcErrorCode.MARSHAL_ERROR,
                "Invalid mount parameters: pageId='$pageId', type='$pageType', w=$width, h=$height"
            )
        }

        mainHandler.post {
            try {
                // Idempotency check: if page is already mounted and attached, preserve it and update bounds
                val existing = activeWindows[hostId]
                if (existing != null && existing.isAttached) {
                    LogKeeper.log(context, TAG, "Page '$pageId' already mounted in :heavy; updating bounds idempotently")
                    updateBoundsInternal(existing, x, y, width, height, readyToShow)
                    return@post
                }

                if (!Settings.canDrawOverlays(context)) {
                    LogKeeper.log(context, TAG, "Cannot mount page '$pageId': overlay permission denied in :heavy")
                    return@post
                }

                val swipeEnabled = shouldForwardSwipeForPageType(pageType)
                val container: FrameLayout = (if (swipeEnabled) {
                    HeavyPageSwipeFrameLayout(
                        context = context,
                        swipeEnabled = true,
                        onSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                    )
                } else {
                    FrameLayout(context)
                }).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }

                // Instantiate the page view in :heavy
                val pageView: View = when (pageType) {
                    "calculator" -> {
                        LogKeeper.log(context, TAG, "Instantiating CalculatorPageView in :heavy for pageId='$pageId'")
                        CalculatorPageView(context) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            onHorizontalPageSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                        }
                    }
                    "hybrid_grid", "default_hybrid", "tools" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating HybridGridPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        HybridGridPageView(
                            context = context,
                            pageId = pageId,
                            scope = hostScope,
                            containerId = containerId,
                            onClose = {
                                LogKeeper.log(context, TAG, "HybridGrid requested onClose from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onDimSidebar = { dimmed ->
                                if (dimmed) activePopupPageIds[hostId] = true else activePopupPageIds.remove(hostId)
                                LogKeeper.log(context, TAG, "HybridGrid requested onDimSidebar($dimmed) from :heavy")
                                mainHandler.post {
                                    HeavyProcessHost.getInstance(context).requestSetDimmed(dimmed, containerId)
                                }
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        )
                    }
                    "apps", "apps_grid" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating AppsPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
                        val prefKey = "sidebar_apps_${containerId}_$pageId"
                        if (!prefs.contains(prefKey)) {
                            val legacyVal = if (containerId == "sidebar" || containerId == "handle_1_swipe_left") {
                                prefs.getString("sidebar_apps_$pageId", null) ?: prefs.getString("sidebar_apps", null)
                            } else null
                            if (legacyVal != null) {
                                prefs.edit().putString(prefKey, legacyVal).apply()
                            }
                        }
                        val manager = SidebarAppsManager(context, prefs, hostScope, prefKey) {}
                        manager.ensureLoaded()
                        val pageConfig = PageManager.getInstance(context).getPage(containerId, pageId)
                            ?: SidebarPage(id = pageId, title = "Apps", type = pageType)
                        AppsPageView(
                            context = context,
                            handleId = containerId,
                            pageConfig = pageConfig,
                            manager = manager,
                            serviceScope = hostScope,
                            onCloseSidebar = {
                                LogKeeper.log(context, TAG, "AppsPageView requested onCloseSidebar from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onDimSidebar = { dimmed ->
                                if (dimmed) activePopupPageIds[hostId] = true else activePopupPageIds.remove(hostId)
                                LogKeeper.log(context, TAG, "AppsPageView requested onDimSidebar($dimmed) from :heavy")
                                mainHandler.post {
                                    HeavyProcessHost.getInstance(context).requestSetDimmed(dimmed, containerId)
                                }
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            },
                            containerId = containerId
                        ).apply {
                            updateData(manager.activeItems)
                        }
                    }
                    "widgets_grid", "widgets" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating WidgetsGridPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        AppWidgetHelper.acquireListening(context, widgetConsumerTag(hostId))
                        WidgetsGridPageView(
                            context = context,
                            pageId = pageId,
                            scope = hostScope,
                            containerId = containerId,
                            onClose = {
                                LogKeeper.log(context, TAG, "WidgetsGridPageView requested onClose from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        )
                    }
                    "widget", "single_widget" -> {
                        LogKeeper.log(context, TAG, "Instantiating WidgetPageView in :heavy for pageId='$pageId'")
                        AppWidgetHelper.acquireListening(context, widgetConsumerTag(hostId))
                        WidgetPageView(
                            context = context,
                            widgetIdStr = pageId,
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        )
                    }
                    "compass" -> {
                        LogKeeper.log(context, TAG, "Instantiating CompassPageView in :heavy for pageId='$pageId'")
                        CompassPageView(context) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            onHorizontalPageSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                            applyThemeBackground()
                        }
                    }
                    "scheduler" -> {
                        LogKeeper.log(context, TAG, "Instantiating SchedulerPageView in :heavy for pageId='$pageId'")
                        SchedulerPageView(context, hostScope) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            applyThemeBackground()
                        }
                    }
                    "app_tracker" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating AppTrackerPageView in :heavy for pageId='$pageId'")
                        AppTrackerPageView(
                            context = context,
                            containerId = containerId,
                            onCloseSidebar = {
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onAppSelected = {},
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            applyThemeBackground()
                        }
                    }
                    "media_player" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating MediaPlayerPageView in :heavy for pageId='$pageId'")
                        MediaPlayerPageView(
                            context = context,
                            onCloseSidebar = {
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            },
                            containerId = containerId
                        ).apply {
                            applyThemeBackground()
                        }
                    }
                    "resources_tracker" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating ResourcesTrackerPageView in :heavy for pageId='$pageId'")
                        ResourcesTrackerPageView(
                            context = context,
                            scope = hostScope,
                            containerId = containerId,
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            applyThemeBackground()
                        }
                    }
                    "notifications", "notification" -> {
                        val containerId = command.payload["containerId"] ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating NotificationPageView in :heavy for pageId='$pageId'")
                        NotificationPageView(
                            context = context,
                            onCloseSidebar = {
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHideApp = { /* No-op */ },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            applyThemeBackground()
                        }
                    }
                    else -> {
                        LogKeeper.log(context, TAG, "Unsupported Heavy page type '$pageType'")
                        return@post
                    }
                }

                container.addView(
                    pageView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )

                val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

                // If not ready to show, maintain initial hidden bootstrap state (invisible and non-touchable)
                if (!readyToShow) {
                    container.visibility = View.INVISIBLE
                    container.alpha = 0f
                    flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                }

                val lp = WindowManager.LayoutParams(
                    width,
                    height,
                    windowType,
                    flags,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    this.x = x
                    this.y = y
                }

                windowManager.addView(container, lp)
                (pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageSelected()
                val holder = PageWindowHolder(hostId, containerId, pageId, pageType, container, lp, isAttached = true, isRevealed = readyToShow)
                activeWindows[hostId] = holder
                if (readyToShow) {
                    LogKeeper.log(context, TAG, "Mounted page '$pageId' ($pageType) at ($x, $y) size ${width}x$height in :heavy")
                } else {
                    LogKeeper.log(context, TAG, "Mounted hidden bootstrap page '$pageId' ($pageType) at ($x, $y) size ${width}x$height in :heavy")
                }
            } catch (e: Throwable) {
                LogKeeper.logCrash(context, TAG, e)
            }
        }

        return IpcResult.success("Mounted $pageId")
    }

    /**
     * Reports real content height calculated by a Heavy page back to Main across Binder.
     */
    /** Forwards an eligible Heavy-page swipe to Main, where the owning ViewPager2 lives. */
    private fun shouldForwardSwipeForPageType(pageType: String, isMiniApp: Boolean = false): Boolean {
        if (isMiniApp) return false
        return pageType in setOf(
            "hybrid_grid", "default_hybrid", "tools",
            "apps", "apps_grid",
            "widgets_grid", "widgets", "widget", "single_widget",
            "scheduler", "app_tracker", "media_player", "notification", "notifications", "resources_tracker"
        )
    }

    private fun widgetConsumerTag(hostId: String): String = "heavy-page-widget-host:" + hostId

    private fun reportHorizontalPageSwipe(pageId: String, containerId: String, direction: Int) {
        if (direction != -1 && direction != 1) return
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        val event = HeavyEvent(
            eventId = "swipe_${hostId}_${System.currentTimeMillis()}",
            type = HeavyEventType.STATE_UPDATED,
            sourceId = hostId,
            payload = mapOf(
                "action" to ACTION_PAGE_HORIZONTAL_SWIPE,
                "pageId" to pageId,
                "containerId" to containerId,
                "direction" to direction.toString()
            )
        )
        LogKeeper.log(context, TAG, "Forwarding Heavy page swipe pageId=$pageId containerId=$containerId direction=$direction to Main")
        HeavyProcessHost.getInstance(context).reportEvent(event)
    }

    private fun reportDesiredPageHeight(pageId: String, newHeight: Int, containerId: String) {
        if (newHeight <= 0) return
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        val previous = lastReportedHeights[hostId]
        if (previous == newHeight) return
        lastReportedHeights[hostId] = newHeight

        LogKeeper.log(context, TAG, "Reporting desired height $newHeight for page '$pageId' container='$containerId' from :heavy to Main")
        val event = HeavyEvent(
            eventId = "height_${hostId}_${System.currentTimeMillis()}",
            type = HeavyEventType.STATE_UPDATED,
            sourceId = hostId,
            payload = mapOf(
                "action" to ACTION_PAGE_HEIGHT_CHANGED,
                "pageId" to pageId,
                "containerId" to containerId,
                "height" to newHeight.toString()
            )
        )
        HeavyProcessHost.getInstance(context).reportEvent(event)
    }

    /**
     * Updates screen coordinates and dimensions for an active Heavy page window.
     */
    fun updatePageBounds(command: HeavyCommand): IpcResult {
        val pageId = command.payload["pageId"] ?: command.targetId ?: ""
        val containerId = command.payload["containerId"] ?: "sidebar"
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        val x = command.payload["x"]?.toIntOrNull() ?: 0
        val y = command.payload["y"]?.toIntOrNull() ?: 0
        val width = command.payload["width"]?.toIntOrNull() ?: 0
        val height = command.payload["height"]?.toIntOrNull() ?: 0
        val readyToShow = command.payload["readyToShow"] == "true"

        mainHandler.post {
            val holder = activeWindows[hostId] ?: return@post
            updateBoundsInternal(holder, x, y, width, height, readyToShow)
        }

        return IpcResult.success("Bounds updated")
    }

    /**
     * Delivers Back to the active Heavy-owned page on Heavy's main thread and returns
     * whether that page consumed it. The bounded wait keeps Main's Back path deterministic.
     */
    fun dispatchBack(command: HeavyCommand): IpcResult {
        val pageId = command.payload["pageId"] ?: command.targetId.orEmpty()
        val containerId = command.payload["containerId"] ?: "sidebar"
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        if (pageId.isBlank()) {
            return IpcResult.error(IpcErrorCode.MARSHAL_ERROR, "Missing Heavy page ID for Back dispatch")
        }
        // Avoid posting to Heavy's UI thread for every Back press when this page has no
        // transient popup. The set is updated synchronously by the page's dim callback.
        if (!activePopupPageIds.containsKey(hostId)) {
            return IpcResult.success("BACK_NOT_CONSUMED")
        }
        var consumed = false
        val completed = CountDownLatch(1)
        val dispatch = Runnable {
            try {
                val pageView = activeEmbeddedHosts[hostId]?.pageView
                    ?: activeWindows[hostId]?.containerView?.getChildAt(0)
                consumed = (pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onBackPressed() == true
                LogKeeper.log(context, TAG, "Back dispatched to Heavy page '$pageId'; consumed=$consumed")
            } catch (e: Throwable) {
                LogKeeper.logCrash(context, TAG, e)
            } finally {
                completed.countDown()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch.run()
        } else {
            mainHandler.post(dispatch)
            val finished = try {
                completed.await(500L, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            if (!finished) {
                return IpcResult.error(IpcErrorCode.TIMEOUT, "Timed out dispatching Back to Heavy page '$pageId'")
            }
        }
        return IpcResult.success(if (consumed) "BACK_CONSUMED" else "BACK_NOT_CONSUMED")
    }

    private fun updateBoundsInternal(holder: PageWindowHolder, x: Int, y: Int, width: Int, height: Int, readyToShow: Boolean): Boolean {
        if (!holder.isAttached) return false
        return try {
            var layoutChanged = false
            if (holder.layoutParams.x != x || holder.layoutParams.y != y) {
                holder.layoutParams.x = x
                holder.layoutParams.y = y
                layoutChanged = true
            }
            if (width > 0 && holder.layoutParams.width != width) {
                holder.layoutParams.width = width
                layoutChanged = true
            }
            if (height > 0 && holder.layoutParams.height != height) {
                holder.layoutParams.height = height
                layoutChanged = true
            }
            // Reveal if readyToShow is requested and page was previously hidden
            if (readyToShow && !holder.isRevealed) {
                holder.isRevealed = true
                holder.containerView.visibility = View.VISIBLE
                holder.containerView.alpha = 1f
                holder.layoutParams.flags = holder.layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                layoutChanged = true
                LogKeeper.log(context, TAG, "Revealed existing page '${holder.pageId}' in :heavy")
            }

            if (layoutChanged) {
                windowManager.updateViewLayout(holder.containerView, holder.layoutParams)
                LogKeeper.log(context, TAG, "Applied final bounds for '${holder.pageId}' to ($x, $y) ${width}x$height in :heavy (isRevealed=${holder.isRevealed})")
            } else {
                LogKeeper.log(context, TAG, "Bounds unchanged for '${holder.pageId}' ($x, $y) ${width}x$height in :heavy; update suppressed")
            }
            layoutChanged
        } catch (e: Throwable) {
            LogKeeper.logCrash(context, TAG, e)
            false
        }
    }

    private fun revealPageInternal(holder: PageWindowHolder) {
        holder.isRevealed = true
        holder.containerView.visibility = View.VISIBLE
        holder.containerView.alpha = 1f
        holder.layoutParams.flags = holder.layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        windowManager.updateViewLayout(holder.containerView, holder.layoutParams)
        LogKeeper.log(context, TAG, "Revealed existing page '${holder.pageId}' in :heavy")
    }

    // Testing / internal hooks
    internal fun isPageRevealed(pageId: String, containerId: String = "sidebar"): Boolean =
        activeWindows[HeavyPageHostIdentity.key(containerId, pageId)]?.isRevealed ?: false
    internal fun isPageAttached(pageId: String, containerId: String = "sidebar"): Boolean =
        activeWindows[HeavyPageHostIdentity.key(containerId, pageId)]?.isAttached ?: false
    internal fun isEmbeddedHostActive(pageId: String, containerId: String = "sidebar"): Boolean =
        activeEmbeddedHosts.containsKey(HeavyPageHostIdentity.key(containerId, pageId))

    /**
     * Creates a SurfaceControlViewHost in :heavy and returns a SurfacePackage in a Bundle (API 30+).
     */
    fun createSurfacePackage(params: Bundle): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            LogKeeper.log(context, TAG, "createSurfacePackage not supported on SDK < 30")
            return null
        }
        return createSurfacePackageApi30(params)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createSurfacePackageApi30(params: Bundle): Bundle? {
        val pageId = params.getString("pageId") ?: ""
        val containerId = params.getString("containerId") ?: "sidebar"
        val hostId = params.getString("hostId") ?: HeavyPageHostIdentity.key(containerId, pageId)
        val pageType = params.getString("pageType") ?: ""
        val hostToken = params.getBinder("hostToken")
        val displayId = params.getInt("displayId", android.view.Display.DEFAULT_DISPLAY)
        val width = params.getInt("width", 0)
        val height = params.getInt("height", 0)
        val backgroundColor = params.getInt("backgroundColor", 0)
        val isRight = params.getBoolean("isRight", true)

        if (pageId.isEmpty() || hostToken == null || width <= 0 || height <= 0) {
            LogKeeper.log(context, TAG, "Invalid createSurfacePackage params: pageId=$pageId, token=$hostToken, w=$width, h=$height")
            return null
        }

        // If host already exists for pageId, release the stale host before binding to the new hostToken
        activePopupPageIds.remove(hostId)
        val existing = activeEmbeddedHosts.remove(hostId)
        if (existing != null) {
            LogKeeper.log(context, TAG, "Releasing previous embedded host for '$pageId' before creating fresh SurfaceControlViewHost with new hostToken")
            mainHandler.post {
                try {
                    (existing.host as? android.view.SurfaceControlViewHost)?.release()
                } catch (e: Throwable) {
                    LogKeeper.logCrash(context, TAG, e)
                }
            }
        }

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
        @Suppress("DEPRECATION")
        val display = displayManager?.getDisplay(displayId)
            ?: displayManager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        if (display == null) {
            LogKeeper.log(context, TAG, "Cannot find displayId=$displayId for embedded page '$pageId'")
            return null
        }

        var resultBundle: Bundle? = null
        val latch = CountDownLatch(1)
        val requestExpired = AtomicBoolean(false)
        val createdHolder = AtomicReference<EmbeddedHostHolder?>(null)
        val createdHost = AtomicReference<android.view.SurfaceControlViewHost?>(null)

        mainHandler.post {
            try {
                if (requestExpired.get()) return@post
                val tHostStart = SystemClock.elapsedRealtime()
                LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_HOST_CREATION_START id=$pageId elapsedRealtime=$tHostStart")
                LogKeeper.log(context, TAG, "Creating SurfaceControlViewHost for '$pageId' ($pageType) size ${width}x$height in :heavy")
                val host = android.view.SurfaceControlViewHost(context, display, hostToken)
                createdHost.set(host)
                val tHostDone = SystemClock.elapsedRealtime()
                LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_HOST_CREATION_DONE id=$pageId elapsedRealtime=$tHostDone durationMs=${tHostDone - tHostStart}")
                val pageView: View = when (pageType) {
                    "calculator" -> {
                        CalculatorPageView(context) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            onHorizontalPageSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "hybrid_grid", "default_hybrid", "tools" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating HybridGridPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        HybridGridPageView(
                            context = context,
                            pageId = pageId,
                            scope = hostScope,
                            containerId = containerId,
                            onClose = {
                                LogKeeper.log(context, TAG, "HybridGrid requested onClose from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onDimSidebar = { dimmed ->
                                if (dimmed) activePopupPageIds[hostId] = true else activePopupPageIds.remove(hostId)
                                LogKeeper.log(context, TAG, "HybridGrid requested onDimSidebar($dimmed) from :heavy")
                                mainHandler.post {
                                    HeavyProcessHost.getInstance(context).requestSetDimmed(dimmed, containerId)
                                }
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                            loadWidgets()
                        }
                    }
                    "apps", "apps_grid" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating AppsPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
                        val prefKey = "sidebar_apps_${containerId}_$pageId"
                        if (!prefs.contains(prefKey)) {
                            val legacyVal = if (containerId == "sidebar" || containerId == "handle_1_swipe_left") {
                                prefs.getString("sidebar_apps_$pageId", null) ?: prefs.getString("sidebar_apps", null)
                            } else null
                            if (legacyVal != null) {
                                prefs.edit().putString(prefKey, legacyVal).apply()
                            }
                        }
                        val manager = SidebarAppsManager(context, prefs, hostScope, prefKey) {}
                        manager.ensureLoaded()
                        val pageConfig = PageManager.getInstance(context).getPage(containerId, pageId)
                            ?: SidebarPage(id = pageId, title = "Apps", type = pageType)
                        AppsPageView(
                            context = context,
                            handleId = containerId,
                            pageConfig = pageConfig,
                            manager = manager,
                            serviceScope = hostScope,
                            onCloseSidebar = {
                                LogKeeper.log(context, TAG, "AppsPageView requested onCloseSidebar from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onDimSidebar = { dimmed ->
                                if (dimmed) activePopupPageIds[hostId] = true else activePopupPageIds.remove(hostId)
                                LogKeeper.log(context, TAG, "AppsPageView requested onDimSidebar($dimmed) from :heavy")
                                mainHandler.post {
                                    HeavyProcessHost.getInstance(context).requestSetDimmed(dimmed, containerId)
                                }
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            },
                            containerId = containerId
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                            updateData(manager.activeItems)
                        }
                    }
                    "widgets_grid", "widgets" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating WidgetsGridPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        AppWidgetHelper.acquireListening(context, widgetConsumerTag(hostId))
                        WidgetsGridPageView(
                            context = context,
                            pageId = pageId,
                            scope = hostScope,
                            containerId = containerId,
                            onClose = {
                                LogKeeper.log(context, TAG, "WidgetsGridPageView requested onClose from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "widget", "single_widget" -> {
                        LogKeeper.log(context, TAG, "Instantiating WidgetPageView in :heavy for pageId='$pageId'")
                        AppWidgetHelper.acquireListening(context, widgetConsumerTag(hostId))
                        WidgetPageView(
                            context = context,
                            widgetIdStr = pageId,
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "compass" -> {
                        LogKeeper.log(context, TAG, "Instantiating CompassPageView in :heavy for pageId='$pageId'")
                        CompassPageView(context) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            onHorizontalPageSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "scheduler" -> {
                        LogKeeper.log(context, TAG, "Instantiating SchedulerPageView in :heavy for pageId='$pageId'")
                        SchedulerPageView(context, hostScope) { newH ->
                            reportDesiredPageHeight(pageId, newH, containerId)
                        }.apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "app_tracker" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating AppTrackerPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        AppTrackerPageView(
                            context = context,
                            containerId = containerId,
                            onCloseSidebar = {
                                LogKeeper.log(context, TAG, "AppTrackerPageView requested onCloseSidebar from :heavy")
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onAppSelected = {},
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "media_player" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating MediaPlayerPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        MediaPlayerPageView(
                            context = context,
                            onCloseSidebar = {
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            },
                            containerId = containerId
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "resources_tracker" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating ResourcesTrackerPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        ResourcesTrackerPageView(
                            context = context,
                            scope = hostScope,
                            containerId = containerId,
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "notifications", "notification" -> {
                        val containerId = params.getString("containerId") ?: "sidebar"
                        LogKeeper.log(context, TAG, "Instantiating NotificationPageView in :heavy for pageId='$pageId', containerId='$containerId'")
                        NotificationPageView(
                            context = context,
                            onCloseSidebar = {
                                HeavyProcessHost.getInstance(context).requestCloseSidebar(containerId)
                            },
                            onHideApp = { /* No-op */ },
                            onHeightChanged = { newH ->
                                reportDesiredPageHeight(pageId, newH, containerId)
                            }
                        ).apply {
                            if (backgroundColor != 0) {
                                applyThemeBackground(backgroundColor, isRight)
                            }
                        }
                    }
                    "test_notes", "work_notes", "reader", "dictionary", "translation", "test_app", "generic", "note" -> {
                        LogKeeper.log(context, TAG, "Instantiating mini-app embedded view in :heavy for pageId='$pageId', type='$pageType'")
                        val heavyFloatingHost = com.example.feature.floating.HeavyFloatingHost.getInstance(context)
                        val initialPayload = LinkedHashMap<String, String>()
                        val payloadBundle = params.getBundle("initialPayload")
                        if (payloadBundle != null) {
                            for (k in payloadBundle.keySet()) {
                                payloadBundle.getString(k)?.let { initialPayload[k] = it }
                            }
                        }
                        val bx = params.getInt("bounds_x", 100)
                        val by = params.getInt("bounds_y", 100)
                        val bw = if (width > 0) width else 600
                        val bh = if (height > 0) height else 800
                        val miniAppInstance = heavyFloatingHost.getActiveInstance(pageId)
                            ?: heavyFloatingHost.startInstance(pageId, pageType, WindowBounds(bx, by, bw, bh), initialPayload)
                        miniAppInstance?.createContentView(context) ?: View(context).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#181825"))
                        }
                    }
                    else -> {
                        if (params.getBoolean("isMiniApp", false)) {
                            LogKeeper.log(context, TAG, "Instantiating generic mini-app view in :heavy for pageId='$pageId', type='$pageType'")
                            val heavyFloatingHost = com.example.feature.floating.HeavyFloatingHost.getInstance(context)
                            val initialPayload = LinkedHashMap<String, String>()
                            val payloadBundle = params.getBundle("initialPayload")
                            if (payloadBundle != null) {
                                for (k in payloadBundle.keySet()) {
                                    payloadBundle.getString(k)?.let { initialPayload[k] = it }
                                }
                            }
                            val bx = params.getInt("bounds_x", 100)
                            val by = params.getInt("bounds_y", 100)
                            val bw = if (width > 0) width else 600
                            val bh = if (height > 0) height else 800
                            val miniAppInstance = heavyFloatingHost.getActiveInstance(pageId)
                                ?: heavyFloatingHost.startInstance(pageId, pageType, WindowBounds(bx, by, bw, bh), initialPayload)
                            miniAppInstance?.createContentView(context) ?: View(context).apply {
                                setBackgroundColor(android.graphics.Color.parseColor("#181825"))
                            }
                        } else {
                            LogKeeper.log(context, TAG, "Unsupported embedded page type '$pageType'")
                            latch.countDown()
                            return@post
                        }
                    }
                }

                val isMiniApp = params.getBoolean("isMiniApp", false) || pageType in listOf("test_notes", "work_notes", "reader", "dictionary", "translation", "test_app", "generic", "note")
                val finalHostHeight = if (isMiniApp) {
                    pageView.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
                    )
                    pageView.layout(0, 0, width, height)
                    val tMeasure = SystemClock.elapsedRealtime()
                    LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_FIRST_MEASURE_LAYOUT_DONE id=$pageId width=$width height=$height elapsedRealtime=$tMeasure")
                    height
                } else {
                    pageView.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                    )
                    val desiredH = when (pageView) {
                        is HybridGridPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is AppsPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is WidgetsGridPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is WidgetPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is CompassPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is SchedulerPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is AppTrackerPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is MediaPlayerPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        is ResourcesTrackerPageView -> pageView.getCurrentHeightPx().takeIf { it > 0 } ?: pageView.measuredHeight
                        else -> pageView.measuredHeight
                    }
                    if (desiredH > 0) desiredH else height
                }

                val swipeEnabled = shouldForwardSwipeForPageType(pageType, isMiniApp)
                val hostedContent: FrameLayout = (if (swipeEnabled) {
                    HeavyPageSwipeFrameLayout(
                        context = context,
                        swipeEnabled = true,
                        onSwipe = { direction -> reportHorizontalPageSwipe(pageId, containerId, direction) }
                    )
                } else {
                    FrameLayout(context)
                }).apply {
                    addView(
                        pageView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                }
                host.setView(hostedContent, width, finalHostHeight)
                if (isMiniApp) {
                    val tHostSet = SystemClock.elapsedRealtime()
                    LogKeeper.log(
                        context,
                        "TestNotesImeDebug",
                        "TOUCH_BOUNDARY_3_HEAVY_HOST_LIFECYCLE id=$pageId type=$pageType w=$width h=$finalHostHeight hostSetTime=$tHostSet"
                    )
                }
                if (isMiniApp) {
                    pageView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean {
                            pageView.viewTreeObserver.removeOnPreDrawListener(this)
                            val tPreDraw = SystemClock.elapsedRealtime()
                            LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_FIRST_PRE_DRAW id=$pageId elapsedRealtime=$tPreDraw")
                            return true
                        }
                    })
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        pageView.viewTreeObserver.registerFrameCommitCallback {
                            val tCommit = SystemClock.elapsedRealtime()
                            LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_FRAME_COMMITTED id=$pageId elapsedRealtime=$tCommit")
                            HeavyProcessHost.getInstance(context).reportEvent(HeavyEvent(
                                eventId = "frame_commit_${pageId}_$tCommit",
                                type = HeavyEventType.STATE_UPDATED,
                                sourceId = pageId,
                                payload = mapOf(
                                    "action" to "miniapp_frame_committed",
                                    "instanceId" to pageId,
                                    "commitTime" to tCommit.toString()
                                )
                            ))
                        }
                    }
                }
                (pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageSelected()
                val surfacePackage = host.surfacePackage
                val tDelivery = SystemClock.elapsedRealtime()
                if (isMiniApp) {
                    LogKeeper.log(context, "FloatingMiniAppTiming", "HEAVY_SURFACE_PACKAGE_DELIVERY id=$pageId elapsedRealtime=$tDelivery")
                }
                val holder = EmbeddedHostHolder(hostId, containerId, pageId, pageType, host, pageView, width, finalHostHeight)
                createdHolder.set(holder)
                if (requestExpired.get()) {
                    (pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageUnselected()
                    host.release()
                    createdHolder.set(null)
                    createdHost.set(null)
                    return@post
                }
                activeEmbeddedHosts[hostId] = holder

                resultBundle = Bundle().apply {
                    putBoolean("success", true)
                    putParcelable("surfacePackage", surfacePackage)
                    putInt("desiredHeight", finalHostHeight)
                }
                LogKeeper.log(context, TAG, "SurfaceControlViewHost created and SurfacePackage generated for '$pageId'")
            } catch (e: Throwable) {
                LogKeeper.logCrash(context, TAG, e)
            } finally {
                latch.countDown()
            }
        }

        val completed = try {
            latch.await(1500L, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            LogKeeper.logCrash(context, TAG, e)
            false
        }
        if (!completed) {
            requestExpired.set(true)
            mainHandler.post {
                val holder = createdHolder.getAndSet(null)
                if (holder != null) {
                    activeEmbeddedHosts.remove(hostId, holder)
                    try {
                        (holder.pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageUnselected()
                        (holder.host as? android.view.SurfaceControlViewHost)?.release()
                    } catch (e: Throwable) {
                        LogKeeper.logCrash(context, TAG, e)
                    }
                } else {
                    try {
                        createdHost.getAndSet(null)?.release()
                    } catch (e: Throwable) {
                        LogKeeper.logCrash(context, TAG, e)
                    }
                }
            }
            LogKeeper.log(context, TAG, "SurfacePackage request timed out for '$pageId'; scheduled late-host cleanup")
            return null
        }

        return resultBundle
    }

    /**
     * Updates dimensions of an active SurfaceControlViewHost without destroying/recreating the view.
     */
    fun relayoutSurfaceHost(hostId: String, width: Int, height: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val holder = activeEmbeddedHosts[hostId] ?: return false
        if (width <= 0 || height <= 0) return false
        if (holder.width == width && holder.height == height) return true
        holder.width = width
        holder.height = height

        mainHandler.post {
            try {
                LogKeeper.log(context, TAG, "Relayouting SurfaceControlViewHost for '${holder.pageId}' container='${holder.containerId}' to ${width}x$height in :heavy")
                (holder.host as? android.view.SurfaceControlViewHost)?.relayout(width, height)
            } catch (e: Throwable) {
                LogKeeper.logCrash(context, TAG, e)
            }
        }
        return true
    }

    /** Forwards Android memory pressure to active Heavy-owned Sidebar page views. */
    fun onTrimMemory(level: Int) {
        mainHandler.post {
            activeEmbeddedHosts.values.forEach { holder ->
                (holder.pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onTrimMemory(level)
            }
            activeWindows.values.forEach { holder ->
                (holder.containerView.getChildAt(0) as? com.example.feature.sidebar.SidebarPageControllable)?.onTrimMemory(level)
            }
        }
    }

    /**
     * Releases an active SurfaceControlViewHost and tears down its View hierarchy.
     */
    fun releaseSurfaceHost(hostId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        activePopupPageIds.remove(hostId)
        val holder = activeEmbeddedHosts.remove(hostId)
        lastReportedHeights.remove(hostId)
        if (holder == null) {
            mainHandler.post { AppWidgetHelper.releaseListening(widgetConsumerTag(hostId)) }
            return false
        }

        mainHandler.post {
            try {
                LogKeeper.log(context, TAG, "Releasing SurfaceControlViewHost for '${holder.pageId}' container='${holder.containerId}' in :heavy")
                (holder.pageView as? CompassPageView)?.stopListening()
                (holder.pageView as? SchedulerPageView)?.cleanup()
                (holder.pageView as? AppTrackerPageView)?.cleanup()
                (holder.pageView as? MediaPlayerPageView)?.cleanup()
                (holder.pageView as? ResourcesTrackerPageView)?.cleanup()
                (holder.pageView as? com.example.feature.sidebar.SidebarPageControllable)?.onPageUnselected()
                (holder.host as? android.view.SurfaceControlViewHost)?.release()
            } catch (e: Throwable) {
                LogKeeper.logCrash(context, TAG, e)
            } finally {
                AppWidgetHelper.releaseListening(widgetConsumerTag(hostId))
            }
        }
        return true
    }

    /**
     * Unmounts and tears down an active Heavy page window.
     */
    fun unmountPage(command: HeavyCommand): IpcResult {
        val pageId = command.payload["pageId"] ?: command.targetId ?: ""
        val containerId = command.payload["containerId"] ?: "sidebar"
        val hostId = HeavyPageHostIdentity.key(containerId, pageId)
        mainHandler.post {
            unmountPageInternal(hostId)
            releaseSurfaceHost(hostId)
        }
        return IpcResult.success("Unmounted $pageId")
    }

    /**
     * Unmounts all active Heavy page windows immediately.
     */
    fun unmountAll() {
        mainHandler.post {
            val keys = ArrayList(activeWindows.keys)
            for (key in keys) {
                unmountPageInternal(key)
            }
            val embeddedKeys = ArrayList(activeEmbeddedHosts.keys)
            for (key in embeddedKeys) {
                releaseSurfaceHost(key)
            }
        }
    }

    private fun unmountPageInternal(hostId: String) {
        activePopupPageIds.remove(hostId)
        lastReportedHeights.remove(hostId)
        AppWidgetHelper.releaseListening(widgetConsumerTag(hostId))
        val holder = activeWindows.remove(hostId) ?: return
        if (holder.isAttached) {
            try {
                (holder.containerView.getChildAt(0) as? CompassPageView)?.stopListening()
                (holder.containerView.getChildAt(0) as? SchedulerPageView)?.cleanup()
                (holder.containerView.getChildAt(0) as? AppTrackerPageView)?.cleanup()
                (holder.containerView.getChildAt(0) as? MediaPlayerPageView)?.cleanup()
                (holder.containerView.getChildAt(0) as? ResourcesTrackerPageView)?.cleanup()
                (holder.containerView.getChildAt(0) as? com.example.feature.sidebar.SidebarPageControllable)?.onPageUnselected()
                windowManager.removeViewImmediate(holder.containerView)
                holder.isAttached = false
                LogKeeper.log(context, TAG, "Unmounted page window '${holder.pageId}' container='${holder.containerId}' in :heavy")
            } catch (e: Throwable) {
                LogKeeper.log(context, TAG, "Failed to remove window for '${holder.pageId}' container='${holder.containerId}': ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "HeavyPageHostManager"
        const val ACTION_PAGE_HEIGHT_CHANGED = "page_height_changed"
        const val ACTION_PAGE_HORIZONTAL_SWIPE = "page_horizontal_swipe"

        @Volatile
        private var instance: HeavyPageHostManager? = null

        fun getInstance(context: Context): HeavyPageHostManager {
            return instance ?: synchronized(this) {
                instance ?: HeavyPageHostManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
