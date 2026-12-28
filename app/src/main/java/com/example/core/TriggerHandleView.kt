package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import com.example.util.HandleEdge
import com.example.util.HandleShapeDrawable

/**
 * A missing long-press action must not consume ACTION_UP; otherwise a slow swipe is lost.
 * MOVE_HANDLE remains a deliberate consuming long-press sentinel.
 */
internal fun shouldConsumeHandleLongPress(actionKey: String): Boolean =
    actionKey != HandleManager.ACTION_NONE

/**
 * Returns the navigation-bar inset on the physical edge occupied by a side handle.
 * Top/bottom handles do not use this horizontal edge offset.
 */
internal fun navigationBarInsetForHandleEdge(
    edge: HandleEdge,
    leftInset: Int,
    rightInset: Int,
    isLandscape: Boolean = false
): Int {
    // Reserve the physical navigation edge in every orientation. Use stable insets so
    // immersive/gesture modes do not let the handle drift into the system navigation area.
    return when (edge) {
        HandleEdge.LEFT -> leftInset.coerceAtLeast(0)
        HandleEdge.RIGHT -> rightInset.coerceAtLeast(0)
        HandleEdge.TOP, HandleEdge.BOTTOM -> 0
    }
}

/**
 * Keep side handles compact in landscape, where the available edge height is limited.
 * Preserve configured dimensions in portrait and for top/bottom handles.
 */
internal fun handleHeightForOrientation(
    edge: HandleEdge,
    heightDp: Int,
    isLandscape: Boolean
): Int = if (isLandscape && (edge == HandleEdge.LEFT || edge == HandleEdge.RIGHT)) {
    (heightDp * 0.6f).toInt().coerceAtLeast(1)
} else {
    heightDp
}

/**
 * TriggerHandleView: Floating touch-responsive edge overlay view.
 * Performs edge attachment, gesture recognition, and drag repositioning.
 */
@SuppressLint("ViewConstructor")
class TriggerHandleView(
    context: Context,
    private var config: HandleConfig,
    private val onGestureAction: (actionKey: String, gesture: String, handleConfig: HandleConfig) -> Unit
) : View(context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val shapeDrawable = HandleShapeDrawable(config.shape, config.edge, config.color)
    private var isAttached = false
    private val layoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    )

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var gestureHandled = false
    private var movingHandle = false
    private var moveStartPercent = 0f
    private var navigationBarInsetLeft = 0
    private var navigationBarInsetRight = 0

    private val longPressHandler = Handler(Looper.getMainLooper())
    private var longPressPending = false
    private var downRawX = 0f
    private var downRawY = 0f
    private val longPressFallback = Runnable {
        if (!longPressPending || gestureHandled || !isAttachedToWindow) return@Runnable
        longPressPending = false
        val action = config.onLongPressAction
        LogKeeper.log(context, "HandleGesture", "LONG_PRESS_FALLBACK_FIRED handle=" + config.id + " action=" + action)
        if (shouldConsumeHandleLongPress(action)) {
            gestureHandled = true
            if (action == HandleManager.ACTION_MOVE_HANDLE) {
                movingHandle = true
                moveStartPercent = config.positionPercent
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                LogKeeper.log(context, "HandleGesture", "MOVE_START handle=" + config.id + " source=fallback")
            } else {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onGestureAction(action, HandleGestures.LONG_PRESS, config)
                LogKeeper.log(context, "HandleGesture", "DETECTED handle=" + config.id + " gesture=" + HandleGestures.LONG_PRESS + " action=" + action + " source=fallback")
            }
        }
    }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (!gestureHandled) {
                if (config.onTapAction != HandleManager.ACTION_NONE) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    onGestureAction(config.onTapAction, HandleGestures.TAP, config)
                    LogKeeper.log(context, "HandleGesture", "DETECTED handle=${config.id} gesture=${HandleGestures.TAP} action=${config.onTapAction}")
                    return true
                }
            }
            return false
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (gestureHandled) return false
            if (config.onDoubleTapAction != HandleManager.ACTION_NONE) {
                gestureHandled = true
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                onGestureAction(config.onDoubleTapAction, HandleGestures.DOUBLE_TAP, config)
                LogKeeper.log(context, "HandleGesture", "DETECTED handle=${config.id} gesture=${HandleGestures.DOUBLE_TAP} action=${config.onDoubleTapAction}")
                return true
            }
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            if (gestureHandled) return
            val action = config.onLongPressAction
            // Distinguish a recognizer failure from a missing/stale configured action in Log Keeper.
            LogKeeper.log(context, "HandleGesture", "LONG_PRESS_RECOGNIZED handle=${config.id} action=$action")
            if (!shouldConsumeHandleLongPress(action)) {
                LogKeeper.log(context, "HandleGesture", "LONG_PRESS_NO_ACTION handle=${config.id}")
                return
            }

            gestureHandled = true
            if (action == HandleManager.ACTION_MOVE_HANDLE) {
                movingHandle = true
                moveStartPercent = config.positionPercent
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                LogKeeper.log(context, "HandleGesture", "MOVE_START handle=${config.id}")
            } else {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onGestureAction(action, HandleGestures.LONG_PRESS, config)
                LogKeeper.log(context, "HandleGesture", "DETECTED handle=${config.id} gesture=${HandleGestures.LONG_PRESS} action=$action")
            }
        }


    })

    init {
        background = shapeDrawable
        updateDimensions()
    }

    fun updateConfig(newConfig: HandleConfig) {
        this.config = newConfig
        shapeDrawable.updateConfig(config.shape, config.edge, config.color)
        refreshLayout()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        rootWindowInsets?.let { onApplyWindowInsets(it) }
        requestApplyInsets()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        // Read stable navigation-bar bounds even while gesture navigation temporarily hides
        // its bar. Portrait handles reserve the matching side inset; landscape handles
        // intentionally sit on that strip instead.
        val leftInset: Int
        val rightInset: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val navigationInsets = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
            leftInset = navigationInsets.left
            rightInset = navigationInsets.right
        } else {
            @Suppress("DEPRECATION")
            val stableLeft = insets.stableInsetLeft
            @Suppress("DEPRECATION")
            val stableRight = insets.stableInsetRight
            leftInset = stableLeft
            rightInset = stableRight
        }

        if (leftInset != navigationBarInsetLeft || rightInset != navigationBarInsetRight) {
            navigationBarInsetLeft = leftInset
            navigationBarInsetRight = rightInset
            refreshLayout()
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshLayout()
        requestApplyInsets()
    }

    private fun refreshLayout() {
        updateDimensions()
        if (isAttached) {
            runCatching { windowManager.updateViewLayout(this, layoutParams) }
                .onFailure {
                    LogKeeper.logError(context, "TriggerHandleView", "Failed to update handle layout", it)
                }
        }
    }

    private fun updateDimensions() {
        val density = resources.displayMetrics.density
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val handleHeightDp = handleHeightForOrientation(config.edge, config.heightDp, isLandscape)
        val w = (config.widthDp * density).toInt()
        val h = (handleHeightDp * density).toInt()

        layoutParams.width = w
        layoutParams.height = h

        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        when (config.edge) {
            HandleEdge.LEFT -> {
                layoutParams.gravity = Gravity.START or Gravity.TOP
                layoutParams.x = navigationBarInsetForHandleEdge(
                    HandleEdge.LEFT, navigationBarInsetLeft, navigationBarInsetRight, isLandscape
                )
                layoutParams.y = ((screenH - h) * config.positionPercent).toInt()
            }
            HandleEdge.RIGHT -> {
                layoutParams.gravity = Gravity.END or Gravity.TOP
                layoutParams.x = navigationBarInsetForHandleEdge(
                    HandleEdge.RIGHT, navigationBarInsetLeft, navigationBarInsetRight, isLandscape
                )
                layoutParams.y = ((screenH - h) * config.positionPercent).toInt()
            }
            HandleEdge.TOP -> {
                layoutParams.gravity = Gravity.TOP or Gravity.START
                layoutParams.y = 0
                layoutParams.x = ((screenW - w) * config.positionPercent).toInt()
            }
            HandleEdge.BOTTOM -> {
                layoutParams.gravity = Gravity.BOTTOM or Gravity.START
                layoutParams.y = 0
                layoutParams.x = ((screenW - w) * config.positionPercent).toInt()
            }
        }
    }

    fun attachToWindow() {
        if (!OverlayAccessPolicy.canShowApplicationOverlays(context)) return
        if (!isAttached) {
            try {
                windowManager.addView(this, layoutParams)
                isAttached = true
            } catch (e: Exception) {
                LogKeeper.logError(context, "TriggerHandleView", "Failed to add handle view", e)
            }
        }
    }

    fun detachFromWindow() {
        if (isAttached) {
            try {
                windowManager.removeView(this)
                isAttached = false
            } catch (e: Exception) {
                LogKeeper.logError(context, "TriggerHandleView", "Failed to remove handle view", e)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        var touchUpDx = 0f
        var touchUpDy = 0f
        var shouldLogTouchUp = false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                gestureHandled = false
                movingHandle = false
                downRawX = event.rawX
                downRawY = event.rawY
                longPressPending = config.onLongPressAction != HandleManager.ACTION_NONE
                longPressHandler.removeCallbacks(longPressFallback)
                if (longPressPending) longPressHandler.postDelayed(longPressFallback, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressPending) {
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    if (kotlin.math.abs(event.rawX - downRawX) > slop || kotlin.math.abs(event.rawY - downRawY) > slop) {
                        longPressPending = false
                        longPressHandler.removeCallbacks(longPressFallback)
                        LogKeeper.log(context, "HandleGesture", "LONG_PRESS_CANCELLED_MOVEMENT handle=" + config.id)
                    }
                }
                if (movingHandle) {
                    val horizontal = config.edge == HandleEdge.TOP || config.edge == HandleEdge.BOTTOM
                    val travel = if (horizontal) {
                        resources.displayMetrics.widthPixels - layoutParams.width
                    } else {
                        resources.displayMetrics.heightPixels - layoutParams.height
                    }
                    val delta = if (horizontal) event.rawX - initialTouchX else event.rawY - initialTouchY
                    if (travel > 0) {
                        config = config.copy(positionPercent = (moveStartPercent + delta / travel).coerceIn(0.05f, 0.95f))
                        refreshLayout()
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                longPressPending = false
                longPressHandler.removeCallbacks(longPressFallback)
                if (movingHandle) {
                    movingHandle = false
                    HandleManager.getInstance(context).updateHandlePosition(config.id, config.positionPercent)
                    LogKeeper.log(context, "HandleGesture", "MOVE_END handle=${config.id}")
                }
                val dx = event.rawX - initialTouchX
                val dy = event.rawY - initialTouchY
                touchUpDx = dx
                touchUpDy = dy
                shouldLogTouchUp = true
                if (!gestureHandled) {
                    val threshold = 24f * resources.displayMetrics.density
                    val horizontal = kotlin.math.abs(dx) > kotlin.math.abs(dy)
                    val actionAndGesture = when {
                        horizontal && dx <= -threshold ->
                            config.onSwipeLeftAction to HandleGestures.SWIPE_LEFT
                        horizontal && dx >= threshold ->
                            config.onSwipeRightAction to HandleGestures.SWIPE_RIGHT
                        !horizontal && dy <= -threshold ->
                            config.onSwipeUpAction to HandleGestures.SWIPE_UP
                        !horizontal && dy >= threshold ->
                            config.onSwipeDownAction to HandleGestures.SWIPE_DOWN
                        else -> HandleManager.ACTION_NONE to ""
                    }
                    val (action, gesture) = actionAndGesture
                    if (action != HandleManager.ACTION_NONE) {
                        gestureHandled = true
                        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        onGestureAction(action, gesture, config)
                        LogKeeper.log(context, "HandleGesture", "DETECTED handle=${config.id} gesture=$gesture action=$action dx=${dx.toInt()} dy=${dy.toInt()}")
                    }
                }
            }
        }

        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            longPressPending = false
            longPressHandler.removeCallbacks(longPressFallback)
            if (movingHandle) {
                movingHandle = false
                config = config.copy(positionPercent = moveStartPercent)
                refreshLayout()
            }
            LogKeeper.log(context, "HandleGesture", "TOUCH_CANCEL handle=${config.id}")
        }

        // GestureDetector owns tap, double-tap and long-press recognition. Swipe recognition
        // is handled once, from the final displacement above, so slow swipes cannot be lost
        // between ACTION_MOVE and fling thresholds and no fling callback can double-dispatch.
        gestureDetector.onTouchEvent(event)
        if (shouldLogTouchUp) {
            LogKeeper.log(context, "HandleGesture", "TOUCH_UP handle=${config.id} dx=${touchUpDx.toInt()} dy=${touchUpDy.toInt()} handled=$gestureHandled configured=${config.onSwipeLeftAction},${config.onSwipeRightAction},${config.onSwipeUpAction},${config.onSwipeDownAction}")
        }
        return true
    }
}
