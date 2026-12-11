package com.example.feature.floating

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Compact, fixed-window Pomodoro UI. The session is held separately so it survives folding,
 * while this view and its observers are released. Closing is handled by PomodoroTimerRegistry.
 */
class PomodoroMiniAppInstance(
    override val instanceId: String,
    override val appType: String = APP_TYPE,
    private val onSnapshotChanged: ((PomodoroTimerSnapshot) -> Unit)? = null
) : MiniAppInstance {
    override var lifecycleState: MiniAppLifecycleState = MiniAppLifecycleState.UNINITIALIZED
        private set

    private var session: PomodoroTimerSession? = null
    private var observer: ((PomodoroTimerSnapshot) -> Unit)? = null
    private var rootView: LinearLayout? = null

    override fun onCreate(savedSnapshot: MiniAppRecoverySnapshot?) {
        lifecycleState = MiniAppLifecycleState.CREATED
        // Deliberately ignore snapshots: Pomodoro time is in-memory only and never persisted.
        session = PomodoroTimerRegistry.getOrCreate(instanceId)
    }

    override fun onStart() {
        lifecycleState = MiniAppLifecycleState.STARTED
    }

    override fun onResume() {
        lifecycleState = MiniAppLifecycleState.RESUMED
    }

    override fun onPause() {
        // Hiding/folding must not pause the timer.
        lifecycleState = MiniAppLifecycleState.PAUSED
    }

    override fun onStop() {
        lifecycleState = MiniAppLifecycleState.STOPPED
    }

    fun snapshot(): PomodoroTimerSnapshot = session?.snapshot() ?: PomodoroTimerRegistry.getOrCreate(instanceId).snapshot()

    fun togglePauseResume() { session?.togglePauseResume() }

    fun startNextPhase() { session?.startNextPhase() }

    override fun onDestroy() {
        lifecycleState = MiniAppLifecycleState.DESTROYED
        observer?.let { session?.removeObserver(it) }
        observer = null
        rootView?.removeAllViews()
        rootView = null
        session = null
        // Do not clear the session here: this path is also used by folding.
    }

    override fun createContentView(context: Context): View {
        val activeSession = session ?: PomodoroTimerRegistry.getOrCreate(instanceId).also { session = it }
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(42))
            setBackgroundColor(Color.parseColor("#DFF5FF"))
            isClickable = false
            isFocusable = false
        }

        root.addView(TomatoNinjaMascotView(context), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(64)
        ))

        val phaseLabel = TextView(context).apply {
            text = "Focus"
            textSize = 11f
            setTextColor(Color.parseColor("#27536B"))
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        }
        root.addView(phaseLabel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val timeLabel = TextView(context).apply {
            text = "25:00"
            textSize = 30f
            includeFontPadding = false
            setTextColor(Color.parseColor("#12384F"))
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            setPadding(0, dp(1), 0, dp(3))
        }
        root.addView(timeLabel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val actionButton = Button(context).apply {
            text = "Start 5-minute rest"
            textSize = 11f
            isAllCaps = false
            minHeight = dp(32)
            minimumHeight = dp(32)
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#238BB5"))
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(10), 0, dp(10), 0)
            visibility = View.GONE
            setOnClickListener { activeSession.startNextPhase() }
        }
        root.addView(actionButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)
        ).apply {
            topMargin = dp(2)
        })

        val update: (PomodoroTimerSnapshot) -> Unit = { snapshot ->
            timeLabel.text = snapshot.timeText
            phaseLabel.text = when (snapshot.status) {
                PomodoroTimerStatus.RUNNING -> snapshot.phase.label
                PomodoroTimerStatus.PAUSED -> "${snapshot.phase.label} paused"
                PomodoroTimerStatus.AWAITING_ACK ->
                    if (snapshot.phase == PomodoroPhase.FOCUS) "Focus complete — rest when ready" else "Rest complete — focus when ready"
            }
            actionButton.text = if (snapshot.phase == PomodoroPhase.FOCUS) "Start 5-minute rest" else "Start focus"
            actionButton.visibility = if (snapshot.status == PomodoroTimerStatus.AWAITING_ACK) View.VISIBLE else View.GONE
            onSnapshotChanged?.invoke(snapshot)
        }
        observer = update
        activeSession.addObserver(update)
        rootView = root
        return root
    }

    companion object {
        const val APP_TYPE = "pomodoro"
    }
}

/** Small original canvas mascot: tomato head, green ninja mask, expressive eyes and tiny twig. */
private class TomatoNinjaMascotView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height * 0.55f
        val scale = (density * 0.78f).coerceAtMost(height / 150f).coerceAtLeast(density * 0.55f)
        val rx = 62f * scale
        val ry = 56f * scale

        // Tiny stem/twig detail, intentionally secondary to the tomato head.
        paint.color = Color.parseColor("#6B8F3D")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * scale
        paint.strokeCap = Paint.Cap.ROUND
        val twig = Path().apply {
            moveTo(cx - 3f * scale, cy - ry + 4f * scale)
            cubicTo(cx - 10f * scale, cy - ry - 8f * scale, cx + 3f * scale, cy - ry - 16f * scale, cx + 9f * scale, cy - ry - 19f * scale)
        }
        canvas.drawPath(twig, paint)
        paint.style = Paint.Style.FILL
        canvas.drawOval(
            RectF(cx + 5f * scale, cy - ry - 22f * scale, cx + 18f * scale, cy - ry - 13f * scale),
            paint
        )

        // Tomato head.
        paint.color = Color.parseColor("#F45B55")
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), paint)
        paint.color = Color.parseColor("#D94443")
        canvas.drawOval(RectF(cx - 18f * scale, cy - ry + 2f * scale, cx + 18f * scale, cy - ry + 15f * scale), paint)

        // Ninja mask and side tails.
        val maskY = cy - 5f * scale
        val mask = Path().apply {
            moveTo(cx - rx + 2f * scale, maskY - 13f * scale)
            lineTo(cx + rx - 2f * scale, maskY - 13f * scale)
            lineTo(cx + rx + 13f * scale, maskY - 3f * scale)
            lineTo(cx + rx - 4f * scale, maskY + 10f * scale)
            lineTo(cx - rx + 4f * scale, maskY + 10f * scale)
            lineTo(cx - rx - 13f * scale, maskY - 3f * scale)
            close()
        }
        paint.color = Color.parseColor("#25865F")
        canvas.drawPath(mask, paint)

        // Eyes.
        paint.color = Color.WHITE
        canvas.drawOval(RectF(cx - 35f * scale, maskY - 7f * scale, cx - 5f * scale, maskY + 13f * scale), paint)
        canvas.drawOval(RectF(cx + 5f * scale, maskY - 7f * scale, cx + 35f * scale, maskY + 13f * scale), paint)
        paint.color = Color.parseColor("#183D36")
        canvas.drawCircle(cx - 18f * scale, maskY + 3f * scale, 5f * scale, paint)
        canvas.drawCircle(cx + 18f * scale, maskY + 3f * scale, 5f * scale, paint)

        // Cheeks and smile.
        paint.color = Color.parseColor("#FF9A8E")
        canvas.drawCircle(cx - 39f * scale, cy + 22f * scale, 7f * scale, paint)
        canvas.drawCircle(cx + 39f * scale, cy + 22f * scale, 7f * scale, paint)
        paint.color = Color.parseColor("#7C292B")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f * scale
        canvas.drawArc(
            RectF(cx - 17f * scale, cy + 13f * scale, cx + 17f * scale, cy + 36f * scale),
            15f, 150f, false, paint
        )
        paint.style = Paint.Style.FILL
    }
}
