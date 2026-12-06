package com.example.feature.sidebar

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import com.example.core.LogKeeper

/**
 * Full-screen, transparent touch target behind the narrow Sidebar panel.
 *
 * Sidebar itself remains NOT_TOUCH_MODAL so an outside gesture reaches this view rather
 * than the app underneath. This window is non-focusable and covers the app content area;
 * the system status/navigation bars remain system-owned. It is deliberately not registered
 * with FloatingWindowManager, so it cannot affect mini-app focus, z-order or collision logic.
 */
internal class SidebarTouchShield(
    context: Context,
    private val onOutsideGestureStarted: () -> Boolean,
    private val onOutsideTap: (transientUiWasOpen: Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var shieldView: FrameLayout? = null
    private var shieldParams: WindowManager.LayoutParams? = null
    private var trackingGesture = false
    private val outsideGestureSnapshot = SidebarOutsideGestureSnapshot()
    private var closeRequested = false

    val isAttached: Boolean
        get() = shieldView?.isAttachedToWindow == true

    fun attach(): Boolean {
        if (isAttached) {
            setVisible(true)
            return true
        }

        val view = shieldView ?: createShieldView().also { shieldView = it }
        val params = shieldParams ?: createLayoutParams().also { shieldParams = it }
        return try {
            if (!view.isAttachedToWindow) {
                windowManager.addView(view, params)
            }
            view.visibility = View.VISIBLE
            true
        } catch (e: Exception) {
            if (view.isAttachedToWindow) {
                try {
                    windowManager.removeViewImmediate(view)
                } catch (_: Exception) {}
            }
            shieldView = null
            shieldParams = null
            LogKeeper.logError(appContext, TAG, "Could not attach Sidebar touch shield", e)
            false
        }
    }

    fun setVisible(visible: Boolean) {
        val view = shieldView ?: return
        trackingGesture = false
        outsideGestureSnapshot.cancel()

        // Change the view visibility before updating flags so a hidden shield never
        // briefly remains a visible, NOT_TOUCHABLE overlay on Android 12+.
        if (visible) {
            closeRequested = false
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }

        val params = shieldParams
        if (params != null) {
            val notTouchableFlag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            val updatedFlags = if (visible) {
                params.flags and notTouchableFlag.inv()
            } else {
                params.flags or notTouchableFlag
            }
            if (updatedFlags != params.flags) {
                params.flags = updatedFlags
                if (view.isAttachedToWindow) {
                    try {
                        windowManager.updateViewLayout(view, params)
                    } catch (e: Exception) {
                        LogKeeper.logError(appContext, TAG, "Could not update Sidebar touch shield visibility", e)
                    }
                }
            }
        }
    }

    /**
     * The shield must follow Sidebar's IME layer. When Sidebar is above the keyboard,
     * the non-focusable shield is also above it and consumes an outside key tap. When a
     * Sidebar EditText owns the IME, both windows move below the keyboard so typing works.
     */
    fun setAboveIme(aboveIme: Boolean) {
        val params = shieldParams ?: return
        val altFocusableFlag = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        val updatedFlags = if (aboveIme) {
            params.flags and altFocusableFlag.inv()
        } else {
            params.flags or altFocusableFlag
        }
        if (updatedFlags == params.flags) return

        params.flags = updatedFlags
        val view = shieldView
        if (view?.isAttachedToWindow == true) {
            try {
                windowManager.updateViewLayout(view, params)
            } catch (e: Exception) {
                LogKeeper.logError(appContext, TAG, "Could not update Sidebar touch shield IME layer", e)
            }
        }
    }

    fun detach() {
        val view = shieldView
        if (view?.isAttachedToWindow == true) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (e: Exception) {
                LogKeeper.logError(appContext, TAG, "Could not detach Sidebar touch shield", e)
            }
        }
        shieldView = null
        shieldParams = null
        trackingGesture = false
        outsideGestureSnapshot.cancel()
        closeRequested = false
    }

    private fun createShieldView(): FrameLayout {
        return FrameLayout(appContext).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            isFocusable = false
            val contentDim = View(appContext).apply {
                setBackgroundColor(Color.argb(18, 0, 0, 0))
                isClickable = false
                isFocusable = false
            }
            addView(contentDim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            setOnApplyWindowInsetsListener { _, insets ->
                val dimParams = contentDim.layoutParams as LayoutParams
                val topInset = insets.systemWindowInsetTop
                val bottomInset = insets.systemWindowInsetBottom
                if (dimParams.topMargin != topInset || dimParams.bottomMargin != bottomInset) {
                    dimParams.topMargin = topInset
                    dimParams.bottomMargin = bottomInset
                    contentDim.layoutParams = dimParams
                }
                insets
            }
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        trackingGesture = true
                        // Snapshot before PopupWindow's own outside-touch dismissal can run.
                        outsideGestureSnapshot.begin(
                            try { onOutsideGestureStarted() } catch (_: Throwable) { false }
                        )
                        true
                    }
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_POINTER_DOWN,
                    MotionEvent.ACTION_POINTER_UP -> true
                    MotionEvent.ACTION_UP -> {
                        val shouldHandle = trackingGesture
                        val popupWasOpen = outsideGestureSnapshot.finish()
                        trackingGesture = false
                        if (shouldHandle && !closeRequested) {
                            if (!popupWasOpen) closeRequested = true
                            onOutsideTap(popupWasOpen)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        trackingGesture = false
                        outsideGestureSnapshot.cancel()
                        true
                    }
                    else -> true
                }
            }
        }
    }

    private fun createLayoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
    }

    companion object {
        private const val TAG = "SidebarTouchShield"
    }
}
