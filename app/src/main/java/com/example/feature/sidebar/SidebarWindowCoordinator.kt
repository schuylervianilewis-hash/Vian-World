package com.example.feature.sidebar

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import com.example.core.FloatingWindow
import com.example.core.FloatingWindowManager
import com.example.core.LogKeeper
import com.example.core.WindowLifecycleListener
import com.example.core.WindowState
import com.example.util.HandleEdge

/**
 * SidebarWindowCoordinator: Main-process coordinator managing the overlay window lifecycle
 * for the Sidebar container UI via the authoritative [FloatingWindowManager].
 *
 * Guarantees:
 * 1. Delegates overlay attachment, Z-ordering, and hierarchy to [FloatingWindowManager].
 * 2. Guaranteed Main-thread synchronization for all View hierarchy operations.
 * 3. Prevents duplicate Sidebar windows or views from accumulating.
 * 4. Observes overlay permission before attaching views.
 * 5. Clean teardown and memory reclamation upon dismissal.
 */
class SidebarWindowCoordinator private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val floatingWindowManager: FloatingWindowManager =
        FloatingWindowManager.getInstance(appContext)
    private val mainHandler: Handler = Handler(Looper.getMainLooper())

    private var activeSidebarWindow: SidebarWindow? = null
    private var activeTouchShield: SidebarTouchShield? = null
    private var activeEdge: HandleEdge? = null
    private var closeAnimationGeneration: Long = 0L
    private var isCloseAnimationRunning: Boolean = false

    /**
     * Attaches and displays the Sidebar overlay for the active container state and docking edge.
     */
    private fun isCachedWindowDisplayCompatible(window: SidebarWindow): Boolean {
        val metrics = appContext.resources.displayMetrics
        return window.displayWidthAtCreation == metrics.widthPixels &&
            window.displayHeightAtCreation == metrics.heightPixels &&
            window.displayDensityAtCreation == metrics.density
    }

    fun showSidebar(state: SidebarRuntimeState, edge: HandleEdge) {
        runOnMain {
            val showStartedAt = android.os.SystemClock.elapsedRealtime()
            if (!canDrawOverlays()) {
                LogKeeper.log(appContext, TAG, "Cannot attach SidebarWindow: overlay permission not granted.")
                return@runOnMain
            }
            closeAnimationGeneration += 1L

            val currentWindow = activeSidebarWindow
            val currentView = currentWindow?.sidebarView

            // Reuse the hidden shell after a normal close. Only the selected page is resumed;
            // the touch shield is recreated for each visible session.
            if (currentWindow != null && currentView != null && activeEdge == edge && currentWindow.isAttached &&
                isCachedWindowDisplayCompatible(currentWindow)
            ) {
                val staleShield = activeTouchShield
                val shieldWasRecreated = staleShield?.isAttached != true
                if (shieldWasRecreated) {
                    staleShield?.detach()
                    activeTouchShield = null
                }
                val touchShield = activeTouchShield ?: createTouchShield()
                if (touchShield == null) {
                    if (currentWindow.isVisible) detachSidebarImmediate()
                    return@runOnMain
                }

                val wasHidden = !currentWindow.isVisible
                val wasClosing = isCloseAnimationRunning
                currentView.updateState(state)
                touchShield.setAboveIme(
                    currentWindow.layoutParams.flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0
                )
                if (wasHidden) {
                    if (!floatingWindowManager.showWindow(SidebarWindow.WINDOW_ID)) {
                        touchShield.detach()
                        if (activeTouchShield === touchShield) activeTouchShield = null
                        return@runOnMain
                    }
                    currentView.setWindowActive(true)
                    currentView.animateIn()
                } else if (wasClosing) {
                    currentView.animateIn()
                } else {
                    floatingWindowManager.bringToFront(SidebarWindow.WINDOW_ID)
                }

                // The shield is a raw WindowManager overlay and is intentionally absent from
                // FloatingWindowManager's z-order registry. A cached Sidebar can therefore be
                // logically "already top" while the shield is physically above it (for example,
                // after another hide/show path retained the shield). Reassert the real WindowManager
                // order on every cached reopen, not only when this coordinator recreated the shield.
                if (wasHidden || shieldWasRecreated) {
                    val sidebarRaised = floatingWindowManager.refreshOverlayZOrder(SidebarWindow.WINDOW_ID)
                    if (!sidebarRaised) {
                        LogKeeper.logError(appContext, TAG, "Could not restore cached Sidebar above its outside-touch shield")
                    } else {
                        LogKeeper.log(
                            appContext,
                            TAG,
                            "SIDEBAR_ZORDER_RESTORED cachedReopen=true shieldRecreated=$shieldWasRecreated"
                        )
                    }
                }
                touchShield.setVisible(true)
                isCloseAnimationRunning = false
                currentView.postOnAnimation {
                    android.util.Log.d("SidebarPerf", "reopen_frame window=${currentWindow.windowId} elapsedMs=${android.os.SystemClock.elapsedRealtime() - showStartedAt}")
                }
                return@runOnMain
            }

            // If edge changed or previously attached, detach cleanly first to avoid duplicate windows
            detachSidebarImmediate()
            if (activeSidebarWindow != null) {
                LogKeeper.logError(appContext, TAG, "Previous Sidebar window is still attached; refusing to create a duplicate")
                return@runOnMain
            }

            try {
                if (createTouchShield() == null) return@runOnMain

                val window = SidebarWindow(
                    windowId = SidebarWindow.WINDOW_ID,
                    context = appContext,
                    edge = edge,
                    physicalHandleId = state.handleId,
                    containerId = state.containerId,
                    pageConfigs = state.pages,
                    defaultPageIndex = state.currentPageIndex,
                    onCloseRequested = {
                        closeSidebar()
                    },
                    onImeLayerChanged = { aboveIme ->
                        // The shield is replaced after each close; never retain the original instance.
                        activeTouchShield?.setAboveIme(aboveIme)
                    }
                )
                window.addLifecycleListener(object : WindowLifecycleListener {
                    override fun onStateChanged(
                        window: FloatingWindow,
                        oldState: WindowState,
                        newState: WindowState
                    ) {
                        runOnMain {
                            when (newState) {
                                WindowState.VISIBLE -> activeTouchShield?.setVisible(true)
                                WindowState.DESTROYED -> {
                                    if (window.isAttached) {
                                        // WindowManager teardown failed; keep blocking click-through.
                                        activeTouchShield?.setVisible(true)
                                    } else {
                                        activeTouchShield?.detach()
                                        activeTouchShield = null
                                        if (activeSidebarWindow === window) {
                                            activeSidebarWindow = null
                                            activeEdge = null
                                        }
                                    }
                                }
                                else -> activeTouchShield?.setVisible(false)
                            }
                        }
                    }
                })

                activeSidebarWindow = window
                activeEdge = edge

                if (!floatingWindowManager.registerWindow(window)) {
                    throw IllegalStateException("SidebarWindow registration failed")
                }
                if (!floatingWindowManager.showWindow(window.windowId)) {
                    throw IllegalStateException("SidebarWindow attachment failed")
                }
                floatingWindowManager.bringToFront(window.windowId)

                window.sidebarView?.updateState(state)
                window.sidebarView?.animateIn()
                window.sidebarView?.postOnAnimation {
                    android.util.Log.d("SidebarPerf", "first_open_frame container=${state.containerId} elapsedMs=${android.os.SystemClock.elapsedRealtime() - showStartedAt}")
                }
                LogKeeper.log(appContext, TAG, "SidebarWindow attached successfully via FloatingWindowManager for container=${state.containerId}, edge=$edge")
            } catch (e: Exception) {
                LogKeeper.logError(appContext, TAG, "Failed to attach SidebarWindow overlay", e)
                val failedWindow = activeSidebarWindow
                if (failedWindow != null) {
                    try {
                        floatingWindowManager.unregisterWindow(failedWindow.windowId)
                    } catch (_: Exception) {}
                }
                if (failedWindow == null || !failedWindow.isAttached) {
                    activeSidebarWindow = null
                    activeEdge = null
                    activeTouchShield?.detach()
                    activeTouchShield = null
                } else {
                    LogKeeper.logError(appContext, TAG, "SidebarWindow remains attached after failed show; retaining touch shield")
                    activeTouchShield?.setVisible(true)
                }
            }
        }
    }

    /**
     * Updates the currently displayed Sidebar view with new runtime state.
     */
    fun updateSidebar(state: SidebarRuntimeState) {
        runOnMain {
            val window = activeSidebarWindow
            if (window != null && window.isAttached) {
                window.sidebarView?.updateState(state)
            }
        }
    }

    /**
     * Navigates the active Sidebar ViewPager page by delta (-1 for previous, +1 for next).
     */
    fun navigatePage(delta: Int) {
        runOnMain {
            val window = activeSidebarWindow
            if (window != null && window.isAttached) {
                window.sidebarView?.navigatePage(delta)
            }
        }
    }

    /**
     * Handles a Back request delivered by the launcher process. View state is inspected and
     * changed on the main thread; a bounded wait lets the caller preserve normal launcher Back
     * behaviour when Sidebar is not visible.
     */
    fun dispatchBack(): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return dispatchBackOnMain()

        val completed = java.util.concurrent.CountDownLatch(1)
        var handled = false
        mainHandler.post {
            handled = dispatchBackOnMain()
            completed.countDown()
        }
        return try {
            completed.await(1200, java.util.concurrent.TimeUnit.MILLISECONDS) && handled
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun dispatchBackOnMain(): Boolean {
        if (!isSidebarVisible()) {
            LogKeeper.log(appContext, TAG, "Back ignored: Sidebar window is not visible")
            return false
        }
        val view = activeSidebarWindow?.sidebarView
        if (view == null) {
            LogKeeper.log(appContext, TAG, "Back ignored: visible window has no SidebarView")
            return false
        }
        if (view.dispatchBack()) {
            LogKeeper.log(appContext, TAG, "Back consumed by transient Sidebar UI")
            return true
        }
        LogKeeper.log(appContext, TAG, "Back closing Sidebar")
        closeSidebar()
        return true
    }

    /**
     * Popup-first outside dismissal. The popup state was captured at ACTION_DOWN because
     * PopupWindow can auto-dismiss before ACTION_UP reaches the full-screen touch shield.
     */
    private fun handleOutsideTap(popupWasOpenAtGestureStart: Boolean) {
        runOnMain {
            val view = activeSidebarWindow?.sidebarView
            if (popupWasOpenAtGestureStart) {
                view?.dismissTransientUiForOutsideTap()
                LogKeeper.log(appContext, TAG, "Outside gesture consumed by page transient UI; Sidebar remains open")
                return@runOnMain
            }
            closeSidebar()
        }
    }

    /** Forwards Android memory pressure to the active Sidebar page views. */
    fun onTrimMemory(level: Int) {
        runOnMain {
            val window = activeSidebarWindow
            window?.sidebarView?.onTrimMemory(level)
            if (window != null && !window.isVisible &&
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            ) {
                LogKeeper.log(appContext, TAG, "Evicting hidden Sidebar cache for memory trim level=$level")
                detachSidebarImmediate()
            }
        }
    }

    /**
     * Closes the Sidebar overlay with slide-out animation and detaches cleanly.
     */
    fun closeSidebar() {
        runOnMain {
            val closeStartedAt = android.os.SystemClock.elapsedRealtime()
            val window = activeSidebarWindow
            if (window == null) {
                activeTouchShield?.detach()
                activeTouchShield = null
                return@runOnMain
            }
            val view = window.sidebarView
            if (view == null || !window.isAttached) {
                detachSidebarImmediate()
                return@runOnMain
            }
            if (!window.isVisible) return@runOnMain

            if (view.isKeyboardActive()) view.hideKeyboard()
            val closeToken = ++closeAnimationGeneration
            isCloseAnimationRunning = true
            view.closeWithAnimation {
                if (closeToken == closeAnimationGeneration) {
                    hideSidebarRetainingWindow()
                    android.util.Log.d("SidebarPerf", "close_hidden window=${window.windowId} elapsedMs=${android.os.SystemClock.elapsedRealtime() - closeStartedAt}")
                }
            }
        }
    }

    /**
     * Dims or undims the active Sidebar window.
     */
    fun setSidebarDimmed(dimmed: Boolean) {
        runOnMain {
            activeSidebarWindow?.sidebarView?.setDimmed(dimmed)
        }
    }

    private fun createTouchShield(): SidebarTouchShield? {
        val shield = SidebarTouchShield(
            context = appContext,
            onOutsideGestureStarted = {
                activeSidebarWindow?.sidebarView?.hasTransientUiForOutsideTap() == true
            },
            onOutsideTap = { popupWasOpen -> handleOutsideTap(popupWasOpen) }
        )
        if (!shield.attach()) {
            LogKeeper.logError(appContext, TAG, "Failed to attach Sidebar outside-touch shield")
            return null
        }
        activeTouchShield = shield
        return shield
    }

    private fun releaseSidebarElementRuntime() {
        try {
            com.example.feature.element.ElementRuntimeResolver.getInstance(appContext).releaseAll()
        } catch (e: Exception) {
            LogKeeper.logError(appContext, TAG, "Failed to release Sidebar element runtime state", e)
        }
    }

    private fun hideSidebarRetainingWindow() {
        val window = activeSidebarWindow ?: return
        window.sidebarView?.setWindowActive(false)
        releaseSidebarElementRuntime()
        if (!floatingWindowManager.hideWindow(window.windowId)) {
            LogKeeper.logError(appContext, TAG, "Failed to hide Sidebar shell; falling back to full teardown")
            detachSidebarImmediate()
            return
        }
        activeTouchShield?.detach()
        activeTouchShield = null
        isCloseAnimationRunning = false
    }

    /**
     * Immediately unregisters and detaches the active view via FloatingWindowManager without animation.
     */
    fun detachSidebarImmediate() {
        runOnMain {
            // Invalidate any close animation callback before tearing down or finding no window.
            closeAnimationGeneration += 1L
            isCloseAnimationRunning = false
            val window = activeSidebarWindow
            if (window == null) {
                activeTouchShield?.detach()
                activeTouchShield = null
                return@runOnMain
            }

            window.sidebarView?.setWindowActive(false)
            releaseSidebarElementRuntime()
            isCloseAnimationRunning = false

            try {
                floatingWindowManager.unregisterWindow(window.windowId)
                LogKeeper.log(appContext, TAG, "SidebarWindow unregistered from FloatingWindowManager.")
            } catch (e: Exception) {
                LogKeeper.logError(appContext, TAG, "Failed to unregister SidebarWindow", e)
            }

            if (!window.isAttached) {
                activeSidebarWindow = null
                activeEdge = null
                activeTouchShield?.detach()
                activeTouchShield = null
            } else {
                // Never leave a still-visible Sidebar with its outside-touch shield removed.
                LogKeeper.logError(appContext, TAG, "SidebarWindow is still attached; keeping its touch shield active")
                window.sidebarView?.setWindowActive(true)
                activeTouchShield?.setVisible(true)
            }
        }
    }

    fun isSidebarVisible(): Boolean =
        activeSidebarWindow?.isAttached == true &&
            activeSidebarWindow?.isVisible == true &&
            activeSidebarWindow?.sidebarView != null

    private fun canDrawOverlays(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(appContext)
        } else {
            true
        }
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    companion object {
        private const val TAG = "SidebarWindowCoordinator"

        @Volatile
        private var instance: SidebarWindowCoordinator? = null

        fun getInstance(context: Context): SidebarWindowCoordinator {
            return instance ?: synchronized(this) {
                instance ?: SidebarWindowCoordinator(context.applicationContext).also { instance = it }
            }
        }
    }
}
