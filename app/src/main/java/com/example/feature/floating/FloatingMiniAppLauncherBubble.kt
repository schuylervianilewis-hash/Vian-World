package com.example.feature.floating

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.example.core.FloatingWindow
import com.example.core.FloatingWindowManager
import com.example.core.WindowBounds
import kotlin.math.abs

/**
 * Separates an intentional long-press drag from ordinary taps and incidental finger movement.
 * Movement beyond touch slop before the hold timeout cancels the gesture instead of moving or waking.
 */
internal class BubbleLongPressDragState(
    val longPressTimeoutMs: Long = 700L,
    private val touchSlopPx: Float
) {
    enum class Outcome { TAP, DRAG, CANCELLED }
    private var downTimeMs: Long = 0L
    var isPressed: Boolean = false
        private set
    var isDragging: Boolean = false
        private set
    var isCancelled: Boolean = false
        private set

    fun begin(nowMs: Long) {
        downTimeMs = nowMs
        isPressed = true
        isDragging = false
        isCancelled = false
    }

    fun enterDragMode(nowMs: Long): Boolean {
        if (!isPressed || isCancelled || nowMs - downTimeMs < longPressTimeoutMs) return false
        isDragging = true
        return true
    }

    fun onMove(dx: Float, dy: Float, nowMs: Long): Boolean {
        if (!isPressed || isCancelled) return false
        val heldMs = nowMs - downTimeMs
        // MotionEvent timestamps are authoritative: queued pre-timeout movement must not become
        // a drag merely because the main looper ran the delayed callback late.
        if (isDragging && heldMs < longPressTimeoutMs) {
            isDragging = false
            isCancelled = true
            return false
        }
        if (isDragging) return true
        if (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx) {
            if (heldMs >= longPressTimeoutMs) isDragging = true else isCancelled = true
        }
        return isDragging
    }

    fun finish(nowMs: Long): Outcome {
        val result = when {
            !isPressed || isCancelled -> Outcome.CANCELLED
            isDragging && nowMs - downTimeMs >= longPressTimeoutMs -> Outcome.DRAG
            else -> Outcome.TAP
        }
        reset()
        return result
    }

    fun cancel() = reset()

    private fun reset() {
        downTimeMs = 0L
        isPressed = false
        isDragging = false
        isCancelled = false
    }
}

/**
 * FloatingMiniAppLauncherBubble: A lightweight, persistent floating button/bubble in Main
 * representing a sleeping mini-app.
 *
 * Characteristics:
 * 1. Resident in Main: 0 MB memory footprint in :heavy while sleeping.
 * 2. Independent Coordinates: Dragging updates ONLY [MiniAppRecoverySnapshot.buttonPosition].
 *    It never overwrites or corrupts [MiniAppRecoverySnapshot.windowBounds].
 * 3. Tapping wakes the mini-app back to ACTIVE state and restores its exact window bounds.
 */
class FloatingMiniAppLauncherBubble(
    val instanceId: String,
    val appType: String,
    context: Context,
    initialX: Int,
    initialY: Int,
    private val accentColorHex: String? = null,
    private val onBubbleTapped: (String) -> Unit
) : FloatingWindow("bubble_$instanceId", context, TYPE_BUBBLE) {

    // Fixed 36dp dimensions matching the standalone Reader's folded icon specification
    private val bubbleSizePx = (36 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    internal val bubbleSizePxForTesting: Int get() = bubbleSizePx
    private val touchSlopPx = runCatching {
        ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    }.getOrDefault(8f * context.resources.displayMetrics.density)
    private val touchGesture = BubbleLongPressDragState(LONG_PRESS_DRAG_TIMEOUT_MS, touchSlopPx)
    private val longPressHandler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null
    private var touchSafeBounds: WindowBounds? = null

    init {
        layoutParams.flags =
            layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val clamped = clampBubblePosition(initialX, initialY, bubbleSizePx, resolveSafeDisplayBounds(context))
        setWindowBounds(WindowBounds(clamped.first, clamped.second, bubbleSizePx, bubbleSizePx))
    }

    private var bubbleContainerView: FrameLayout? = null
    private var foldedTimeView: TextView? = null
    private var pomodoroTimeObserver: ((PomodoroTimerSnapshot) -> Unit)? = null
    private var startRawX = 0f
    private var startRawY = 0f
    private var initialBoundsX = 0
    private var initialBoundsY = 0
    private var isDragging = false
    private var activeTouchInsideCircle = false

    internal var isCircularClipAppliedForTesting: Boolean = false
        private set
    internal var appliedElevationForTesting: Float = -1f
        private set
    internal var appliedOutlineShapeOvalForTesting: Boolean = false
        private set

    internal val bubbleOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val w = view.width.takeIf { it > 0 } ?: bubbleSizePx
            val h = view.height.takeIf { it > 0 } ?: bubbleSizePx
            val size = minOf(w, h)
            val left = (w - size) / 2
            val top = (h - size) / 2
            outline.setOval(left, top, left + size, top + size)
            appliedOutlineShapeOvalForTesting = true
        }
    }

    fun resolvedAccentColor(): Int {
        val clean = (accentColorHex?.trim()?.removePrefix("#") ?: "").let { hex ->
            if (hex.length == 6 && hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                hex
            } else if (hex.length == 8 && hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                return hex.toLong(16).toInt()
            } else {
                (if (appType == "translation") com.example.feature.language.LanguageMiniAppUiHelper.ACCENT_TRANSLATION_HEX else NotePersistenceCoordinator.DEFAULT_ACCENT_COLOR).removePrefix("#")
            }
        }
        return (0xFF000000L or clean.toLong(16)).toInt()
    }

    override fun onRegister(manager: FloatingWindowManager) {
        super.onRegister(manager)
        com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_ATTACH bounds=$bounds")
    }

    override fun getOrCreateContainerView(): FrameLayout {
        bubbleContainerView?.let { return it }
        val built = buildBubbleContainerView(context.applicationContext)
        attachLifecycleStateListener(built)
        bubbleContainerView = built
        return built
    }

    override fun createContentView(context: Context): View = getOrCreateContainerView()

    override fun getView(): View? = bubbleContainerView

    override fun onDestroy() {
        pomodoroTimeObserver?.let { observer -> PomodoroTimerRegistry.peek(instanceId)?.removeObserver(observer) }
        pomodoroTimeObserver = null
        foldedTimeView = null
        bubbleContainerView?.let { detachLifecycleStateListener(it) }
        bubbleContainerView?.removeAllViews()
        bubbleContainerView = null
        activeTouchInsideCircle = false
        isDragging = false
        cancelPendingLongPress()
        touchGesture.cancel()
        touchSafeBounds = null
        super.onDestroy()
    }

    internal fun isPointInsideCircle(
        x: Float,
        y: Float,
        viewWidth: Int = bubbleSizePx,
        viewHeight: Int = bubbleSizePx
    ): Boolean {
        val w = (if (viewWidth > 0) viewWidth else bubbleSizePx).toFloat()
        val h = (if (viewHeight > 0) viewHeight else bubbleSizePx).toFloat()
        if (w <= 0f || h <= 0f) return false
        val centerX = w / 2f
        val centerY = h / 2f
        val radius = minOf(w, h) / 2f
        val dx = x - centerX
        val dy = y - centerY
        return (dx * dx + dy * dy) <= (radius * radius)
    }

    internal fun shouldAcceptAndFocusOnTouch(
        actionMasked: Int,
        x: Float,
        y: Float,
        viewWidth: Int = bubbleSizePx,
        viewHeight: Int = bubbleSizePx
    ): Boolean {
        return when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val inside = isPointInsideCircle(x, y, viewWidth, viewHeight)
                activeTouchInsideCircle = inside
                if (inside && !isFocused) {
                    manager?.setFocus(windowId)
                    if (manager?.getTopVisibleWindow()?.windowId != windowId) {
                        manager?.bringToFront(windowId)
                    }
                }
                inside
            }

            MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_POINTER_UP -> activeTouchInsideCircle

            else -> false
        }
    }

    internal fun handleAcceptedTouchAction(
        actionMasked: Int,
        rawX: Float,
        rawY: Float,
        eventTimeMs: Long = SystemClock.uptimeMillis(),
        scheduleLongPress: Boolean = true
    ): Boolean {
        return when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelPendingLongPress()
                touchGesture.begin(eventTimeMs)
                startRawX = rawX
                startRawY = rawY
                initialBoundsX = bounds.x
                initialBoundsY = bounds.y
                touchSafeBounds = resolveSafeDisplayBounds(context)
                isDragging = false
                if (scheduleLongPress) {
                    val runnable = Runnable {
                        longPressRunnable = null
                        if (touchGesture.enterDragMode(SystemClock.uptimeMillis())) {
                            isDragging = true
                            bubbleContainerView?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_LONG_PRESS_DRAG_ARMED instance=$instanceId timeoutMs=$LONG_PRESS_DRAG_TIMEOUT_MS")
                        }
                    }
                    longPressRunnable = runnable
                    longPressHandler.postDelayed(runnable, LONG_PRESS_DRAG_TIMEOUT_MS)
                }
                true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!activeTouchInsideCircle) return false
                val dx = rawX - startRawX
                val dy = rawY - startRawY
                val dragActive = touchGesture.onMove(dx, dy, eventTimeMs)
                if (touchGesture.isCancelled) cancelPendingLongPress()
                if (dragActive) {
                    if (!isDragging) {
                        isDragging = true
                        cancelPendingLongPress()
                        bubbleContainerView?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_MOVE_START trigger=long_press bounds=$bounds")
                    }
                    val safeBounds = touchSafeBounds ?: resolveSafeDisplayBounds(context)
                    val newPosition = clampBubblePosition(initialBoundsX + dx.toInt(), initialBoundsY + dy.toInt(), bubbleSizePx, safeBounds)
                    applyBubblePosition(newPosition.first, newPosition.second, persist = false)
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                val wasInside = activeTouchInsideCircle
                activeTouchInsideCircle = false
                cancelPendingLongPress()
                if (!wasInside) {
                    touchGesture.cancel()
                    isDragging = false
                    touchSafeBounds = null
                    return false
                }
                when (touchGesture.finish(eventTimeMs)) {
                    BubbleLongPressDragState.Outcome.DRAG -> {
                        com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_MOVE_END bounds=$bounds")
                        persistCurrentButtonPosition()
                    }
                    BubbleLongPressDragState.Outcome.TAP -> {
                        com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_TAPPED instance=$instanceId")
                        onBubbleTapped(instanceId)
                    }
                    BubbleLongPressDragState.Outcome.CANCELLED -> {
                        com.example.core.LogKeeper.log(context, "FloatingMiniAppLauncherBubble", "LAUNCHER_TOUCH_CANCELLED instance=$instanceId")
                    }
                }
                isDragging = false
                touchSafeBounds = null
                true
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                val wasInside = activeTouchInsideCircle
                val wasDragging = touchGesture.isDragging && !touchGesture.isCancelled
                activeTouchInsideCircle = false
                cancelPendingLongPress()
                touchGesture.cancel()
                if (wasDragging) persistCurrentButtonPosition()
                isDragging = false
                touchSafeBounds = null
                wasInside
            }
            else -> false
        }
    }

    private fun cancelPendingLongPress() {
        longPressRunnable?.let(longPressHandler::removeCallbacks)
        longPressRunnable = null
    }

    private fun applyBubblePosition(x: Int, y: Int, persist: Boolean) {
        bounds.x = x
        bounds.y = y
        bounds.width = bubbleSizePx
        bounds.height = bubbleSizePx
        layoutParams.x = x
        layoutParams.y = y
        layoutParams.width = bubbleSizePx
        layoutParams.height = bubbleSizePx
        (manager ?: FloatingWindowManager.getInstance(context)).updateBounds(windowId, bounds)
        if (persist) DurableMiniAppStore.getInstance(context).updateButtonPosition(instanceId, x, y)
    }

    private fun persistCurrentButtonPosition() {
        val saved = DurableMiniAppStore.getInstance(context)
            .updateButtonPosition(instanceId, bounds.x, bounds.y)
        com.example.core.LogKeeper.log(
            context,
            "FloatingMiniAppLauncherBubble",
            "LAUNCHER_POSITION_CHANGED instance=$instanceId buttonPosition=(${bounds.x},${bounds.y}) saved=$saved"
        )
    }

    private fun clampCurrentPositionAndPersist() {
        val clamped = clampBubblePosition(bounds.x, bounds.y, bubbleSizePx, resolveSafeDisplayBounds(context))
        if (clamped.first != bounds.x || clamped.second != bounds.y) {
            applyBubblePosition(clamped.first, clamped.second, persist = true)
        }
    }

    internal fun dispatchTouchForTesting(
        actionMasked: Int,
        x: Float,
        y: Float,
        rawX: Float = x,
        rawY: Float = y,
        viewWidth: Int = bubbleSizePx,
        viewHeight: Int = bubbleSizePx,
        eventTimeMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        if (!shouldAcceptAndFocusOnTouch(actionMasked, x, y, viewWidth, viewHeight)) return false
        return handleAcceptedTouchAction(actionMasked, rawX, rawY, eventTimeMs, scheduleLongPress = false)
    }

    private fun buildBubbleContainerView(viewContext: Context): FrameLayout {
        val density = viewContext.resources.displayMetrics.density
        val strokeColor = resolvedAccentColor()
        val root = object : FrameLayout(viewContext) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                val accepted = shouldAcceptAndFocusOnTouch(
                    actionMasked = ev.actionMasked,
                    x = ev.x,
                    y = ev.y,
                    viewWidth = width,
                    viewHeight = height
                )
                if (!accepted) return false
                val handled = super.dispatchTouchEvent(ev)
                if (ev.actionMasked == MotionEvent.ACTION_UP ||
                    ev.actionMasked == MotionEvent.ACTION_CANCEL ||
                    ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN
                ) activeTouchInsideCircle = false
                return handled
            }

            override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)
                clampCurrentPositionAndPersist()
            }
        }.apply {
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#313244"))
                setStroke((2f * density).toInt().coerceAtLeast(1), strokeColor)
            }
            background = bg
            outlineProvider = bubbleOutlineProvider
            clipToOutline = true
            isCircularClipAppliedForTesting = true
            // Zero elevation avoids RenderNode drop-shadow clipping to a square box on the 36dp overlay surface.
            elevation = 0f
            appliedElevationForTesting = 0f
            stateListAnimator = null
            layoutParams = FrameLayout.LayoutParams(bubbleSizePx, bubbleSizePx)
        }

        if (appType == PomodoroMiniAppInstance.APP_TYPE) {
            // The folded Pomodoro surface intentionally contains only its remaining time.
            val timeView = TextView(viewContext).apply {
                text = PomodoroTimerRegistry.peek(instanceId)?.snapshot()?.timeText ?: "--:--"
                textSize = 8.5f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                scaleX = 0.92f
                contentDescription = "Folded Pomodoro remaining time"
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
            foldedTimeView = timeView
            val observer: (PomodoroTimerSnapshot) -> Unit = { snapshot ->
                timeView.text = snapshot.timeText
            }
            pomodoroTimeObserver = observer
            PomodoroTimerRegistry.peek(instanceId)?.addObserver(observer)
            root.addView(timeView)
        } else {
            // The folded Reader trigger intentionally uses a neutral book glyph;
            // normal Reader entries keep the full Literader launcher artwork.
            val readerBubble = appType == "reader" || appType == "ebook_reader"
            val iconRes = when (appType) {
                "reader", "ebook_reader" -> com.example.R.drawable.ic_reader_folded_book
                "floating_pwa" -> android.R.drawable.ic_menu_view
                "dictionary" -> android.R.drawable.ic_menu_sort_alphabetically
                "translation" -> android.R.drawable.ic_menu_compass
                "test_notes", "work_notes", "note" -> android.R.drawable.ic_menu_edit
                else -> android.R.drawable.ic_menu_edit
            }

            val iconView = android.widget.ImageView(viewContext).apply {
                setImageResource(iconRes)
                if (readerBubble) setColorFilter(Color.LTGRAY) else setColorFilter(Color.WHITE)
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                val iconPadding = (7 * density).toInt()
                setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
                contentDescription = "Folded $appType icon"
            }
            root.addView(iconView)
        }

        root.setOnTouchListener { _, event ->
            handleAcceptedTouchAction(
                actionMasked = event.actionMasked,
                rawX = event.rawX,
                rawY = event.rawY,
                eventTimeMs = event.eventTime
            )
        }

        return root
    }

    companion object {
        const val LONG_PRESS_DRAG_TIMEOUT_MS = 700L

        internal fun computeInitialButtonPosition(context: Context, launchOrigin: Pair<Int, Int>): Pair<Int, Int> {
            val size = (36f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            return computeInitialButtonPositionForTesting(launchOrigin.first, launchOrigin.second, size, resolveSafeDisplayBounds(context))
        }

        internal fun computeInitialButtonPositionForTesting(
            originX: Int,
            originY: Int,
            bubbleSizePx: Int,
            safeBounds: WindowBounds
        ): Pair<Int, Int> = clampBubblePosition(originX - bubbleSizePx / 2, originY - bubbleSizePx / 2, bubbleSizePx, safeBounds)

        internal fun clampBubblePosition(x: Int, y: Int, bubbleSizePx: Int, safeBounds: WindowBounds): Pair<Int, Int> {
            val maxX = (safeBounds.right - bubbleSizePx).coerceAtLeast(safeBounds.x)
            val maxY = (safeBounds.bottom - bubbleSizePx).coerceAtLeast(safeBounds.y)
            return x.coerceIn(safeBounds.x, maxX) to y.coerceIn(safeBounds.y, maxY)
        }

        private fun resolveSafeDisplayBounds(context: Context): WindowBounds {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
                runCatching {
                    val metrics = wm.currentWindowMetrics
                    val display = metrics.bounds
                    val insets = metrics.windowInsets
                    val visibleMask = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.tappableElement()
                    val stableMask = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                    val visible = insets.getInsets(visibleMask)
                    val stable = insets.getInsetsIgnoringVisibility(stableMask)
                    val gestures = insets.getInsets(WindowInsets.Type.mandatorySystemGestures())
                    val left = maxOf(visible.left, stable.left, gestures.left)
                    val top = maxOf(visible.top, stable.top, gestures.top)
                    val right = maxOf(visible.right, stable.right, gestures.right)
                    val bottom = maxOf(visible.bottom, stable.bottom, gestures.bottom)
                    val safeLeft = display.left + left
                    val safeTop = display.top + top
                    val safeRight = (display.right - right).coerceAtLeast(safeLeft + 1)
                    val safeBottom = (display.bottom - bottom).coerceAtLeast(safeTop + 1)
                    return WindowBounds(safeLeft, safeTop, safeRight - safeLeft, safeBottom - safeTop)
                }
            }
            if (wm != null) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val display = wm.defaultDisplay
                    if (display != null) {
                        val real = Point()
                        val appRect = Rect()
                        @Suppress("DEPRECATION")
                        display.getRealSize(real)
                        @Suppress("DEPRECATION")
                        display.getRectSize(appRect)
                        if (real.x > 0 && real.y > 0 && appRect.width() > 0 && appRect.height() > 0) {
                            return WindowBounds(appRect.left.coerceAtLeast(0), appRect.top.coerceAtLeast(0), appRect.width(), appRect.height())
                        }
                    }
                }
            }
            val dm = context.resources.displayMetrics
            val statusId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            val navId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            val status = if (statusId > 0) context.resources.getDimensionPixelSize(statusId) else (24f * dm.density).toInt()
            val nav = if (navId > 0) context.resources.getDimensionPixelSize(navId) else (48f * dm.density).toInt()
            val top = status.coerceIn(0, maxOf(0, dm.heightPixels - 1))
            return WindowBounds(0, top, dm.widthPixels.coerceAtLeast(1), (dm.heightPixels - top - nav).coerceAtLeast(1))
        }
    }
}
