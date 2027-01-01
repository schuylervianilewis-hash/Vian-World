package com.example.feature.sidebar

import android.content.Context
import android.os.Build
import android.os.SystemClock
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

    /**
     * Attaches and displays the Sidebar overlay for the active container state and docking edge.
     */
    fun showSidebar(
        state: SidebarRuntimeState,
        edge: HandleEdge,
        requestStartedAtElapsed: Long = SystemClock.elapsedRealtime()
    ) {
        val coordinatorRequestedAt = SystemClock.elapsedRealtime()
        runOnMain {
            val startedAt = SystemClock.elapsedRealtime()
            LogKeeper.log(
                appContext,
                "SidebarPerf",
                "OPEN_MAIN_QUEUE_WAIT durationMs=${startedAt - coordinatorRequestedAt} totalFromRequestMs=${startedAt - requestStartedAtElapsed}"
            )
            if (!canDrawOverlays()) {
                LogKeeper.log(appContext, TAG, "Cannot attach SidebarWindow: overlay permission not granted.")
                return@runOnMain
            }

            val currentWindow = activeSidebarWindow
            val currentView = currentWindow?.sidebarView

            // If already attached with matching edge, update state in place and bring to front
            if (currentWindow != null && currentView != null && activeEdge == edge && currentWindow.isAttached) {
                if (activeTouchShield?.isAttached != true) {
                    LogKeeper.log(appContext, TAG, "Sidebar touch shield missing; rebuilding overlay pair")
                    detachSidebarImmediate()
                } else {
                    currentView.updateState(state)
                    activeTouchShield?.setAboveIme(
                        currentWindow.layoutParams.flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0
                    )
                    if (!currentWindow.isVisible) {
                        floatingWindowManager.showWindow(SidebarWindow.WINDOW_ID)
                    } else {
                        activeTouchShield?.setVisible(true)
                        floatingWindowManager.bringToFront(SidebarWindow.WINDOW_ID)
                    }
                    return@runOnMain
                }
            }

            // If edge changed or previously attached, detach cleanly first to avoid duplicate windows
            detachSidebarImmediate()
            if (activeSidebarWindow != null) {
                LogKeeper.logError(appContext, TAG, "Previous Sidebar window is still attached; refusing to create a duplicate")
                return@runOnMain
            }

            try {
                val touchShield = SidebarTouchShield(
                    context = appContext,
                    onOutsideGestureStarted = {
                        activeSidebarWindow?.sidebarView?.hasTransientUiForOutsideTap() == true
                    },
                    onOutsideTap = { popupWasOpen ->
                        handleOutsideTap(popupWasOpen)
                    }
                )
                activeTouchShield = touchShield
                if (!touchShield.attach()) {
                    activeTouchShield = null
                    LogKeeper.logError(appContext, TAG, "Failed to attach Sidebar outside-touch shield")
                    return@runOnMain
                }

                val windowCreateStartedAt = SystemClock.elapsedRealtime()
                val window = SidebarWindow(
                    windowId = SidebarWindow.WINDOW_ID,
                    context = appContext,
                    edge = edge,
                    physicalHandleId = state.handleId,
                    containerId = state.containerId,
                    pageConfigs = state.pages,
                    defaultPageIndex = state.currentPageIndex,
                    onCloseRequested = {
                        // Route all user-facing close requests through the runtime manager
                        // so open state is cleared as well as the overlay being detached.
                        SidebarManager.getInstance(appContext).closeSidebar()
                    },
                    onImeLayerChanged = { aboveIme ->
                        touchShield.setAboveIme(aboveIme)
                    }
                )
                LogKeeper.log(
                    appContext,
                    "SidebarPerf",
                    "OPEN_WINDOW_OBJECT_READY durationMs=${SystemClock.elapsedRealtime() - windowCreateStartedAt}"
                )
                window.addLifecycleListener(object : WindowLifecycleListener {
                    override fun onStateChanged(
                        window: FloatingWindow,
                        oldState: WindowState,
                        newState: WindowState
                    ) {
                        runOnMain {
                            when (newState) {
                                WindowState.VISIBLE -> touchShield.setVisible(true)
                                WindowState.DESTROYED -> {
                                    if (window.isAttached) {
                                        // WindowManager teardown failed; keep blocking click-through.
                                        touchShield.setVisible(true)
                                    } else {
                                        touchShield.detach()
                                        if (activeTouchShield === touchShield) {
                                            activeTouchShield = null
                                        }
                                        if (activeSidebarWindow === window) {
                                            activeSidebarWindow = null
                                            activeEdge = null
                                        }
                                    }
                                }
                                else -> touchShield.setVisible(false)
                            }
                        }
                    }
                })

                activeSidebarWindow = window
                activeEdge = edge

                if (!floatingWindowManager.registerWindow(window)) {
                    throw IllegalStateException("SidebarWindow registration failed")
                }
                val attachStartedAt = SystemClock.elapsedRealtime()
                if (!floatingWindowManager.showWindow(window.windowId)) {
                    throw IllegalStateException("SidebarWindow attachment failed")
                }
                LogKeeper.log(
                    appContext,
                    "SidebarPerf",
                    "OPEN_WINDOW_ATTACH_READY durationMs=${SystemClock.elapsedRealtime() - attachStartedAt} totalFromRequestMs=${SystemClock.elapsedRealtime() - requestStartedAtElapsed}"
                )
                floatingWindowManager.bringToFront(window.windowId)

                window.sidebarView?.updateState(state)
                window.sidebarView?.animateIn()
                LogKeeper.log(appContext, TAG, "SidebarWindow attached successfully via FloatingWindowManager for container=${state.containerId}, edge=$edge")
                LogKeeper.recordComponentState(appContext, "SidebarHomeGrid", "OPENED", "pageCount=${state.pages.size}")
                LogKeeper.recordWorkSample(appContext, "SidebarHomeGrid", "open_attach", SystemClock.elapsedRealtime() - startedAt)
                LogKeeper.logMemorySnapshot(appContext, "sidebar-open")
            } catch (e: Exception) {
                LogKeeper.recordWorkSample(appContext, "SidebarHomeGrid", "open_attach", SystemClock.elapsedRealtime() - startedAt, failed = true)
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
            SidebarManager.getInstance(appContext).closeSidebar()
        }
    }

    /** Forwards Android memory pressure to the active Sidebar page views. */
    fun onTrimMemory(level: Int) {
        runOnMain {
            activeSidebarWindow?.sidebarView?.onTrimMemory(level)
        }
    }

    /**
     * Closes the Sidebar overlay with slide-out animation and detaches cleanly.
     */
    fun closeSidebar() {
        runOnMain {
            val window = activeSidebarWindow
            if (window == null) {
                activeTouchShield?.detach()
                activeTouchShield = null
                return@runOnMain
            }
            LogKeeper.log(
                appContext,
                TAG,
                "SIDEBAR_CLOSE_REQUEST windowAttached=${window.isAttached} hasView=${window.sidebarView != null}"
            )
            val view = window.sidebarView
            if (view == null || !window.isAttached) {
                detachSidebarImmediate()
                return@runOnMain
            }

            if (view.isKeyboardActive()) view.hideKeyboard()
            view.closeWithAnimation {
                LogKeeper.log(appContext, TAG, "SIDEBAR_CLOSE_ANIMATION_FINISHED")
                detachSidebarImmediate()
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

    /**
     * Immediately unregisters and detaches the active view via FloatingWindowManager without animation.
     */
    fun detachSidebarImmediate() {
        runOnMain {
            val window = activeSidebarWindow
            if (window == null) {
                activeTouchShield?.detach()
                activeTouchShield = null
                return@runOnMain
            }

            try {
                com.example.feature.element.ElementRuntimeResolver.getInstance(appContext).releaseAll()
            } catch (e: Exception) {
                LogKeeper.logError(appContext, TAG, "Failed to release Sidebar element runtime state", e)
            }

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
                LogKeeper.log(appContext, TAG, "SIDEBAR_WINDOW_DETACHED windowId=" + window.windowId)
                LogKeeper.recordComponentState(appContext, "SidebarHomeGrid", "CLOSED")
                LogKeeper.logMemorySnapshot(appContext, "sidebar-closed")
            } else {
                // Never leave a still-visible Sidebar with its outside-touch shield removed.
                LogKeeper.logError(appContext, TAG, "SidebarWindow is still attached; keeping its touch shield active")
                activeTouchShield?.setVisible(true)
            }
        }
    }

    fun isSidebarVisible(): Boolean = activeSidebarWindow?.isAttached == true && activeSidebarWindow?.sidebarView != null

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
