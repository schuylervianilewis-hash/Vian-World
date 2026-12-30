package com.example.feature.sidebar

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import com.example.core.FloatingWindow
import com.example.core.FloatingWindowManager
import com.example.core.LogKeeper
import com.example.core.PageManager
import com.example.core.SidebarPage
import com.example.core.WindowBounds
import com.example.util.HandleEdge

/**
 * SidebarWindow: FloatingWindow implementation for the Sidebar Page Container overlay.
 *
 * Integrates directly with [FloatingWindowManager] to ensure:
 * 1. Authoritative Z-order tracking alongside any runtime overlay windows.
 * 2. Proper focus management and hardware touch interception.
 * 3. Safe dormant folding and memory release during onTrimMemory events.
 * 4. Window lifecycle observation through standard FloatingWindow hooks.
 */
class SidebarWindow(
    windowId: String = WINDOW_ID,
    context: Context,
    val edge: HandleEdge,
    val physicalHandleId: String = "sidebar",
    val containerId: String = "sidebar",
    private val pageConfigs: List<SidebarPage>? = null,
    private val defaultPageIndex: Int = 0,
    private val onCloseRequested: () -> Unit,
    private val onImeLayerChanged: (Boolean) -> Unit = {}
) : FloatingWindow(windowId, context, TYPE_PAGE) {

    var sidebarView: SidebarView? = null
        private set

    init {
        val density = context.resources.displayMetrics.density
        val widthPx = (219 * density).toInt()
        val screenHeight = context.resources.displayMetrics.heightPixels
        val screenWidth = context.resources.displayMetrics.widthPixels

        bounds = WindowBounds(
            x = if (edge == HandleEdge.RIGHT) screenWidth - widthPx else 0,
            y = 0,
            width = widthPx,
            height = screenHeight
        )

        layoutParams.width = widthPx
        layoutParams.height = WindowManager.LayoutParams.WRAP_CONTENT
        layoutParams.gravity = if (edge == HandleEdge.RIGHT)
            Gravity.END or Gravity.BOTTOM
        else
            Gravity.START or Gravity.BOTTOM
        layoutParams.flags = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        layoutParams.x = 0
        layoutParams.y = 0
    }

    override fun getOrCreateContainerView(): FrameLayout {
        if (sidebarView == null) {
            val viewStartedAt = SystemClock.elapsedRealtime()
            val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val pages = pageConfigs ?: PageManager.getInstance(context).getPageStack(containerId)
            val sv = SidebarView(
                context = context,
                prefs = prefs,
                windowManager = wm,
                physicalHandleId = physicalHandleId,
                containerId = containerId,
                pageConfigs = pages,
                defaultPageIndex = defaultPageIndex,
                onClose = onCloseRequested,
                onWindowFlagsChanged = { flags ->
                    layoutParams.flags = flags
                    onImeLayerChanged(flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0)
                }
            )
            sidebarView = sv
            LogKeeper.log(
                context,
                "SidebarPerf",
                "OPEN_SIDEBAR_VIEW_READY durationMs=${SystemClock.elapsedRealtime() - viewStartedAt} pageCount=${pages.size}"
            )
            val svParams = sv.sidebarLayoutParams
            layoutParams.width = svParams.width
            layoutParams.height = svParams.height
            layoutParams.gravity = svParams.gravity
            layoutParams.flags = svParams.flags
            layoutParams.softInputMode = svParams.softInputMode
        }
        return sidebarView!!
    }

    override fun getView(): FrameLayout? = sidebarView

    override fun onDestroy() {
        sidebarView?.removeAllViews()
        sidebarView = null
        super.onDestroy()
    }

    companion object {
        const val WINDOW_ID = "sidebar_container_overlay"
    }
}
