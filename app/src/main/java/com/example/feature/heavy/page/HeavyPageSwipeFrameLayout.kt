package com.example.feature.heavy.page

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.appwidget.AppWidgetHostView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

internal fun shouldForwardHeavyPageSwipe(
    deltaX: Float,
    deltaY: Float,
    touchSlop: Int,
    startedOnInteractiveTarget: Boolean
): Boolean {
    return !startedOnInteractiveTarget &&
        abs(deltaX) > touchSlop &&
        abs(deltaX) > abs(deltaY) * 1.25f
}

internal fun heavyPageSwipeDirection(deltaX: Float): Int = if (deltaX < 0f) 1 else -1

/**
 * Observes touch dispatch without intercepting child events. Only a clear horizontal gesture
 * that starts outside a clickable, focusable, text-selectable or horizontally scrollable
 * control is forwarded to Main's ViewPager2.
 */
internal class HeavyPageSwipeFrameLayout(
    context: Context,
    private val swipeEnabled: Boolean,
    private val onSwipe: (direction: Int) -> Unit
) : FrameLayout(context) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop * 2
    private var trackingGesture = false
    private var downX = 0f
    private var downY = 0f
    private var startedOnInteractiveTarget = false

    init {
        // Keep receiving the full gesture even when it starts in a non-clickable blank region.
        isClickable = true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                trackingGesture = swipeEnabled
                downX = event.rawX
                downY = event.rawY
                startedOnInteractiveTarget = swipeEnabled && isInteractiveTargetAt(event.rawX, event.rawY)
            }
        }

        val handled = super.dispatchTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                if (trackingGesture) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (shouldForwardHeavyPageSwipe(dx, dy, touchSlop, startedOnInteractiveTarget)) {
                        onSwipe(heavyPageSwipeDirection(dx))
                    }
                }
                resetGesture()
            }
            MotionEvent.ACTION_CANCEL -> resetGesture()
        }
        return handled
    }

    private fun isInteractiveTargetAt(rawX: Float, rawY: Float): Boolean {
        var target: View? = findDeepestTarget(this, rawX, rawY)
        while (target != null && target !== this) {
            if (target.isClickable || target.isLongClickable ||
                (target.isFocusable && target !is ViewGroup) ||
                target is EditText || target is SeekBar || target is AppWidgetHostView ||
                target is HorizontalScrollView || target is ViewPager2 ||
                (target is TextView && target.isTextSelectable) ||
                (target is RecyclerView && target.layoutManager?.canScrollHorizontally() == true) ||
                target.canScrollHorizontally(-1) || target.canScrollHorizontally(1)
            ) {
                return true
            }
            target = target.parent as? View
        }
        return false
    }

    private fun findDeepestTarget(view: View, rawX: Float, rawY: Float): View {
        if (view !is ViewGroup) return view
        for (index in view.childCount - 1 downTo 0) {
            val child = view.getChildAt(index)
            val location = IntArray(2)
            child.getLocationOnScreen(location)
            if (rawX >= location[0] && rawX < location[0] + child.width &&
                rawY >= location[1] && rawY < location[1] + child.height
            ) {
                return findDeepestTarget(child, rawX, rawY)
            }
        }
        return view
    }

    private fun resetGesture() {
        trackingGesture = false
        startedOnInteractiveTarget = false
    }
}
