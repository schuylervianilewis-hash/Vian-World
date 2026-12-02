package com.example.feature.sidebar

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.RatingBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

internal object HeavyPageSwipePolicy {
    fun isHorizontalSwipe(dx: Float, dy: Float, touchSlop: Int): Boolean {
        return abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.25f
    }

    fun directionForDeltaX(dx: Float): Int = if (dx < 0f) 1 else -1
}

/**
 * Root wrapper for Heavy-hosted Sidebar pages whose touch stream otherwise terminates in :heavy.
 * It intercepts only a clear horizontal page gesture; nested horizontal controls and text selection
 * retain their own gestures. Page lifecycle/back/memory callbacks are delegated to the real page.
 */
internal class HeavyPageSwipeContainer(
    context: Context,
    val contentView: View,
    private val onSwipe: (direction: Int) -> Unit
) : FrameLayout(context), SidebarPageControllable {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var downTarget: View? = null
    private var forwardedGesture = false

    init {
        isClickable = true
        addView(contentView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // Children can request interception suppression during vertical scroll. This wrapper
        // still arbitrates by axis; horizontal controls are explicitly excluded below.
        super.requestDisallowInterceptTouchEvent(false)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTarget = findDeepestView(this, event.x, event.y)
                forwardedGesture = false
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (forwardedGesture || event.pointerCount != 1) return forwardedGesture
                val dx = event.x - downX
                val dy = event.y - downY
                if (HeavyPageSwipePolicy.isHorizontalSwipe(dx, dy, touchSlop) &&
                    !isOwnedByHorizontalControl(downTarget, dx)
                ) {
                    forwardedGesture = true
                    onSwipe(HeavyPageSwipePolicy.directionForDeltaX(dx))
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!forwardedGesture) resetGesture()
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!forwardedGesture) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            resetGesture()
        }
        return true
    }

    private fun findDeepestView(group: ViewGroup, x: Float, y: Float): View {
        for (index in group.childCount - 1 downTo 0) {
            val child = group.getChildAt(index)
            val childX = x + group.scrollX - child.left
            val childY = y + group.scrollY - child.top
            if (childX >= 0f && childY >= 0f && childX < child.width && childY < child.height) {
                return if (child is ViewGroup) findDeepestView(child, childX, childY) else child
            }
        }
        return group
    }

    private fun isOwnedByHorizontalControl(target: View?, dx: Float): Boolean {
        val scrollDirection = if (dx < 0f) 1 else -1
        var current = target
        while (current != null && current !== this) {
            if (current is EditText || current is SeekBar || current is RatingBar ||
                current is HorizontalScrollView || current is ViewPager2
            ) return true
            if (current is TextView && current.isTextSelectable) return true
            if (current is RecyclerView && current.layoutManager?.canScrollHorizontally() == true) return true
            if (current.isHorizontalScrollBarEnabled && current.canScrollHorizontally(scrollDirection)) return true
            current = current.parent as? View
        }
        return false
    }

    private fun resetGesture() {
        downTarget = null
        forwardedGesture = false
    }

    override fun onBackPressed(): Boolean =
        (contentView as? SidebarPageControllable)?.onBackPressed() == true

    override fun hasDismissibleTransientUi(): Boolean =
        (contentView as? SidebarPageControllable)?.hasDismissibleTransientUi() == true

    override fun dismissTransientUi() {
        (contentView as? SidebarPageControllable)?.dismissTransientUi()
    }

    override fun onEditClicked() {
        (contentView as? SidebarPageControllable)?.onEditClicked()
    }

    override fun onPageSelected() {
        (contentView as? SidebarPageControllable)?.onPageSelected()
    }

    override fun onPageUnselected() {
        (contentView as? SidebarPageControllable)?.onPageUnselected()
    }

    override fun onTrimMemory(level: Int) {
        (contentView as? SidebarPageControllable)?.onTrimMemory(level)
    }

    override fun onPageScrollStateChanged(state: Int) {
        (contentView as? SidebarPageControllable)?.onPageScrollStateChanged(state)
    }
}
