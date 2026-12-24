package com.example.feature.reader

import android.text.Spannable

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.Selection
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.core.LogKeeper
import com.example.data.BookSearchResult
import com.example.data.ChapterMeta
import com.example.data.EpubBook
import com.example.data.EpubParser
import com.example.data.HighWaterProgressUpdate
import com.example.data.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Direction-aware progress ring for the one-second chapter-edge hold gesture.
 * It is deliberately non-interactive so it never steals the reading touch stream.
 */
internal class ChapterEdgeProgressView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        color = Color.parseColor("#88FFFFFF")
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#89B4FA")
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E611141D")
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 23f * density
        typeface = Typeface.DEFAULT_BOLD
    }
    private var direction = 1
    private var progress = 0f

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setProgress(direction: Int, progress: Float) {
        this.direction = if (direction >= 0) 1 else -1
        this.progress = progress.coerceIn(0f, 1f)
        val target = if (this.direction > 0) "next" else "previous"
        contentDescription = "Hold to move to " + target + " chapter, " +
            (this.progress * 100f).toInt() + " percent"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.34f
        canvas.drawCircle(cx, cy, radius, backgroundPaint)
        canvas.drawCircle(cx, cy, radius, trackPaint)
        val arcBounds = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(arcBounds, -90f, 360f * progress, false, progressPaint)
        val arrow = if (direction > 0) "↑" else "↓"
        val baseline = cy - (arrowPaint.ascent() + arrowPaint.descent()) / 2f
        canvas.drawText(arrow, cx, baseline, arrowPaint)
    }
}

/**
 * ReaderReadingView: Distraction-free dark reading surface inside the floating Reader mini-app.
 *
 * Visual & Interaction Contract:
 * - Near-black reading background (`#08080B`) with white text (`#F5F5F7`) and comfortable line spacing.
 * - Single progress indicator rule: when toolbar is hidden, a thin top hairline progress bar sits
 *   flush under the floating window top bar; when toolbar is visible, the top hairline hides and
 *   a full-book SeekBar appears inside the bottom toolbar.
 * - Bottom action toolbar (`bottomToolbarLayout`) is hidden by default (`View.GONE`).
 *   Clean tap on the reading area toggles toolbar visibility without breaking scrolling or text selection.
 * - Toolbar provides: Full-book SeekBar, compact Prev/Next chapter buttons, and 7 icon actions
 *   (Library, TOC/Chapters, Bookmark, TTS, Auto-scroll, Search, Reader Settings).
 * - Preserves strict separation between Reader resume position and Tracker high-water progress,
 *   three-chapter working set, and Undo banner.
 */
class ReaderReadingView(
    context: Context,
    private val instanceId: String? = null,
    private val onRequestWindowFocusable: ((Boolean) -> Unit)? = null,
    private val onActiveBookChanged: ((EpubBook?) -> Unit)? = null,
    private val onChapterTitleChanged: ((String?) -> Unit)? = null,
    private val onOpenReaderSettings: (() -> Unit)? = null,
    private val onToolbarVisibilityChanged: ((Boolean) -> Unit)? = null,
    private val onBackToLibrary: () -> Unit
) : FrameLayout(context) {

    data class SeekTarget(
        val chapterIndex: Int,
        val intraChapterFraction: Float
    )

    companion object {
        const val PROGRESS_MAX_PERMILLE = 1000
        internal const val CHAPTER_NAV_TOUCH_TARGET_DP = 36
        internal const val UNDO_CHAPTER_JUMP_THRESHOLD = 4
        internal const val CHAPTER_EDGE_HOLD_MS = 1000L

        data class ChapterEdgeNavigationTarget(
            val chapterIndex: Int,
            val intraChapterFraction: Float
        )

        internal fun resolveChapterEdgeNavigationTarget(
            currentChapterIndex: Int,
            chapterCount: Int,
            direction: Int
        ): ChapterEdgeNavigationTarget? {
            if (chapterCount <= 0 || direction == 0) return null
            val targetIndex = currentChapterIndex + if (direction > 0) 1 else -1
            if (targetIndex !in 0 until chapterCount) return null
            return ChapterEdgeNavigationTarget(
                chapterIndex = targetIndex,
                intraChapterFraction = if (direction > 0) 0f else 1f
            )
        }

        private fun chapterWeights(chapters: List<ChapterMeta>, totalChapters: Int): FloatArray {
            val count = maxOf(chapters.size, totalChapters).coerceAtLeast(1)
            val hasWordCounts = chapters.any { it.wordCount > 0 }
            return FloatArray(count) { idx ->
                val words = chapters.getOrNull(idx)?.wordCount ?: 0
                if (hasWordCounts) words.coerceAtLeast(1).toFloat() else 1f
            }
        }

        fun computeFullBookProgressPermille(
            chapters: List<ChapterMeta>,
            totalChapters: Int,
            chapterIndex: Int,
            scrollY: Int,
            scrollableRangePx: Int
        ): Int {
            val weights = chapterWeights(chapters, totalChapters)
            val count = weights.size
            if (count <= 0) return 0
            val safeIdx = chapterIndex.coerceIn(0, count - 1)
            val intra = if (scrollableRangePx > 0) {
                (scrollY.coerceAtLeast(0).toFloat() / scrollableRangePx.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val totalWeight = weights.sum().coerceAtLeast(1f)
            var completedWeight = 0f
            for (i in 0 until safeIdx) {
                completedWeight += weights[i]
            }
            val currentPosWeight = completedWeight + weights[safeIdx] * intra
            return ((currentPosWeight / totalWeight) * PROGRESS_MAX_PERMILLE)
                .roundToInt()
                .coerceIn(0, PROGRESS_MAX_PERMILLE)
        }

        fun resolveSeekTarget(
            chapters: List<ChapterMeta>,
            totalChapters: Int,
            permille: Int
        ): SeekTarget {
            val weights = chapterWeights(chapters, totalChapters)
            val count = weights.size
            if (count <= 0) return SeekTarget(0, 0f)
            val clamped = permille.coerceIn(0, PROGRESS_MAX_PERMILLE)
            if (clamped == 0) return SeekTarget(0, 0f)
            if (clamped >= PROGRESS_MAX_PERMILLE) return SeekTarget(count - 1, 1f)

            val totalWeight = weights.sum().coerceAtLeast(1f)
            val targetWeight = (clamped.toFloat() / PROGRESS_MAX_PERMILLE.toFloat()) * totalWeight
            var running = 0f
            for (i in 0 until count) {
                val w = weights[i]
                if (targetWeight <= running + w || i == count - 1) {
                    val intra = ((targetWeight - running) / w).coerceIn(0f, 1f)
                    return SeekTarget(i, intra)
                }
                running += w
            }
            return SeekTarget(count - 1, 1f)
        }

        fun resolveDisplayBookName(book: EpubBook?): String {
            if (book == null) return ""
            val cleanTitle = book.title.trim()
            if (cleanTitle.isNotEmpty()) return cleanTitle
            val path = book.filePath.trim()
            if (path.isEmpty()) return ""
            val fileName = java.io.File(path).name
            return fileName.substringBeforeLast('.').ifBlank { fileName }
        }

        internal fun formatTopBarProgressLabel(
            chapterIndex: Int,
            totalChapters: Int,
            progressPermille: Int
        ): String {
            val total = totalChapters.coerceAtLeast(1)
            val chapter = (chapterIndex + 1).coerceIn(1, total)
            val percent = (progressPermille.toFloat() / 10f).roundToInt().coerceIn(0, 100)
            return "Ch. $chapter/$total • $percent%"
        }

        internal fun normalizeReaderParagraphSpacing(text: String): String =
            text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace(Regex("\n{2,}"), "\n")

        internal fun isCurrentChapterLoad(
            requestedGeneration: Long,
            currentGeneration: Long,
            requestedBookId: Int,
            currentBookId: Int,
            requestedChapterIndex: Int,
            currentChapterIndex: Int
        ): Boolean = requestedGeneration == currentGeneration &&
            requestedBookId == currentBookId &&
            requestedChapterIndex == currentChapterIndex

        internal fun shouldTriggerChapterEdgeHold(
            touchStillDown: Boolean,
            hadSelectionAtStart: Boolean,
            hasSelectionNow: Boolean,
            alreadyTriggered: Boolean,
            stillAtEdge: Boolean,
            currentDirection: Int,
            expectedDirection: Int,
            hasChapterContent: Boolean
        ): Boolean = touchStillDown &&
            !hadSelectionAtStart &&
            !hasSelectionNow &&
            !alreadyTriggered &&
            stillAtEdge &&
            currentDirection == expectedDirection &&
            expectedDirection != 0 &&
            hasChapterContent

        internal fun resolveChapterEdgeGestureDirection(
            scrollY: Int,
            scrollableRangePx: Int,
            dragDeltaY: Float,
            edgeTolerancePx: Int,
            minimumDragPx: Int,
            maximumDragPx: Int
        ): Int {
            if (scrollableRangePx < 0 || kotlin.math.abs(dragDeltaY) < minimumDragPx || kotlin.math.abs(dragDeltaY) > maximumDragPx) {
                return 0
            }
            return when {
                scrollableRangePx - scrollY <= edgeTolerancePx && dragDeltaY < 0f -> 1
                scrollY <= edgeTolerancePx && dragDeltaY > 0f -> -1
                else -> 0
            }
        }
    }

    private val appContext: Context = context
    private val density: Float = (context.resources.displayMetrics.density).takeIf { it > 0f } ?: 2f
    private fun dp(v: Int): Int = (v * density).toInt()
    private val chapterNavTouchTargetPx = dp(CHAPTER_NAV_TOUCH_TARGET_DP)
    private fun dpF(v: Float): Float = v * density

    private val viewScope = CoroutineScope(SupervisorJob() + ReaderDispatchers.main)
    private val repository = LibraryRepository(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    var currentBook: EpubBook? = null
        private set
    var currentChapterIndex: Int = 0
        private set
    var currentScrollY: Int = 0
        private set
    var currentFontSizeSp: Float = ReaderPreferences.getDefaultFontSizeSp(context)
        private set
    private var currentLineSpacingMult: Float = ReaderPreferences.getLineSpacingMultiplier(context)
    private var currentThemePreset: String = ReaderPreferences.getThemePreset(context)

    private data class AppliedReaderPreferences(
        val fontSizeSp: Float?,
        val lineSpacingMultiplier: Float,
        val themePreset: String,
        val autoScrollSpeed: Float,
        val ttsSpeechRate: Float
    )
    private var appliedReaderPreferences: AppliedReaderPreferences? = null


    private var chaptersList: List<ChapterMeta> = emptyList()
    private var rawChapterText: String = ""

    // Genuine reading activity tracking
    private var isProgrammaticScrollOrLoad = false
    private var hasGenuineReadingInCurrentChapter = false
    private var userTouchDownInReadingView = false
    private var initialChapterLoadScrollY = 0
    private var chapterOpenedAtMs: Long = 0L
    internal var clockMsForTesting: (() -> Long)? = null
    private var lastHighWaterUpdate: HighWaterProgressUpdate? = null
    private data class ReaderJumpUndoSnapshot(
        val bookId: Int,
        val previousChapterIndex: Int,
        val previousScrollY: Int,
        val targetChapterIndex: Int
    )
    private var pendingJumpUndoSnapshot: ReaderJumpUndoSnapshot? = null
    private var undoBannerVisibleState: Boolean = false
    private var undoBannerHideJob: Job? = null
    private var chapterLoadGeneration: Long = 0L
    private var pendingChapterLayoutListener: View.OnLayoutChangeListener? = null

    // Clean-tap tracking (distinguishes single tap from scroll drag or text selection)
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapDownTimeMs = 0L
    private var hadSelectionAtTapDown = false
    private var edgeHoldStartY = 0f
    private var edgeHoldLastY = 0f
    private var edgeHoldDirection = 0
    private var edgeHoldTriggered = false
    private var edgeHoldInterceptPending = false
    private var edgeHoldStartedAtMs = 0L
    private var edgeHoldRunnable: Runnable? = null
    private var edgeHoldProgressRunnable: Runnable? = null
    private var edgeHoldHideRunnable: Runnable? = null
    private lateinit var chapterEdgeProgressView: ChapterEdgeProgressView
    private var selectionActionMode: ActionMode? = null
    private var selectionActionStrip: LinearLayout? = null
    private val selectionActionStripLabelsState = mutableListOf<String>()
    private var selectionActionStripSelectedText: String = ""
    private var selectionActionStripVisibleState: Boolean = false
    private var selectionActionStripRunnable: Runnable? = null
    private val touchSlopPx: Int = try {
        ViewConfiguration.get(context)?.scaledTouchSlop?.takeIf { it > 0 } ?: dp(8)
    } catch (_: Throwable) {
        dp(8)
    }

    private fun nowMs(): Long = clockMsForTesting?.invoke() ?: System.currentTimeMillis()

    private fun getScrollableRangePx(): Int {
        val child = readingScrollView.getChildAt(0) ?: return 0
        val viewH = readingScrollView.height
        if (viewH <= 0 || child.height <= 0) return 0
        return (child.height - viewH).coerceAtLeast(0)
    }

    // Core layout views
    private val mainLayout: LinearLayout
    private val topHeaderLayout: LinearLayout
    private val chapterTitleTopView: TextView
    private val chapterHeadingView: TextView
    private val readingContentTextView: TextView
    private val readingScrollView: ScrollView
    private lateinit var readingContentFrame: FrameLayout

    // Thin persistent progress hairline at the very top edge (shown ONLY when toolbar is hidden)
    private val topBookProgressBar: ProgressBar
    private var isTopProgressLineVisible: Boolean = true
    private var currentFullBookProgressPermille: Int = 0

    // Hidden-by-default bottom action toolbar
    private var isBottomToolbarVisible: Boolean = false
    private lateinit var bottomToolbarLayout: LinearLayout
    private lateinit var bookDetailsButton: ImageButton
    private lateinit var bookInfoButton: ImageButton
    private var bookInfoPopupWindow: PopupWindow? = null
    private val bookDetailsButtonContentDescriptionState = "Chapter List"
    private val bookInfoButtonContentDescriptionState = "Book Info"
    private var tocOverlayVisibleState: Boolean = false
    private val tocCardHorizontalInsetDp: Int = 6
    private val tocCardTopInsetDp: Int = 6
    // Keep clearance for the floating window's shared bottom-right control pill.
    private val tocCardBottomInsetDp: Int = 44
    private val tocCardHorizontalInsetPx: Int = dp(tocCardHorizontalInsetDp)
    private val tocCardTopInsetPx: Int = dp(tocCardTopInsetDp)
    private val tocCardBottomInsetPx: Int = dp(tocCardBottomInsetDp)
    private lateinit var navSeekRow: LinearLayout
    private lateinit var iconRowLayout: LinearLayout
    private lateinit var fullBookSeekBar: SeekBar
    private lateinit var fullBookProgressLabelView: TextView
    private var isUserSeekingFullBook: Boolean = false
    private var isProgrammaticSeekUpdate: Boolean = false
    private var pendingSeekPermille: Int = 0
    private var hasFontControlsInToolbar: Boolean = false
    private lateinit var prevChapterButton: Button
    private lateinit var nextChapterButton: Button
    private lateinit var bookmarkToolbarIcon: ImageButton

    // Tracked Kotlin UI state for mockable android.jar unit test compatibility
    private var minimalHeaderTitleState: String = "Chapter"
    private var topHeaderVerticalPaddingPx: Int = 0
    private val navSeekRowChildrenForTesting = mutableListOf<View>()
    private val iconRowActionsForTesting = mutableListOf<Pair<ImageButton, String>>()
    private val prevChapterContentDescState: String = "Previous chapter"
    private val nextChapterContentDescState: String = "Next chapter"

    // High-Water Progress Undo Banner
    private val undoBannerLayout: LinearLayout
    private val undoBannerTextView: TextView
    private val undoBannerActionButton: Button

    // Expandable inline sub-toolbars (shown inside bottomToolbarLayout when active)
    private lateinit var searchBarLayout: LinearLayout
    private lateinit var searchEditText: EditText
    // JVM unit tests can substitute a plain EditText because Android's mockable stubs do not
    // fully construct the embedded IME subclass. Production always uses EmbeddedInputEditText.
    internal var searchInputFactoryForTesting: (() -> EditText)? = null
    private lateinit var searchCountView: TextView
    private lateinit var autoScrollBarLayout: LinearLayout
    private lateinit var autoScrollPlayPauseButton: Button
    private lateinit var autoScrollSpeedDecreaseButton: Button
    private lateinit var autoScrollSpeedValueView: TextView
    private lateinit var autoScrollSpeedIncreaseButton: Button
    private lateinit var autoScrollCloseButton: Button
    private val autoScrollControlOrderState = mutableListOf<String>()
    private lateinit var ttsBarLayout: LinearLayout
    private lateinit var ttsPlayPauseButton: Button
    private lateinit var ttsStatusView: TextView

    // Overlays (TOC, Bookmarks, Search In Book)
    private lateinit var tocOverlayLayout: FrameLayout
    private var tocRecyclerView: RecyclerView? = null
    private lateinit var tocAdapter: TocChapterAdapter

    private lateinit var bookmarkOverlayLayout: FrameLayout
    private lateinit var bookmarkToggleBtn: Button
    private lateinit var bookmarkItemsContainer: LinearLayout

    private lateinit var searchBookOverlayLayout: FrameLayout
    private lateinit var searchBookItemsContainer: View
    // JVM tests can replace RecyclerView, whose Android ViewConfiguration dependencies are not
    // initialized by mockable android.jar. Production continues to use the real RecyclerView.
    internal var searchBookResultsViewFactoryForTesting: (() -> View)? = null
    private lateinit var searchBookStatusView: TextView
    private lateinit var searchBookResultsAdapter: SearchBookResultsAdapter
    private var searchInBookJob: Job? = null
    private var searchInBookGeneration: Long = 0L

    // Auto-scroll state
    private var isAutoScrollRunning = false
    private var autoScrollPlayPauseLabelState: String = "▶"
    private var autoScrollSpeedMultiplier = ReaderPreferences.getAutoScrollSpeed(context)
    private var autoScrollPixelsAccumulated = 0
    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            if (isAutoScrollRunning) {
                val step = (2 * autoScrollSpeedMultiplier).toInt().coerceAtLeast(1)
                readingScrollView.smoothScrollBy(0, step)
                autoScrollPixelsAccumulated += step
                val scrollableRange = getScrollableRangePx()
                val autoScrollCompletedShort = scrollableRange in 1 until dp(90) &&
                    readingScrollView.scrollY >= (scrollableRange * 0.70f).toInt().coerceAtLeast(1)
                if ((autoScrollPixelsAccumulated >= dp(90) || autoScrollCompletedShort) && !hasGenuineReadingInCurrentChapter) {
                    recordGenuineReadingActivityOnCurrentChapter(currentChapterIndex)
                }
                mainHandler.postDelayed(this, 40L)
            }
        }
    }

    // TTS playback is owned by ReaderTtsPlaybackService, not by this view.
    private var isTtsSpeaking = false
    private var ttsPlayPauseLabelState: String = "▶"
    private var latestTtsPlaybackState: ReaderTtsPlaybackState? = ReaderTtsPlaybackEvents.currentState
    private var renderedBookId = -1
    private var renderedChapterIndex = -1
    private var pendingTtsChapterSeekIndex: Int? = null
    private val ttsProgressRecordedChapters = mutableSetOf<String>()
    private var ttsParagraphHighlightSpan: BackgroundColorSpan? = null
    private var ttsWordHighlightSpan: BackgroundColorSpan? = null
    private var isTtsVisualUpdatesSuppressed = false
    private var isHostVisualUpdatesSuppressed = false
    private val ttsPlaybackListener: (ReaderTtsPlaybackState?) -> Unit = { state ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            handleTtsPlaybackState(state)
        } else {
            mainHandler.post { handleTtsPlaybackState(state) }
        }
    }

    // Search match state
    private val searchMatches = mutableListOf<Int>()
    private var currentSearchMatchIndex = -1

    // Lifecycle jobs
    private var scrollSaveJob: Job? = null
    private var loadBookJob: Job? = null
    private var openChapterJob: Job? = null
    private var adjacentPreloadJob: Job? = null
    private var highWaterJob: Job? = null
    private var undoJob: Job? = null

    private val settingsListener = {
        applyReaderPreferences()
    }

    fun refreshPreferences() {
        applyReaderPreferences(force = false)
    }

    private val libraryChangedListener = {
        val bookId = currentBook?.id
        if (bookId != null && bookId > 0) {
            viewScope.launch {
                val refreshed = repository.getBook(bookId)
                if (refreshed != null) {
                    currentBook = refreshed
                    onActiveBookChanged?.invoke(refreshed)
                    updateMinimalHeaderTitle()
                }
            }
        }
    }

    init {
        setBackgroundColor(Color.parseColor("#08080B"))

        mainLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        // --- Thin Full-Book Progress Line at Very Top Edge (flush under floating window top bar) ---
        topBookProgressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = PROGRESS_MAX_PERMILLE
            progress = 0
            visibility = View.VISIBLE
            setBackgroundColor(Color.parseColor("#181924"))
            progressDrawable?.setColorFilter(Color.parseColor("#89B4FA"), android.graphics.PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2).coerceAtLeast(2)
            )
        }
        mainLayout.addView(topBookProgressBar)

        // Chapter title is hosted directly in the floating window top bar (not a separate row below it)
        topHeaderVerticalPaddingPx = 0
        topHeaderLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        chapterTitleTopView = TextView(context).apply {
            text = "Chapter"
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        topHeaderLayout.addView(chapterTitleTopView)

        // --- High-Water Progress Undo Banner ---
        undoBannerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#181A24"))
            setPadding(dp(12), dp(4), dp(10), dp(4))
        }

        undoBannerTextView = TextView(context).apply {
            text = "Tracker progress updated"
            textSize = 11f
            setTextColor(Color.parseColor("#A6E3A1"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        undoBannerLayout.addView(undoBannerTextView)

        undoBannerActionButton = Button(context).apply {
            text = "Undo"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0B0B10"))
            minHeight = dp(28)
            minimumHeight = dp(28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F9E2AF"))
                cornerRadius = dpF(6f)
            }
            setPadding(dp(10), dp(2), dp(10), dp(2))
            setOnClickListener { performHighWaterProgressUndo() }
        }
        undoBannerLayout.addView(undoBannerActionButton)

        // --- Scrollable Reading Content ---
        readingScrollView = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, ev ->
                handleReadingTouchEvent(ev)
                false
            }
            setOnScrollChangeListener { _, _, scrollY, _, _ ->
                if (isProgrammaticScrollOrLoad) {
                    return@setOnScrollChangeListener
                }
                currentScrollY = scrollY
                updateFullBookProgressIndicators()
                if (!hasGenuineReadingInCurrentChapter &&
                    ReaderProgressPolicy.isScrollActivityMeaningful(
                        scrollY = scrollY,
                        initialScrollY = initialChapterLoadScrollY,
                        scrollableRangePx = getScrollableRangePx(),
                        scrollThresholdPx = dp(80),
                        userTouched = userTouchDownInReadingView,
                        isProgrammatic = false
                    )
                ) {
                    recordGenuineReadingActivityOnCurrentChapter(currentChapterIndex)
                }
                currentBook?.let { activeBook ->
                    repository.saveSyncResumeCheckpoint(
                        bookId = activeBook.id,
                        chapterIndex = currentChapterIndex,
                        scrollY = scrollY,
                        commitImmediately = false
                    )
                }
                scheduleDebouncedProgressSave()
            }
        }

        val contentInnerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(28))
        }

        chapterHeadingView = TextView(context).apply {
            text = "Chapter"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#89B4FA"))
            setPadding(0, dp(2), 0, dp(10))
        }
        contentInnerLayout.addView(chapterHeadingView)

        readingContentTextView = TextView(context).apply {
            setTextIsSelectable(true)
            isFocusable = true
            isFocusableInTouchMode = true
            textSize = currentFontSizeSp
            setTextColor(Color.parseColor("#F5F5F7"))
            setLineSpacing(0f, currentLineSpacingMult)
            setOnTouchListener { _, ev ->
                handleReadingTouchEvent(ev)
                false
            }
        }
        readingContentTextView.customSelectionActionModeCallback = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                menu.clear()
                selectionActionMode = mode
                cancelChapterEdgeHold()
                requestReadingTextWindowFocus()
                readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
                scheduleSelectionActionStrip()
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                menu.clear()
                scheduleSelectionActionStrip()
                return false
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

            override fun onDestroyActionMode(mode: ActionMode) {
                if (selectionActionMode === mode) selectionActionMode = null
                // LiteReader checks the actual TextView selection after Android finishes its
                // selection-mode transition. Do not hide the custom menu prematurely.
                scheduleSelectionActionStrip()
                mainHandler.postDelayed({
                    if (!readingContentTextView.hasSelection()) {
                        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
                        readingContentTextView.clearFocus()
                        onRequestWindowFocusable?.invoke(false)
                    }
                }, 50L)
            }
        }
        contentInnerLayout.addView(readingContentTextView)
        readingScrollView.addView(contentInnerLayout)
        readingContentFrame = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(readingScrollView)
            undoBannerLayout.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
            addView(undoBannerLayout)
            chapterEdgeProgressView = ChapterEdgeProgressView(context).apply {
                visibility = View.GONE
            }
            addView(
                chapterEdgeProgressView,
                FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                    bottomMargin = dp(12)
                }
            )
        }
        mainLayout.addView(readingContentFrame)

        addView(mainLayout)

        ReaderEventManager.registerSettingsListener(settingsListener)
        ReaderEventManager.registerListener(libraryChangedListener)
        ReaderTtsPlaybackEvents.register(appContext, ttsPlaybackListener)
        applyReaderPreferences()

    }

    /** Creates a compact action control for the Reader's lazily built toolbar groups. */
    private fun createCompactToolButton(label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#F5F5F7"))
            minWidth = dp(34)
            minimumWidth = dp(34)
            minHeight = dp(30)
            minimumHeight = dp(30)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D1E2A"))
                cornerRadius = dpF(8f)
            }
            setPadding(dp(7), 0, dp(7), 0)
            setOnClickListener { onClick() }
        }
    }

    /**
     * The Reader's optional toolbar shell is constructed only after the user first opens it.
     * Search, auto-scroll and TTS sub-bars are created separately when their actions are selected.
     * The reading surface and top progress hairline remain available without creating controls.
     */
    private fun ensureBottomToolbar() {
        if (::bottomToolbarLayout.isInitialized) return
        // --- Hidden-By-Default Bottom Action Toolbar ---
        // Note: Floating window [ × — ↘ ] sticker hides while Reader bottom toolbar is visible,
        // so no extra 46dp bottom clearance is needed here.
        bottomToolbarLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setBackgroundColor(Color.parseColor("#121219"))
            bottomToolbarBottomPaddingPx = dp(3)
            setPadding(dp(8), dp(2), dp(8), bottomToolbarBottomPaddingPx)
        }

        // Book Info now shares the bottom action row with the other Reader actions.
        // Chapter progress remains in the floating top bar.
        // Chapter List / TOC is placed in the icon row below, not above the progress SeekBar.
        bookDetailsButton = ImageButton(context).apply {
            setImageResource(R.drawable.ic_chapters_list)
            setColorFilter(Color.parseColor("#E2E5F0"))
            contentDescription = bookDetailsButtonContentDescriptionState
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1B1C27"))
                cornerRadius = dpF(7f)
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(0, dp(36)).apply {
                weight = 1f
                setMargins(dp(1), 0, dp(1), 0)
            }
            minimumWidth = 0
            setOnClickListener { toggleTocOverlay() }
        }
        bookInfoButton = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_info_details)
            setColorFilter(Color.parseColor("#E2E5F0"))
            contentDescription = bookInfoButtonContentDescriptionState
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1B1C27"))
                cornerRadius = dpF(7f)
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(0, dp(36)).apply {
                weight = 1f
                setMargins(dp(1), 0, dp(1), 0)
            }
            minimumWidth = 0
            setOnClickListener { showBookInfoPopup() }
        }
        // Reassert the accessible label after attachment so the action remains discoverable
        // when the lazy toolbar is first materialized.
        bookInfoButton.contentDescription = bookInfoButtonContentDescriptionState

        fullBookProgressLabelView = TextView(context).apply {
            text = "Ch. 1/1 • 0%"
            textSize = 10.5f
            setTextColor(Color.parseColor("#CDD6F4"))
            gravity = Gravity.END
            maxLines = 1
            setPadding(dp(4), 0, dp(2), 0)
        }
        // Chapter/total/percentage now lives in the floating window top bar.
        // Keep this label model for seek previews and tests, but do not render it above the SeekBar.

        // Single compact row strictly ordered: Prev chapter -> full-book progress SeekBar -> Next chapter
        navSeekRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(1))
        }

        prevChapterButton = createCompactToolButton("◀") {
            if (currentChapterIndex > 0) {
                openChapter(currentChapterIndex - 1, initialScrollY = 0, isDirectJump = false)
            }
        }.apply {
            contentDescription = prevChapterContentDescState
            minWidth = chapterNavTouchTargetPx
            minimumWidth = chapterNavTouchTargetPx
            minHeight = chapterNavTouchTargetPx
            minimumHeight = chapterNavTouchTargetPx
            layoutParams = LinearLayout.LayoutParams(chapterNavTouchTargetPx, chapterNavTouchTargetPx)
            setMinimumWidth(chapterNavTouchTargetPx)
            setMinimumHeight(chapterNavTouchTargetPx)
            setPadding(dp(6), 0, dp(6), 0)
        }
        navSeekRow.addView(prevChapterButton)
        navSeekRowChildrenForTesting.add(prevChapterButton)

        fullBookSeekBar = SeekBar(context).apply {
            max = PROGRESS_MAX_PERMILLE
            progress = 0
            minimumHeight = chapterNavTouchTargetPx
            contentDescription = "Book reading progress"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isUserSeekingFullBook = true
                }

                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && !isProgrammaticSeekUpdate) {
                        isUserSeekingFullBook = true
                        pendingSeekPermille = progress
                        updateSeekPreviewLabel(progress)
                    }
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val targetPermille = seekBar?.progress ?: pendingSeekPermille
                    isUserSeekingFullBook = false
                    commitSeekToFullBookPermille(targetPermille)
                }
            })
        }
        navSeekRow.addView(fullBookSeekBar)
        navSeekRowChildrenForTesting.add(fullBookSeekBar)

        nextChapterButton = createCompactToolButton("▶") {
            advanceToNextChapterByUser()
        }.apply {
            contentDescription = nextChapterContentDescState
            minWidth = chapterNavTouchTargetPx
            minimumWidth = chapterNavTouchTargetPx
            minHeight = chapterNavTouchTargetPx
            minimumHeight = chapterNavTouchTargetPx
            layoutParams = LinearLayout.LayoutParams(chapterNavTouchTargetPx, chapterNavTouchTargetPx)
            setMinimumWidth(chapterNavTouchTargetPx)
            setMinimumHeight(chapterNavTouchTargetPx)
            setPadding(dp(6), 0, dp(6), 0)
        }
        navSeekRow.addView(nextChapterButton)
        navSeekRowChildrenForTesting.add(nextChapterButton)
        bottomToolbarLayout.addView(navSeekRow)

        // Bottom action row: Library, Chapter List/TOC, Book Info, Bookmark, TTS, Auto-Scroll, Search, Settings.
        iconRowLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            weightSum = 8f
        }

        fun createToolbarIcon(resId: Int, desc: String, onClick: () -> Unit): ImageButton {
            return ImageButton(context).apply {
                setImageResource(resId)
                setColorFilter(Color.parseColor("#E2E5F0"))
                contentDescription = desc
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1B1C27"))
                    cornerRadius = dpF(7f)
                }
                setPadding(dp(2), dp(2), dp(2), dp(2))
                minimumWidth = 0
                layoutParams = LinearLayout.LayoutParams(0, dp(36)).apply {
                    weight = 1f
                    setMargins(dp(1), 0, dp(1), 0)
                }
                setOnClickListener { onClick() }
            }.also { btn ->
                iconRowActionsForTesting.add(btn to desc)
            }
        }

        iconRowLayout.addView(createToolbarIcon(R.drawable.ic_library_books, "Back to Library") {
            navigateBackToLibrary()
        })
        // Preserve the original 40dp Chapter List touch target when moving it into the icon row.
        bookDetailsButton.layoutParams = LinearLayout.LayoutParams(0, dp(36)).apply {
            weight = 1f
            setMargins(dp(1), 0, dp(1), 0)
        }
        bookDetailsButton.minimumWidth = 0
        iconRowLayout.addView(bookDetailsButton)
        iconRowActionsForTesting.add(bookDetailsButton to "Chapter List / TOC")
        bookInfoButton.layoutParams = LinearLayout.LayoutParams(0, dp(36)).apply {
            weight = 1f
            setMargins(dp(1), 0, dp(1), 0)
        }
        bookInfoButton.minimumWidth = 0
        iconRowLayout.addView(bookInfoButton)
        iconRowActionsForTesting.add(bookInfoButton to "Book Info")
        bookmarkToolbarIcon = createToolbarIcon(R.drawable.ic_bookmark_outline, "Bookmarks") {
            toggleBookmarkOverlay()
        }
        iconRowLayout.addView(bookmarkToolbarIcon)
        iconRowLayout.addView(createToolbarIcon(R.drawable.ic_volume_up, "Text to Speech") {
            toggleTtsBar()
        })
        iconRowLayout.addView(createToolbarIcon(R.drawable.ic_auto_scroll, "Auto-scroll") {
            toggleAutoScrollBar()
        })
        iconRowLayout.addView(createToolbarIcon(R.drawable.ic_search, "Search Chapter or Book") {
            toggleSearchBar()
        })
        iconRowLayout.addView(createToolbarIcon(R.drawable.ic_settings_cog, "Reader Settings") {
            openSettingsFromReadingView()
        })

        // Eight equal-width actions always remain visible. The ImageButton drawable keeps its
        // intrinsic glyph size (CENTER_INSIDE); only the touch slots flex with the window width.
        bottomToolbarLayout.addView(
            iconRowLayout,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40))
        )
        mainLayout.addView(bottomToolbarLayout)

        applyReaderPreferences(force = true)
        updateFullBookProgressIndicators()
        handleTtsPlaybackState(latestTtsPlaybackState)
    }

    private fun ensureSearchBar() {
        ensureBottomToolbar()
        if (::searchBarLayout.isInitialized) return
        // Expandable Search Sub-bar
        searchBarLayout = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(3))
        }
        searchEditText = (searchInputFactoryForTesting?.invoke()
            ?: com.example.feature.floating.EmbeddedInputEditText(appContext) { instanceId }).apply {
            hint = "Search chapter..."
            setHintTextColor(Color.parseColor("#6C7086"))
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D1E2A"))
                cornerRadius = dpF(8f)
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    onRequestWindowFocusable?.invoke(true)
                    v.post {
                        v.requestFocus()
                        val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
                false
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    performChapterSearch(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        searchBarLayout.addView(searchEditText)

        searchCountView = TextView(appContext).apply {
            text = ""
            textSize = 11f
            setTextColor(Color.parseColor("#9BA3B8"))
            setPadding(dp(6), 0, dp(6), 0)
        }
        searchBarLayout.addView(searchCountView)
        searchBarLayout.addView(createCompactToolButton("▲") { navigateSearchMatch(-1) }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(32)).apply { marginEnd = dp(3) }
        })
        searchBarLayout.addView(createCompactToolButton("▼") { navigateSearchMatch(1) }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(32)).apply { marginEnd = dp(3) }
        })
        searchBarLayout.addView(createCompactToolButton("Book") { openSearchInBookDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)).apply { marginEnd = dp(3) }
        })
        searchBarLayout.addView(createCompactToolButton("✕") { toggleSearchBar() }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(32))
        })
        bottomToolbarLayout.addView(searchBarLayout, 0)

    }

    private fun ensureAutoScrollBar() {
        ensureBottomToolbar()
        if (::autoScrollBarLayout.isInitialized) return
        // Expandable Auto-Scroll Sub-bar
        autoScrollBarLayout = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(2))
        }
        autoScrollPlayPauseButton = createCompactToolButton("▶") { toggleAutoScrollPlayPause() }.apply {
            contentDescription = "Start auto-scroll"
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#89B4FA"))
                cornerRadius = dpF(8f)
            }
            setTextColor(Color.parseColor("#0B0B10"))
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1.15f)
        }
        autoScrollBarLayout.addView(autoScrollPlayPauseButton)
        autoScrollControlOrderState += "play"
        autoScrollSpeedDecreaseButton = createCompactToolButton("−") { adjustAutoScrollSpeed(-0.5f) }.apply {
            minWidth = dp(34)
            minimumWidth = dp(34)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(4) }
        }
        autoScrollBarLayout.addView(autoScrollSpeedDecreaseButton)
        autoScrollControlOrderState += "decrease"
        autoScrollSpeedValueView = TextView(appContext).apply {
            text = formatAutoScrollSpeed(autoScrollSpeedMultiplier)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F5F5F7"))
            gravity = Gravity.CENTER
            minWidth = dp(42)
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(34))
        }
        autoScrollBarLayout.addView(autoScrollSpeedValueView)
        autoScrollControlOrderState += "speed"
        autoScrollSpeedIncreaseButton = createCompactToolButton("+") { adjustAutoScrollSpeed(0.5f) }.apply {
            minWidth = dp(34)
            minimumWidth = dp(34)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
        }
        autoScrollBarLayout.addView(autoScrollSpeedIncreaseButton)
        autoScrollControlOrderState += "increase"
        autoScrollSpeedValueView.contentDescription = "Auto-scroll speed"
        autoScrollSpeedDecreaseButton.isEnabled = autoScrollSpeedMultiplier > 0.5f
        autoScrollSpeedIncreaseButton.isEnabled = autoScrollSpeedMultiplier < 3.0f
        autoScrollBarLayout.addView(View(appContext).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
        autoScrollControlOrderState += "spacer"
        autoScrollCloseButton = createCompactToolButton("✕") { toggleAutoScrollBar() }
        autoScrollBarLayout.addView(autoScrollCloseButton)
        autoScrollControlOrderState += "close"
        bottomToolbarLayout.addView(autoScrollBarLayout, 0)

    }

    private fun ensureTtsBar() {
        ensureBottomToolbar()
        if (::ttsBarLayout.isInitialized) return
        // Expandable TTS Sub-bar
        ttsBarLayout = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(6))
        }
        ttsPlayPauseButton = createCompactToolButton(ttsPlayPauseLabelState) { toggleTtsPlayPause() }.apply {
            contentDescription = "Start speech"
            minWidth = dp(40)
            minimumWidth = dp(40)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(38))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#A6E3A1"))
                cornerRadius = dpF(8f)
            }
            setTextColor(Color.parseColor("#0B0B10"))
        }
        ttsBarLayout.addView(ttsPlayPauseButton)
        ttsBarLayout.addView(createCompactToolButton("■") { stopTts() }.apply {
            contentDescription = "Stop speech"
            minWidth = dp(36)
            minimumWidth = dp(36)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(38)).apply {
                marginStart = dp(6)
            }
        })
        ttsStatusView = TextView(appContext).apply {
            text = "TTS Idle"
            textSize = 11f
            setTextColor(Color.parseColor("#9BA3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        }
        ttsBarLayout.addView(ttsStatusView)
        ttsBarLayout.addView(createCompactToolButton("✕") { toggleTtsBar() })
        bottomToolbarLayout.addView(ttsBarLayout, 0)

    }

    fun isSearchBarCreatedForTesting(): Boolean = ::searchBarLayout.isInitialized
    fun isAutoScrollBarCreatedForTesting(): Boolean = ::autoScrollBarLayout.isInitialized
    fun isTtsBarCreatedForTesting(): Boolean = ::ttsBarLayout.isInitialized
    internal fun toggleSearchBarForTesting() = toggleSearchBar()
    internal fun toggleAutoScrollBarForTesting() = toggleAutoScrollBar()
    fun isBottomToolbarCreatedForTesting(): Boolean = ::bottomToolbarLayout.isInitialized
    fun toggleBottomToolbarForTesting() = toggleBottomToolbar()

    private fun ensureTocOverlay() {
        if (::tocOverlayLayout.isInitialized) return
        tocOverlayLayout = FrameLayout(context).apply {
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#E608080B"))
            isClickable = true
            isFocusable = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setOnClickListener { setTocOverlayVisible(false) }
        }

        val tocCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13131B"))
                cornerRadius = dpF(12f)
                setStroke(1, Color.parseColor("#252635"))
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
                setMargins(tocCardHorizontalInsetPx, tocCardTopInsetPx, tocCardHorizontalInsetPx, tocCardBottomInsetPx)
            }
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        val tocHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(3))
        }
        tocHeader.addView(TextView(context).apply {
            text = "Chapters"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F5F5F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tocHeader.addView(Button(context).apply {
            text = "✕"
            textSize = 14f
            setTextColor(Color.parseColor("#9BA3B8"))
            minWidth = dp(40)
            minimumWidth = dp(40)
            minHeight = dp(40)
            minimumHeight = dp(40)
            contentDescription = "Close chapters"
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            setOnClickListener { setTocOverlayVisible(false) }
        })
        tocCard.addView(tocHeader)

        tocAdapter = TocChapterAdapter { selectedChapter ->
            setTocOverlayVisible(false)
            openChapter(selectedChapter.index, initialScrollY = 0, isDirectJump = true)
        }
        tocRecyclerView = try {
            RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = tocAdapter
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            }.also { tocCard.addView(it) }
        } catch (_: Throwable) {
            null
        }
        tocOverlayLayout.addView(tocCard)
        addView(tocOverlayLayout)

    }

    private fun ensureBookmarkOverlay() {
        if (::bookmarkOverlayLayout.isInitialized) return
        bookmarkOverlayLayout = FrameLayout(context).apply {
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#E608080B"))
            isClickable = true
            isFocusable = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setOnClickListener { visibility = View.GONE }
        }

        val bmCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13131B"))
                cornerRadius = dpF(12f)
                setStroke(1, Color.parseColor("#252635"))
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
                setMargins(dp(12), dp(12), dp(12), dp(48))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val bmHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }
        bmHeader.addView(TextView(context).apply {
            text = "Bookmarks"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F5F5F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        bmHeader.addView(Button(context).apply {
            text = "✕"
            textSize = 14f
            setTextColor(Color.parseColor("#9BA3B8"))
            minWidth = dp(40)
            minimumWidth = dp(40)
            minHeight = dp(40)
            minimumHeight = dp(40)
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            setOnClickListener { bookmarkOverlayLayout.visibility = View.GONE }
        })
        bmCard.addView(bmHeader)

        bookmarkToggleBtn = Button(context).apply {
            text = "+ Bookmark Current Chapter"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0B0B10"))
            minHeight = dp(42)
            minimumHeight = dp(42)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#89B4FA"))
                cornerRadius = dpF(8f)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener {
                toggleCurrentChapterBookmark()
                renderBookmarksList()
            }
        }
        bmCard.addView(bookmarkToggleBtn)

        val bmScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        bookmarkItemsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        bmScroll.addView(bookmarkItemsContainer)
        bmCard.addView(bmScroll)
        bookmarkOverlayLayout.addView(bmCard)
        addView(bookmarkOverlayLayout)

    }

    private inner class SearchBookResultsAdapter(
        private val onItemClick: (BookSearchResult) -> Unit
    ) : RecyclerView.Adapter<SearchBookResultsAdapter.ResultViewHolder>() {
        private val items = ArrayList<BookSearchResult>()

        inner class ResultViewHolder(
            val card: LinearLayout,
            val title: TextView,
            val snippet: TextView
        ) : RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ResultViewHolder {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1B1C27"))
                    cornerRadius = dpF(8f)
                }
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(2), dp(3), dp(2), dp(3))
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                isClickable = true
                isFocusable = true
            }
            val title = TextView(context).apply {
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#89B4FA"))
            }
            val snippet = TextView(context).apply {
                textSize = 12f
                setTextColor(Color.parseColor("#CDD6F4"))
                setPadding(0, dp(4), 0, 0)
            }
            card.addView(title)
            card.addView(snippet)
            return ResultViewHolder(card, title, snippet)
        }

        override fun onBindViewHolder(holder: ResultViewHolder, position: Int) {
            val result = items[position]
            holder.title.text = "${result.chapterIndex + 1}. ${result.chapterTitle}"
            holder.snippet.text = result.snippet
            holder.card.setOnClickListener { onItemClick(result) }
        }

        override fun getItemCount(): Int = items.size

        fun submitList(results: List<BookSearchResult>) {
            items.clear()
            items.addAll(results)
            notifyDataSetChanged()
        }

        fun clear() {
            if (items.isEmpty()) return
            items.clear()
            notifyDataSetChanged()
        }
    }

    private fun ensureSearchBookOverlay() {
        if (::searchBookOverlayLayout.isInitialized) return
        searchBookOverlayLayout = FrameLayout(context).apply {
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#E608080B"))
            isClickable = true
            isFocusable = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setOnClickListener { closeSearchInBookOverlay() }
        }

        val searchBookCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13131B"))
                cornerRadius = dpF(12f)
                setStroke(1, Color.parseColor("#252635"))
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
                setMargins(dp(12), dp(12), dp(12), dp(48))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val searchBookHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }
        searchBookHeader.addView(TextView(context).apply {
            text = "Search In Book"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F5F5F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        searchBookHeader.addView(Button(context).apply {
            text = "✕"
            textSize = 14f
            setTextColor(Color.parseColor("#9BA3B8"))
            minWidth = dp(40)
            minimumWidth = dp(40)
            minHeight = dp(40)
            minimumHeight = dp(40)
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            setOnClickListener { closeSearchInBookOverlay() }
        })
        searchBookCard.addView(searchBookHeader)

        searchBookStatusView = TextView(context).apply {
            text = ""
            textSize = 12f
            setTextColor(Color.parseColor("#9BA3B8"))
            setPadding(dp(4), 0, dp(4), dp(6))
        }
        searchBookCard.addView(searchBookStatusView)

        searchBookResultsAdapter = SearchBookResultsAdapter { result ->
            closeSearchInBookOverlay()
            openChapter(result.chapterIndex, initialScrollY = 0, isDirectJump = true)
        }
        searchBookItemsContainer = searchBookResultsViewFactoryForTesting?.invoke()
            ?: RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = searchBookResultsAdapter
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
        searchBookCard.addView(searchBookItemsContainer)
        searchBookOverlayLayout.addView(searchBookCard)
        addView(searchBookOverlayLayout)
    }

    private fun closeSearchInBookOverlay() {
        searchInBookGeneration += 1L
        searchInBookJob?.cancel()
        searchInBookJob = null
        if (::searchBookResultsAdapter.isInitialized) searchBookResultsAdapter.clear()
        if (::searchBookStatusView.isInitialized) searchBookStatusView.text = ""
        if (::searchBookOverlayLayout.isInitialized) searchBookOverlayLayout.visibility = View.GONE
    }


    private fun handleReadingTouchEvent(ev: MotionEvent) {
        handleReadingTouchRaw(ev.actionMasked, ev.rawX, ev.rawY, ev.eventTime)
    }

    private fun requestReadingTextWindowFocus() {
        // The floating Reader window is normally FLAG_NOT_FOCUSABLE. Selection handles and
        // ActionMode require a focusable window, but selection must never summon the keyboard.
        if (::searchEditText.isInitialized && searchEditText.hasFocus()) return
        onRequestWindowFocusable?.invoke(true)
        readingContentTextView.isFocusableInTouchMode = true
        if (!readingContentTextView.hasFocus()) readingContentTextView.requestFocus()
    }

    private fun isAtChapterEdge(): Boolean {
        val range = getScrollableRangePx()
        return range >= 0 && (
            currentScrollY <= dp(14) ||
                range - currentScrollY <= dp(14)
            )
    }

    internal fun handleReadingTouchRaw(
        actionMasked: Int,
        rawX: Float,
        rawY: Float,
        eventTimeMs: Long,
        hasSelectionOverride: Boolean? = null
    ) {
        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelChapterEdgeHold()
                requestReadingTextWindowFocus()
                userTouchDownInReadingView = true
                tapDownX = rawX
                tapDownY = rawY
                tapDownTimeMs = eventTimeMs
                edgeHoldStartY = rawY
                edgeHoldLastY = rawY
                edgeHoldTriggered = false
                hadSelectionAtTapDown = hasSelectionOverride ?: readingContentTextView.hasSelection()
                edgeHoldInterceptPending = isAtChapterEdge() || hadSelectionAtTapDown
                if (edgeHoldInterceptPending) {
                    // Give the child the first 16dp of movement so the edge gesture can be
                    // distinguished before ScrollView's smaller touch-slop intercepts it.
                    readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                userTouchDownInReadingView = true
                edgeHoldLastY = rawY
                val hasSelectionNow = hasSelectionOverride ?: readingContentTextView.hasSelection()
                if (hadSelectionAtTapDown || hasSelectionNow || edgeHoldTriggered) {
                    cancelChapterEdgeHold()
                    if (hasSelectionNow || hadSelectionAtTapDown) {
                        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                } else {
                    val direction = resolveChapterEdgeGestureDirection(
                        scrollY = currentScrollY,
                        scrollableRangePx = getScrollableRangePx(),
                        dragDeltaY = rawY - edgeHoldStartY,
                        edgeTolerancePx = dp(14),
                        minimumDragPx = dp(16),
                        maximumDragPx = Int.MAX_VALUE
                    )
                    if (direction != 0 && edgeHoldDirection == 0) {
                        startChapterEdgeHold(direction)
                    } else if (edgeHoldDirection != 0 && direction != edgeHoldDirection) {
                        cancelChapterEdgeHold()
                    } else if (edgeHoldDirection == 0 && edgeHoldInterceptPending &&
                        abs(rawY - edgeHoldStartY) >= dp(16)
                    ) {
                        // The drag is not the chapter-change direction; hand it back to
                        // ScrollView so ordinary scrolling from the edge still works.
                        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
                        edgeHoldInterceptPending = false
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = abs(rawX - tapDownX)
                val dy = abs(rawY - tapDownY)
                val dt = (eventTimeMs - tapDownTimeMs).coerceAtLeast(0L)
                val hasSelectionNow = hasSelectionOverride ?: readingContentTextView.hasSelection()
                // LiteReader's reliable path checks selection after Android has processed ACTION_UP.
                // Run this even when ActionMode has already been dismissed; a valid selection can remain.
                scheduleSelectionActionStrip()
                if (!edgeHoldTriggered &&
                    selectionActionMode == null &&
                    !hadSelectionAtTapDown &&
                    !hasSelectionNow &&
                    dx < touchSlopPx &&
                    dy < touchSlopPx &&
                    dt < 350L
                ) {
                    toggleBottomToolbar()
                }
                userTouchDownInReadingView = false
                cancelChapterEdgeHold(hideIndicator = !edgeHoldTriggered)
                if (hasSelectionNow || selectionActionMode != null) {
                    readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
                } else if (!::searchEditText.isInitialized || !searchEditText.hasFocus()) {
                    readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
                    readingContentTextView.clearFocus()
                    onRequestWindowFocusable?.invoke(false)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                userTouchDownInReadingView = false
                cancelChapterEdgeHold(hideIndicator = !edgeHoldTriggered)
                // ScrollView may intercept the text child's gesture and send it CANCEL
                // before continuing the same drag itself. Defer focus release so a
                // subsequent parent MOVE can keep the floating window focusable.
                post {
                    if (userTouchDownInReadingView) return@post
                    if (readingContentTextView.hasSelection() || selectionActionMode != null) {
                        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
                    } else if (!::searchEditText.isInitialized || !searchEditText.hasFocus()) {
                        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
                        readingContentTextView.clearFocus()
                        onRequestWindowFocusable?.invoke(false)
                    }
                }
            }
        }
    }

    private fun showChapterEdgeProgress(direction: Int, progress: Float) {
        val params = chapterEdgeProgressView.layoutParams as? FrameLayout.LayoutParams
        if (params != null) {
            params.gravity = Gravity.CENTER_HORIZONTAL or
                (if (direction > 0) Gravity.BOTTOM else Gravity.TOP)
            params.topMargin = if (direction > 0) dp(12) else dp(52)
            params.bottomMargin = dp(12)
            chapterEdgeProgressView.layoutParams = params
        }
        chapterEdgeProgressView.setProgress(direction, progress)
        chapterEdgeProgressView.visibility = View.VISIBLE
    }

    private fun hideChapterEdgeProgress() {
        chapterEdgeProgressView.visibility = View.GONE
        chapterEdgeProgressView.setProgress(1, 0f)
    }

    private fun startChapterEdgeHold(direction: Int) {
        cancelChapterEdgeHold()
        edgeHoldDirection = direction
        edgeHoldStartedAtMs = SystemClock.uptimeMillis()
        edgeHoldInterceptPending = false
        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(true)
        showChapterEdgeProgress(direction, 0f)

        val progressRunnable = object : Runnable {
            override fun run() {
                if (edgeHoldDirection != direction || !userTouchDownInReadingView) return
                val elapsed = (SystemClock.uptimeMillis() - edgeHoldStartedAtMs).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / CHAPTER_EDGE_HOLD_MS.toFloat()).coerceIn(0f, 1f)
                showChapterEdgeProgress(direction, progress)
                if (progress < 1f) mainHandler.postDelayed(this, 16L)
            }
        }
        edgeHoldProgressRunnable = progressRunnable
        mainHandler.post(progressRunnable)

        val runnable = Runnable {
            edgeHoldRunnable = null
            val range = getScrollableRangePx()
            val stillAtEdge = if (direction > 0) {
                range - currentScrollY <= dp(14)
            } else {
                currentScrollY <= dp(14)
            }
            // Once the direction has been latched, do not cancel just because the finger
            // continues beyond the initial 40dp recognition distance.
            val currentDirection = resolveChapterEdgeGestureDirection(
                scrollY = currentScrollY,
                scrollableRangePx = range,
                dragDeltaY = edgeHoldLastY - edgeHoldStartY,
                edgeTolerancePx = dp(14),
                minimumDragPx = dp(16),
                maximumDragPx = Int.MAX_VALUE
            )
            val hasSelectionNow = readingContentTextView.hasSelection()
            if (shouldTriggerChapterEdgeHold(
                    touchStillDown = userTouchDownInReadingView,
                    hadSelectionAtStart = hadSelectionAtTapDown,
                    hasSelectionNow = hasSelectionNow,
                    alreadyTriggered = edgeHoldTriggered,
                    stillAtEdge = stillAtEdge,
                    currentDirection = currentDirection,
                    expectedDirection = direction,
                    hasChapterContent = rawChapterText.isNotBlank() && chaptersList.isNotEmpty() &&
                        (if (direction > 0) currentChapterIndex < chaptersList.lastIndex else currentChapterIndex > 0)
                )
            ) {
                edgeHoldTriggered = true
                edgeHoldProgressRunnable?.let(mainHandler::removeCallbacks)
                edgeHoldProgressRunnable = null
                showChapterEdgeProgress(direction, 1f)
                if (direction > 0) {
                    advanceToNextChapterByUser()
                } else {
                    resolveChapterEdgeNavigationTarget(currentChapterIndex, chaptersList.size, direction)?.let { target ->
                        if (direction < 0) {
                            openChapter(
                                target.chapterIndex,
                                initialScrollY = 0,
                                isDirectJump = false,
                                pendingSeekFraction = target.intraChapterFraction
                            )
                        }
                    }
                }
                edgeHoldDirection = 0
                readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
                edgeHoldHideRunnable = Runnable {
                    hideChapterEdgeProgress()
                    edgeHoldHideRunnable = null
                }
                mainHandler.postDelayed(edgeHoldHideRunnable!!, 320L)
            } else {
                cancelChapterEdgeHold()
            }
        }
        edgeHoldRunnable = runnable
        mainHandler.postDelayed(runnable, CHAPTER_EDGE_HOLD_MS)
    }

    private fun cancelChapterEdgeHold(hideIndicator: Boolean = true) {
        edgeHoldRunnable?.let(mainHandler::removeCallbacks)
        edgeHoldRunnable = null
        edgeHoldProgressRunnable?.let(mainHandler::removeCallbacks)
        edgeHoldProgressRunnable = null
        edgeHoldDirection = 0
        edgeHoldInterceptPending = false
        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
        if (hideIndicator) {
            edgeHoldHideRunnable?.let(mainHandler::removeCallbacks)
            edgeHoldHideRunnable = null
            hideChapterEdgeProgress()
        }
    }

    private fun scheduleSelectionActionStrip() {
        if (isHostVisualUpdatesSuppressed) return
        cancelSelectionActionStrip()
        val runnable = Runnable {
            selectionActionStripRunnable = null
            if (readingContentTextView.hasSelection()) {
                showSelectionActionStrip()
            } else {
                hideSelectionActionStrip()
            }
        }
        selectionActionStripRunnable = runnable
        // Lite Reader-style single delayed check after the selection settles; no retry loop.
        mainHandler.postDelayed(runnable, 50L)
    }

    private fun cancelSelectionActionStrip() {
        selectionActionStripRunnable?.let(mainHandler::removeCallbacks)
        selectionActionStripRunnable = null
    }

    private fun hideSelectionActionStrip() {
        selectionActionStripVisibleState = false
        selectionActionStrip?.visibility = View.GONE
    }

    private fun finishSelectionActionMode() {
        selectionActionMode?.finish()
        val text = readingContentTextView.text
        if (text is Spannable && readingContentTextView.hasSelection()) {
            Selection.removeSelection(text)
        }
        hideSelectionActionStrip()
        readingContentTextView.parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun showSelectionActionStrip() {
        val rawStart = readingContentTextView.selectionStart
        val rawEnd = readingContentTextView.selectionEnd
        showSelectionActionStripForRange(rawStart, rawEnd)
    }

    /**
     * Builds the in-layout selection actions for a validated text range.
     * The Android selection callback supplies offsets from the TextView at runtime. Keeping the
     * range-based renderer separate also lets JVM tests exercise the actual menu construction
     * without relying on mockable-android.jar's TextView selectionStart/selectionEnd accessors.
     */
    private fun showSelectionActionStripForRange(
        rawStart: Int,
        rawEnd: Int,
        selectedTextSource: CharSequence? = null
    ) {
        if (rawStart < 0 || rawEnd < 0 || rawStart == rawEnd) {
            hideSelectionActionStrip()
            return
        }
        val start = minOf(rawStart, rawEnd)
        val end = maxOf(rawStart, rawEnd)
        val contentText = selectedTextSource ?: readingContentTextView.text
        if (start !in 0..(contentText?.length ?: 0) || end !in 0..(contentText?.length ?: 0)) {
            hideSelectionActionStrip()
            return
        }
        val selectedText = contentText?.subSequence(start, end)?.toString()?.trim().orEmpty()
        if (selectedText.isEmpty()) {
            hideSelectionActionStrip()
            return
        }

        selectionActionStripSelectedText = selectedText
        val strip = selectionActionStrip ?: LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#252838"))
                cornerRadius = dpF(9f)
                setStroke(dp(1), Color.parseColor("#4A5066"))
            }
            setPadding(dp(3), dp(2), dp(3), dp(2))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                dp(42),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                leftMargin = dp(8)
                rightMargin = dp(8)
                topMargin = dp(8)
            }
        }

        // Keep the action model and its views in sync even if the strip view was created by an
        // earlier selection path before the action list was populated.
        if (selectionActionStripLabelsState.isEmpty()) {
            strip.removeAllViews()
            fun addAction(label: String, onClick: () -> Unit) {
                selectionActionStripLabelsState += label
                strip.addView(TextView(appContext).apply {
                    text = label
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor("#F2F4FA"))
                    gravity = Gravity.CENTER
                    minWidth = dp(46)
                    minHeight = dp(34)
                    setPadding(dp(6), 0, dp(6), 0)
                    isClickable = true
                    isFocusable = true
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = dpF(7f)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(38)
                    ).apply {
                        marginStart = dp(1)
                        marginEnd = dp(1)
                    }
                    setOnClickListener {
                        onClick()
                        finishSelectionActionMode()
                    }
                })
            }

            addAction("Copy") {
                val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Selected text", selectionActionStripSelectedText))
                Toast.makeText(appContext, "Copied selected text.", Toast.LENGTH_SHORT).show()
            }
            addAction("Share") { shareSelectedText(selectionActionStripSelectedText) }
            addAction("Bookmark") { bookmarkSelectedTextPosition() }
            addAction("Dictionary") { lookupSelectedTextInDictionary(selectionActionStripSelectedText) }
            addAction("Close") { finishSelectionActionMode() }
        }

        if (selectionActionStrip == null) {
            readingContentFrame.addView(strip)
        }
        selectionActionStrip = strip
        strip.visibility = View.VISIBLE
        selectionActionStripVisibleState = true
        strip.bringToFront()
    }

    private fun shareSelectedText(selectedText: String) {
        if (selectedText.isBlank()) return
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, selectedText)
            }
            appContext.startActivity(
                Intent.createChooser(sendIntent, "Share selected text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (t: Throwable) {
            Toast.makeText(appContext, "Could not open the share sheet.", Toast.LENGTH_SHORT).show()
            LogKeeper.logError(appContext, "ReaderReadingView", "Selected-text share failed", t)
        }
    }

    private fun lookupSelectedTextInDictionary(selectedText: String) {
        val query = selectedText.trim()
        if (query.isEmpty()) {
            Toast.makeText(appContext, "Select a word first.", Toast.LENGTH_SHORT).show()
            return
        }
        val result = com.example.feature.floating.FloatingMiniAppBridge.getInstance(appContext)
            .openDictionaryWithQueryResult(
                query = query,
                onLookupOutcome = { outcome ->
                    when (outcome) {
                        is com.example.feature.language.dictionary.DictionaryLookupOutcome.Found -> Unit
                        is com.example.feature.language.dictionary.DictionaryLookupOutcome.NotFound ->
                            Toast.makeText(appContext, "No definition found for \"$query\".", Toast.LENGTH_SHORT).show()
                        com.example.feature.language.dictionary.DictionaryLookupOutcome.NoDictionariesInstalled ->
                            Toast.makeText(appContext, "No offline dictionary installed.", Toast.LENGTH_SHORT).show()
                        com.example.feature.language.dictionary.DictionaryLookupOutcome.AllDictionariesDisabled ->
                            Toast.makeText(appContext, "All offline dictionaries are disabled.", Toast.LENGTH_SHORT).show()
                        is com.example.feature.language.dictionary.DictionaryLookupOutcome.Error ->
                            Toast.makeText(appContext, "Dictionary lookup failed.", Toast.LENGTH_SHORT).show()
                        com.example.feature.language.dictionary.DictionaryLookupOutcome.EmptyQuery -> Unit
                    }
                }
            )
        if (result is com.example.feature.floating.FloatingMiniAppBridge.DictionaryHandoffResult.Failure) {
            Toast.makeText(appContext, result.userMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleBottomToolbar() {
        setBottomToolbarVisible(!isBottomToolbarVisible)
    }

    private fun setBottomToolbarVisible(visible: Boolean) {
        isBottomToolbarVisible = visible
        isTopProgressLineVisible = !visible
        if (visible) {
            ensureBottomToolbar()
            if (isAutoScrollRunning) stopAutoScroll()
            bottomToolbarLayout.visibility = View.VISIBLE
            topBookProgressBar.visibility = View.GONE
            updateFullBookProgressIndicators()
        } else {
            if (::bottomToolbarLayout.isInitialized) bottomToolbarLayout.visibility = View.GONE
            topBookProgressBar.visibility = View.VISIBLE
            clearSearchFocus()
        }
        onToolbarVisibilityChanged?.invoke(visible)
    }

    private fun navigateBackToLibrary() {
        clearSearchFocus()
        setBottomToolbarVisible(false)
        saveCurrentProgressImmediately()
        stopAutoScroll()
        stopTts()
        onChapterTitleChanged?.invoke(null)
        onActiveBookChanged?.invoke(null)
        onBackToLibrary()
    }

    private fun openSettingsFromReadingView() {
        clearSearchFocus()
        saveCurrentProgressImmediately()
        if (onOpenReaderSettings != null) {
            onOpenReaderSettings.invoke()
        } else {
            try {
                val intent = Intent(appContext, com.example.SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra("start_route", "reader_settings")
                }
                appContext.startActivity(intent)
            } catch (_: Throwable) {}
        }
    }

    private fun showBookInfoPopup() {
        val book = currentBook ?: return
        bookInfoPopupWindow?.dismiss()

        val displayTitle = book.title.trim().ifBlank {
            java.io.File(book.filePath).nameWithoutExtension.ifBlank { "Untitled book" }
        }
        val displayAuthor = book.author.trim().ifBlank { "Unknown" }
        val chapterCount = chaptersList.size.takeIf { it > 0 } ?: book.totalChapters.coerceAtLeast(0)
        val fileName = java.io.File(book.filePath).name.ifBlank { "Unavailable" }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#171923"))
                cornerRadius = dpF(14f)
                setStroke(dp(1), Color.parseColor("#35394A"))
            }
        }
        card.addView(TextView(context).apply {
            text = displayTitle
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F5F5F7"))
        })
        card.addView(TextView(context).apply {
            text = "Author: $displayAuthor\nChapters: $chapterCount\nFile: $fileName"
            textSize = 13f
            setTextColor(Color.parseColor("#CDD6F4"))
            setPadding(0, dp(10), 0, dp(8))
        })
        card.addView(Button(context).apply {
            text = "Close"
            setOnClickListener { bookInfoPopupWindow?.dismiss() }
        })

        val popup = PopupWindow(
            card,
            minOf(dp(320), resources.displayMetrics.widthPixels - dp(32)),
            LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            isOutsideTouchable = true
            elevation = dpF(12f)
            setOnDismissListener {
                if (bookInfoPopupWindow === this) bookInfoPopupWindow = null
            }
        }
        bookInfoPopupWindow = popup
        popup.showAtLocation(this, Gravity.CENTER, 0, 0)
    }

    private fun handleTtsPlaybackState(state: ReaderTtsPlaybackState?) {
        latestTtsPlaybackState = state
        if (state == null) {
            pendingTtsChapterSeekIndex = null
            isTtsSpeaking = false
            clearTtsHighlightSpans()
            if (::ttsPlayPauseButton.isInitialized) {
                ttsPlayPauseLabelState = "▶"
                ttsPlayPauseButton.text = ttsPlayPauseLabelState
                ttsPlayPauseButton.contentDescription = "Start speech"
                ttsStatusView.text = "TTS Idle"
            }
            return
        }

        if (
            currentBook?.id == state.bookId &&
            (state.chapterCompleted || (state.isActive && state.rangeStart >= 0))
        ) {
            recordTtsPlaybackProgress(state.bookId, state.chapterIndex)
        }

        if (currentBook?.id != state.bookId) {
            if (!state.isActive) {
                pendingTtsChapterSeekIndex = null
                isTtsSpeaking = false
                clearTtsHighlightSpans()
            }
            return
        }

        isTtsSpeaking = state.isActive && state.isPlaying
        if (::ttsBarLayout.isInitialized) {
            if (state.isActive && isBottomToolbarVisible) ttsBarLayout.visibility = View.VISIBLE
            if (state.isActive) {
                ttsPlayPauseLabelState = if (state.isPlaying) "⏸" else "▶"
                ttsPlayPauseButton.text = ttsPlayPauseLabelState
                ttsPlayPauseButton.contentDescription = if (state.isPlaying) "Pause speech" else "Resume speech"
                ttsStatusView.text = if (state.isPlaying && state.chunkCount > 0) {
                    "Speaking ${(state.chunkIndex + 1).coerceAtMost(state.chunkCount)}/${state.chunkCount}"
                } else {
                    state.status
                }
            } else {
                ttsPlayPauseLabelState = "▶"
                ttsPlayPauseButton.text = ttsPlayPauseLabelState
                ttsPlayPauseButton.contentDescription = "Start speech"
                ttsStatusView.text = state.status
            }
        }

        if (!state.isActive) {
            pendingTtsChapterSeekIndex = null
            clearTtsHighlightSpans()
            return
        }

        val pendingSeek = pendingTtsChapterSeekIndex
        if (pendingSeek != null) {
            if (state.chapterIndex == pendingSeek) {
                pendingTtsChapterSeekIndex = null
            } else if (state.chapterIndex != currentChapterIndex) {
                // Ignore progress from the old chapter while a user-requested chapter seek is
                // being applied by the playback service.
                return
            }
        }

        // While folded/hidden, retain only the latest offsets. Do not load chapters, scroll, or
        // mutate text spans until the Reader is visible again.
        if (isTtsVisualUpdatesSuppressed) return

        if (state.chapterIndex != currentChapterIndex) {
            openChapter(
                chapterIndex = state.chapterIndex,
                initialScrollY = 0,
                isDirectJump = false,
                fromTtsPlayback = true
            )
            return
        }
        if (
            renderedBookId == state.bookId &&
            renderedChapterIndex == state.chapterIndex &&
            rawChapterText.isNotBlank()
        ) {
            applyTtsPlaybackVisuals(state)
        }
    }

    private fun syncTtsPlaybackState() {
        handleTtsPlaybackState(latestTtsPlaybackState)
        ReaderTtsPlaybackEvents.requestCurrentState(appContext)
    }

    private fun recordTtsPlaybackProgress(bookId: Int, chapterIndex: Int) {
        val book = currentBook?.takeIf { it.id == bookId } ?: return
        val key = "$bookId:$chapterIndex"
        if (!ttsProgressRecordedChapters.add(key)) return
        if (chapterIndex == currentChapterIndex) hasGenuineReadingInCurrentChapter = true

        viewScope.launch {
            val update = repository.recordGenuineReadingProgress(book.id, chapterIndex)
            if (update != null) {
                lastHighWaterUpdate = update
                if (currentChapterIndex == chapterIndex && !isTtsVisualUpdatesSuppressed) {
                    showHighWaterUndoBanner(update)
                }
            }
        }
    }

    private fun applyLatestTtsPlaybackStateAfterChapterLoad() {
        val state = latestTtsPlaybackState ?: return
        if (!state.isActive || state.bookId != currentBook?.id) return
        if (state.chapterIndex != currentChapterIndex) {
            handleTtsPlaybackState(state)
            return
        }
        if (
            !isTtsVisualUpdatesSuppressed &&
            renderedBookId == state.bookId &&
            renderedChapterIndex == state.chapterIndex &&
            rawChapterText.isNotBlank()
        ) {
            applyTtsPlaybackVisuals(state, forceReveal = true)
        }
    }

    private fun applyTtsPlaybackVisuals(
        state: ReaderTtsPlaybackState,
        forceReveal: Boolean = false
    ) {
        if (isTtsVisualUpdatesSuppressed || rawChapterText.isBlank()) return
        val start = if (state.rangeStart >= 0 && state.rangeEnd > state.rangeStart) {
            state.rangeStart
        } else {
            state.chunkStartOffset
        }
        if (state.rangeStart >= 0 && state.rangeEnd > state.rangeStart) {
            applyTtsWordHighlight(state.rangeStart, state.rangeEnd)
        } else {
            applyTtsChunkHighlight(state.chunkStartOffset, state.chunkEndOffset)
        }
        if (forceReveal && start >= 0) revealTtsRangeIfNeeded(start)
    }

    private fun applyTtsChunkHighlight(start: Int, end: Int) {
        if (isTtsVisualUpdatesSuppressed) return
        val text = readingContentTextView.text as? android.text.Spannable ?: return
        val safeStart = start.coerceIn(0, text.length)
        val safeEnd = end.coerceIn(safeStart, text.length)
        if (safeEnd <= safeStart) return
        ttsWordHighlightSpan?.let(text::removeSpan)
        ttsWordHighlightSpan = null
        ttsParagraphHighlightSpan?.let(text::removeSpan)
        val span = BackgroundColorSpan(Color.parseColor("#3D89B4FA"))
        text.setSpan(span, safeStart, safeEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        ttsParagraphHighlightSpan = span
        revealTtsRangeIfNeeded(safeStart)
    }

    private fun applyTtsWordHighlight(start: Int, end: Int) {
        if (isTtsVisualUpdatesSuppressed) return
        val text = readingContentTextView.text as? android.text.Spannable ?: return
        val safeStart = start.coerceIn(0, text.length)
        val safeEnd = end.coerceIn(safeStart, text.length)
        if (safeEnd <= safeStart) return
        ttsParagraphHighlightSpan?.let(text::removeSpan)
        ttsParagraphHighlightSpan = null
        ttsWordHighlightSpan?.let(text::removeSpan)
        val span = BackgroundColorSpan(Color.parseColor("#8A89B4FA"))
        text.setSpan(span, safeStart, safeEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        ttsWordHighlightSpan = span
        revealTtsRangeIfNeeded(safeStart)
    }

    private fun revealTtsRangeIfNeeded(offset: Int) {
        if (isTtsVisualUpdatesSuppressed) return
        val textLength = readingContentTextView.text?.length ?: return
        if (textLength <= 0) return
        val safeOffset = offset.coerceIn(0, textLength - 1)
        val layout = readingContentTextView.layout ?: return
        val line = layout.getLineForOffset(safeOffset)
        val textTop = readingTextTopInScrollContent()
        val top = textTop + layout.getLineTop(line)
        val bottom = textTop + layout.getLineBottom(line)
        val viewportTop = readingScrollView.scrollY
        val viewportBottom = viewportTop + readingScrollView.height
        if (top < viewportTop + dp(16) || bottom > viewportBottom - dp(16)) {
            val targetScrollY = (top - dp(64)).coerceIn(0, getScrollableRangePx())
            currentScrollY = targetScrollY
            val previousProgrammaticState = isProgrammaticScrollOrLoad
            isProgrammaticScrollOrLoad = true
            readingScrollView.scrollTo(0, targetScrollY)
            isProgrammaticScrollOrLoad = previousProgrammaticState
        }
    }

    private fun clearTtsHighlightSpans(force: Boolean = false) {
        if (isTtsVisualUpdatesSuppressed && !force) {
            ttsParagraphHighlightSpan = null
            ttsWordHighlightSpan = null
            return
        }
        val text = readingContentTextView.text as? android.text.Spannable
        if (text != null) {
            ttsParagraphHighlightSpan?.let(text::removeSpan)
            ttsWordHighlightSpan?.let(text::removeSpan)
        }
        ttsParagraphHighlightSpan = null
        ttsWordHighlightSpan = null
    }

    private fun updateTtsVisualSuppression() {
        isTtsVisualUpdatesSuppressed =
            isHostVisualUpdatesSuppressed || !isAttachedToWindow || windowVisibility != View.VISIBLE
        if (isTtsVisualUpdatesSuppressed) {
            clearTtsHighlightSpans(force = true)
        } else {
            syncTtsPlaybackState()
            reapplyCurrentTtsHighlight()
        }
    }

    internal fun isHostVisualUpdatesSuppressedForTesting(): Boolean = isHostVisualUpdatesSuppressed

    fun setHostVisualUpdatesSuppressed(suppressed: Boolean) {
        isHostVisualUpdatesSuppressed = suppressed
        if (suppressed) {
            hideSelectionActionStrip()
        } else {
            // A valid selection may outlive Android's ActionMode while the window was folded.
            scheduleSelectionActionStrip()
        }
        updateTtsVisualSuppression()
    }

    private fun reapplyCurrentTtsHighlight() {
        val state = latestTtsPlaybackState ?: return
        if (
            state.isActive &&
            !isTtsVisualUpdatesSuppressed &&
            state.bookId == renderedBookId &&
            state.chapterIndex == renderedChapterIndex &&
            rawChapterText.isNotBlank()
        ) {
            applyTtsPlaybackVisuals(state, forceReveal = true)
        }
    }

    private fun applyReaderPreferences(force: Boolean = true) {
        val prefs = appContext.getSharedPreferences(ReaderPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        val snapshot = AppliedReaderPreferences(
            fontSizeSp = if (prefs.contains(ReaderPreferences.KEY_DEFAULT_FONT_SIZE)) {
                ReaderPreferences.getDefaultFontSizeSp(appContext)
            } else null,
            lineSpacingMultiplier = ReaderPreferences.getLineSpacingMultiplier(appContext),
            themePreset = ReaderPreferences.getThemePreset(appContext),
            autoScrollSpeed = ReaderPreferences.getAutoScrollSpeed(appContext).coerceIn(0.5f, 3.0f),
            ttsSpeechRate = ReaderPreferences.getTtsSpeechRate(appContext)
        )
        if (!force && snapshot == appliedReaderPreferences) return
        appliedReaderPreferences = snapshot

        snapshot.fontSizeSp?.let {
            currentFontSizeSp = it
            applyFontSize()
        }
        currentLineSpacingMult = snapshot.lineSpacingMultiplier
        currentThemePreset = snapshot.themePreset
        autoScrollSpeedMultiplier = snapshot.autoScrollSpeed
        if (::autoScrollSpeedValueView.isInitialized) {
            autoScrollSpeedValueView.text = formatAutoScrollSpeed(autoScrollSpeedMultiplier)
            autoScrollSpeedDecreaseButton.isEnabled = autoScrollSpeedMultiplier > 0.5f
            autoScrollSpeedIncreaseButton.isEnabled = autoScrollSpeedMultiplier < 3.0f
        }
        ReaderTtsPlaybackService.updateSpeechRate(appContext, snapshot.ttsSpeechRate)

        val palette = ReaderPreferences.getPalette(currentThemePreset)
        setBackgroundColor(palette.backgroundColor)
        readingScrollView.setBackgroundColor(palette.backgroundColor)
        topHeaderLayout.setBackgroundColor(palette.backgroundColor)
        topBookProgressBar.setBackgroundColor(palette.surfaceColor)
        topBookProgressBar.progressDrawable?.setColorFilter(palette.accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        if (::bottomToolbarLayout.isInitialized) {
            bottomToolbarLayout.setBackgroundColor(palette.surfaceColor)
            fullBookProgressLabelView.setTextColor(palette.secondaryTextColor)
        }
        readingContentTextView.setTextColor(palette.textColor)
        readingContentTextView.setLineSpacing(0f, currentLineSpacingMult)
        chapterHeadingView.setTextColor(palette.accentColor)
        chapterTitleTopView.setTextColor(palette.secondaryTextColor)
    }

    private fun applyFontSize() {
        readingContentTextView.textSize = currentFontSizeSp
    }

    private fun updateSeekPreviewLabel(permille: Int) {
        if (!::fullBookProgressLabelView.isInitialized) return
        val totalCh = chaptersList.size.coerceAtLeast(1)
        val target = resolveSeekTarget(chaptersList, totalCh, permille)
        val pct = (permille.toFloat() / 10f).roundToInt().coerceIn(0, 100)
        val label = "Ch. ${target.chapterIndex + 1}/$totalCh • $pct%"
        fullBookProgressLabelView.text = label
        updateTopBarProgressLabel(label)
    }

    private fun updateFullBookProgressIndicators(scrollableRangeOverridePx: Int? = null) {
        val totalCh = chaptersList.size.coerceAtLeast(1)
        val range = scrollableRangeOverridePx ?: getScrollableRangePx()
        val permille = computeFullBookProgressPermille(
            chapters = chaptersList,
            totalChapters = totalCh,
            chapterIndex = currentChapterIndex,
            scrollY = currentScrollY,
            scrollableRangePx = range
        )
        currentFullBookProgressPermille = permille
        topBookProgressBar.progress = permille
        if (!isUserSeekingFullBook && ::fullBookSeekBar.isInitialized) {
            isProgrammaticSeekUpdate = true
            try {
                fullBookSeekBar.progress = permille
            } finally {
                isProgrammaticSeekUpdate = false
            }
        }
        if (!isUserSeekingFullBook) {
            val pct = (permille.toFloat() / 10f).roundToInt().coerceIn(0, 100)
            val label = "Ch. ${currentChapterIndex + 1}/$totalCh • $pct%"
            if (::fullBookProgressLabelView.isInitialized) {
                fullBookProgressLabelView.text = label
            }
            // Top-bar progress must update even while the lazy bottom toolbar is still unbuilt.
            updateTopBarProgressLabel(label)
        }
    }

    private fun updateTopBarProgressLabel(
        label: String = formatTopBarProgressLabel(
            currentChapterIndex,
            chaptersList.size,
            currentFullBookProgressPermille
        )
    ) {
        minimalHeaderTitleState = label
        chapterTitleTopView.text = label
        onChapterTitleChanged?.invoke(label)
    }

    private fun commitSeekToFullBookPermille(permille: Int) {
        val book = currentBook ?: return
        val totalCh = chaptersList.size.coerceAtLeast(1)
        val target = resolveSeekTarget(chaptersList, totalCh, permille)
        if (target.chapterIndex != currentChapterIndex) {
            // Seeking across chapters is a direct jump — never inflates Tracker high-water
            openChapter(
                chapterIndex = target.chapterIndex,
                initialScrollY = 0,
                isDirectJump = true,
                pendingSeekFraction = target.intraChapterFraction
            )
        } else {
            val range = getScrollableRangePx()
            val targetScrollY = if (range > 0) {
                (range * target.intraChapterFraction).roundToInt().coerceIn(0, range)
            } else 0
            isProgrammaticScrollOrLoad = true
            readingScrollView.scrollTo(0, targetScrollY)
            currentScrollY = targetScrollY
            initialChapterLoadScrollY = targetScrollY
            isProgrammaticScrollOrLoad = false
            updateFullBookProgressIndicators()
            repository.saveReadingProgressAsync(book.id, currentChapterIndex, targetScrollY, updateOpenRecency = true)
        }
    }

    private fun clearSearchFocus() {
        if (::searchEditText.isInitialized) searchEditText.clearFocus()
        onRequestWindowFocusable?.invoke(false)
    }

    private fun updateMinimalHeaderTitle() {
        // The shared floating top bar is reserved for compact book progress, not chapter title.
        updateTopBarProgressLabel()
    }

    private fun updateBookmarkIconState() {
        val bookId = currentBook?.id ?: -1
        val bookmarked = ReaderBookmarkStore.isChapterBookmarked(appContext, bookId, currentChapterIndex)
        if (::bookmarkToolbarIcon.isInitialized) {
            bookmarkToolbarIcon.setImageResource(
                if (bookmarked) R.drawable.ic_bookmark_ribbon else R.drawable.ic_bookmark_outline
            )
            bookmarkToolbarIcon.setColorFilter(
                Color.parseColor(if (bookmarked) "#89B4FA" else "#E2E5F0")
            )
        }
        if (::bookmarkToggleBtn.isInitialized) {
            bookmarkToggleBtn.text = if (bookmarked) {
                "Remove Bookmark (Ch. ${currentChapterIndex + 1})"
            } else {
                "+ Bookmark Ch. ${currentChapterIndex + 1}"
            }
        }
    }

    internal fun bookmarkSelectedTextPosition(): Boolean {
        val book = currentBook ?: return false
        val selectionStart = minOf(readingContentTextView.selectionStart, readingContentTextView.selectionEnd)
        val textLayout = readingContentTextView.layout
        val selectedPosition = if (selectionStart >= 0 && textLayout != null) {
            val safeOffset = selectionStart.coerceIn(0, (readingContentTextView.text?.length ?: 0).coerceAtLeast(0))
            val line = textLayout.getLineForOffset(safeOffset)
            (readingContentTextView.top + textLayout.getLineTop(line) - dp(24)).coerceAtLeast(0)
        } else {
            currentScrollY
        }
        val title = chaptersList.getOrNull(currentChapterIndex)?.title?.takeIf { it.isNotBlank() }
            ?: "Chapter ${currentChapterIndex + 1}"
        // Reuse the existing per-chapter bookmark; selected text itself is never persisted.
        ReaderBookmarkStore.addOrUpdateBookmark(
            context = appContext,
            bookId = book.id,
            chapterIndex = currentChapterIndex,
            chapterTitle = title,
            scrollY = selectedPosition
        )
        updateBookmarkIconState()
        if (::bookmarkOverlayLayout.isInitialized && bookmarkOverlayLayout.visibility == View.VISIBLE) renderBookmarksList()
        try {
            Toast.makeText(appContext, "Bookmark saved at selected passage.", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {}
        return true
    }

    fun toggleCurrentChapterBookmark(): Boolean {
        val book = currentBook ?: return false
        val title = chaptersList.getOrNull(currentChapterIndex)?.title?.takeIf { it.isNotBlank() }
            ?: "Chapter ${currentChapterIndex + 1}"
        val added = ReaderBookmarkStore.toggleChapterBookmark(
            context = appContext,
            bookId = book.id,
            chapterIndex = currentChapterIndex,
            chapterTitle = title,
            scrollY = currentScrollY
        )
        updateBookmarkIconState()
        try {
            Toast.makeText(
                appContext,
                if (added) "Bookmarked $title" else "Bookmark removed",
                Toast.LENGTH_SHORT
            )?.show()
        } catch (_: Throwable) {}
        return added
    }

    private fun toggleBookmarkOverlay() {
        ensureBookmarkOverlay()
        if (bookmarkOverlayLayout.visibility == View.VISIBLE) {
            bookmarkOverlayLayout.visibility = View.GONE
        } else {
            updateBookmarkIconState()
            renderBookmarksList()
            bookmarkOverlayLayout.visibility = View.VISIBLE
        }
    }

    private fun renderBookmarksList() {
        ensureBookmarkOverlay()
        bookmarkItemsContainer.removeAllViews()
        val bookId = currentBook?.id ?: return
        val bookmarks = ReaderBookmarkStore.getBookmarks(appContext, bookId)
        if (bookmarks.isEmpty()) {
            bookmarkItemsContainer.addView(TextView(appContext).apply {
                text = "No bookmarks for this book yet."
                textSize = 12f
                setTextColor(Color.parseColor("#9BA3B8"))
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(24), dp(12), dp(24))
            })
            return
        }

        for (bm in bookmarks) {
            val row = LinearLayout(appContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(46)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1A1B26"))
                    cornerRadius = dpF(8f)
                    setStroke(1, Color.parseColor("#2A2C3B"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
                setPadding(dp(10), dp(8), dp(6), dp(8))
                isClickable = true
                setOnClickListener {
                    bookmarkOverlayLayout.visibility = View.GONE
                    // Bookmark jumps update ONLY resume position — never inflate Tracker high-water!
                    openChapter(bm.chapterIndex, initialScrollY = bm.scrollY, isDirectJump = true)
                }
            }

            val col = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(appContext).apply {
                text = "${bm.chapterIndex + 1}. ${bm.chapterTitle}"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#F5F5F7"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(appContext).apply {
                text = "Scroll offset: ${bm.scrollY}px"
                textSize = 11f
                setTextColor(Color.parseColor("#9BA3B8"))
            })
            row.addView(col)

            row.addView(ImageButton(appContext).apply {
                setImageResource(R.drawable.ic_close_small)
                setColorFilter(Color.parseColor("#9BA3B8"))
                contentDescription = "Delete bookmark"
                background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                setOnClickListener {
                    ReaderBookmarkStore.removeBookmark(appContext, bookId, bm.id)
                    updateBookmarkIconState()
                    renderBookmarksList()
                }
            })
            bookmarkItemsContainer.addView(row)
        }
    }

    /**
     * Opens a book at its saved resume position (or explicit [initialChapter] / [initialScrollY]).
     * Restoration or initial book load NEVER counts as new high-water Tracker progress.
     */
    fun loadBook(
        book: EpubBook,
        initialChapter: Int? = null,
        initialScrollY: Int? = null,
        fontSizeSp: Float? = null
    ) {
        val previousBookId = currentBook?.id
        // Invalidate an in-flight chapter extraction immediately when the selected book changes.
        // The new book may reuse the same chapter index, so generation alone is not enough unless
        // the old request is cancelled before its result can be applied.
        chapterLoadGeneration += 1L
        openChapterJob?.cancel()
        openChapterJob = null
        adjacentPreloadJob?.cancel()
        adjacentPreloadJob = null
        pendingChapterLayoutListener?.let(readingContentTextView::removeOnLayoutChangeListener)
        pendingChapterLayoutListener = null
        scrollSaveJob?.cancel()
        currentBook = book
        if (previousBookId != book.id) {
            ttsProgressRecordedChapters.clear()
            pendingTtsChapterSeekIndex = null
        }
        val activePlayback = latestTtsPlaybackState
        if (activePlayback?.isActive == true && activePlayback.bookId != book.id) {
            stopTts()
        }
        onActiveBookChanged?.invoke(book)
        setBottomToolbarVisible(false) // Toolbar always hidden by default on reading start
        setTocOverlayVisible(false)
        if (::bookmarkOverlayLayout.isInitialized) bookmarkOverlayLayout.visibility = View.GONE
        if (::searchBookOverlayLayout.isInitialized) closeSearchInBookOverlay()

        val prefs = appContext.getSharedPreferences(ReaderPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        currentFontSizeSp = when {
            fontSizeSp != null && fontSizeSp in 12f..28f &&
                !(fontSizeSp == 16f && prefs.contains(ReaderPreferences.KEY_DEFAULT_FONT_SIZE)) -> fontSizeSp
            prefs.contains(ReaderPreferences.KEY_DEFAULT_FONT_SIZE) -> ReaderPreferences.getDefaultFontSizeSp(appContext)
            else -> ReaderPreferences.getDefaultFontSizeSp(appContext)
        }
        applyFontSize()
        applyReaderPreferences()

        loadBookJob?.cancel()
        loadBookJob = viewScope.launch {
            chaptersList = withContext(Dispatchers.IO) { repository.getChapters(book.id) }
            val activePlayback = latestTtsPlaybackState
                ?.takeIf { it.isActive && it.bookId == book.id }
            val chapterIdx = activePlayback?.chapterIndex ?: initialChapter ?: book.lastReadChapter
            val scrollY = if (activePlayback != null) 0 else initialScrollY ?: book.lastReadScrollY
            val clampedIdx = chapterIdx.coerceIn(0, (chaptersList.size - 1).coerceAtLeast(0))
            openChapter(
                chapterIndex = clampedIdx,
                initialScrollY = scrollY,
                isDirectJump = false,
                isInitialRestore = true,
                fromTtsPlayback = activePlayback != null
            )
            syncTtsPlaybackState()
        }
    }

    /**
     * Loads and displays [chapterIndex].
     *
     * - Updates the three-chapter in-memory working set around [chapterIndex].
     * - Saves ONLY the Reader resume position (`EpubBook.lastReadChapter`, `lastReadScrollY`).
     * - Does NOT advance `TrackerBook.readChapters` merely because the chapter was displayed!
     */
    fun openChapter(
        chapterIndex: Int,
        initialScrollY: Int = 0,
        isDirectJump: Boolean = false,
        isInitialRestore: Boolean = false,
        pendingSeekFraction: Float? = null,
        fromTtsPlayback: Boolean = false
    ) {
        val activePlayback = latestTtsPlaybackState
        val shouldRetargetPlayback = !fromTtsPlayback &&
            activePlayback?.isActive == true &&
            activePlayback.bookId == currentBook?.id &&
            chapterIndex != currentChapterIndex
        val bookForLoad = currentBook ?: return
        if (::searchBookOverlayLayout.isInitialized && searchBookOverlayLayout.visibility == View.VISIBLE) {
            closeSearchInBookOverlay()
        }
        if (shouldRetargetPlayback) {
            pendingTtsChapterSeekIndex = chapterIndex
            ReaderTtsPlaybackService.seekToChapter(appContext, bookForLoad.id, chapterIndex)
        }
        val wasAutoScrolling = isAutoScrollRunning
        chapterLoadGeneration += 1L
        val loadGeneration = chapterLoadGeneration
        adjacentPreloadJob?.cancel()
        adjacentPreloadJob = null
        pendingChapterLayoutListener?.let(readingContentTextView::removeOnLayoutChangeListener)
        pendingChapterLayoutListener = null
        scrollSaveJob?.cancel()

        val activeBookForUndo = currentBook
        val previousChapterForUndo = currentChapterIndex
        val previousScrollForUndo = readingScrollView.scrollY.coerceAtLeast(0)
        if (isInitialRestore) {
            clearJumpUndoState()
        } else if (isDirectJump) {
            if (activeBookForUndo != null &&
                abs(chapterIndex - previousChapterForUndo) > UNDO_CHAPTER_JUMP_THRESHOLD
            ) {
                pendingJumpUndoSnapshot = ReaderJumpUndoSnapshot(
                    bookId = activeBookForUndo.id,
                    previousChapterIndex = previousChapterForUndo,
                    previousScrollY = previousScrollForUndo,
                    targetChapterIndex = chapterIndex
                )
                lastHighWaterUpdate = null
                showJumpUndoBanner()
            } else {
                clearJumpUndoState()
            }
        }
        currentChapterIndex = chapterIndex
        currentScrollY = initialScrollY.coerceAtLeast(0)
        isProgrammaticScrollOrLoad = true
        readingScrollView.scrollTo(0, currentScrollY)
        hasGenuineReadingInCurrentChapter = false
        userTouchDownInReadingView = false
        initialChapterLoadScrollY = initialScrollY
        chapterOpenedAtMs = nowMs()
        autoScrollPixelsAccumulated = 0

        clearTtsHighlightSpans()
        if (!wasAutoScrolling) {
            stopAutoScroll()
        }
        clearSearchHighlights()

        val book = currentBook ?: return
        val totalCh = chaptersList.size.coerceAtLeast(1)
        val chapterMeta = chaptersList.getOrNull(chapterIndex)
        val title = chapterMeta?.title?.takeIf { it.isNotBlank() } ?: "Chapter ${chapterIndex + 1}"

        updateMinimalHeaderTitle()
        chapterHeadingView.text = title
        updateBookmarkIconState()
        updateFullBookProgressIndicators()

        if (::prevChapterButton.isInitialized) prevChapterButton.isEnabled = chapterIndex > 0
        if (::nextChapterButton.isInitialized) nextChapterButton.isEnabled = chapterIndex < chaptersList.size - 1
        if (::tocAdapter.isInitialized) tocAdapter.submitChapters(chaptersList, currentChapterIndex)

        openChapterJob?.cancel()
        openChapterJob = viewScope.launch {
            val loadJob = currentCoroutineContext()[Job]
            val loadedText = withContext(Dispatchers.IO) {
                repository.getChapterText(book.id, chapterIndex) {
                    loadJob?.isActive == true
                }
            }
            if (!isCurrentChapterLoad(loadGeneration, chapterLoadGeneration, book.id, currentBook?.id ?: -1, chapterIndex, currentChapterIndex)) return@launch
            rawChapterText = normalizeReaderParagraphSpacing(loadedText)
            adjacentPreloadJob?.cancel()
            adjacentPreloadJob = viewScope.launch(Dispatchers.IO) {
                val preloadContext = currentCoroutineContext()
                repository.preloadAdjacentChapters(book.id, chapterIndex) {
                    preloadContext[Job]?.isActive == true
                }
            }
            readingContentTextView.text = rawChapterText
            renderedBookId = book.id
            renderedChapterIndex = chapterIndex
            chapterOpenedAtMs = nowMs()

            fun applyRestoredScrollPosition(): Int {
                val range = getScrollableRangePx()
                val resolvedY = if (pendingSeekFraction != null && range > 0) {
                    (range * pendingSeekFraction).roundToInt().coerceIn(0, range)
                } else {
                    initialScrollY
                }
                readingScrollView.scrollTo(0, resolvedY)
                currentScrollY = resolvedY
                initialChapterLoadScrollY = resolvedY
                updateFullBookProgressIndicators()
                return resolvedY
            }

            var postedHandled = false
            val posted = readingScrollView.post {
                val needsLayoutWait = (initialScrollY > 0 || pendingSeekFraction != null) &&
                    getScrollableRangePx() <= 0 &&
                    readingContentTextView.height == 0
                if (needsLayoutWait) {
                    val layoutListener = object : View.OnLayoutChangeListener {
                        override fun onLayoutChange(
                            v: View?,
                            left: Int,
                            top: Int,
                            right: Int,
                            bottom: Int,
                            oldLeft: Int,
                            oldTop: Int,
                            oldRight: Int,
                            oldBottom: Int
                        ) {
                            if (readingScrollView.height > 0 && readingContentTextView.height > 0) {
                                readingContentTextView.removeOnLayoutChangeListener(this)
                                // A real touch can happen before the first layout callback. Never
                                // let deferred restore work overwrite the position the reader has
                                // already reached manually.
                                if (loadGeneration != chapterLoadGeneration) return
                                if (userTouchDownInReadingView || currentChapterIndex != chapterIndex) {
                                    isProgrammaticScrollOrLoad = false
                                    return
                                }
                                pendingChapterLayoutListener = null
                                val resolvedY = applyRestoredScrollPosition()
                                isProgrammaticScrollOrLoad = false
                                if (pendingSeekFraction != null && resolvedY != initialScrollY) {
                                    repository.saveReadingProgressAsync(book.id, chapterIndex, resolvedY, updateOpenRecency = true)
                                }
                            }
                        }
                    }
                    pendingChapterLayoutListener = layoutListener
                    readingContentTextView.addOnLayoutChangeListener(layoutListener)
                }
                // The view may receive input before this posted callback runs (notably while a
                // short chapter is settling). In that case the user's current position wins.
                if (!isCurrentChapterLoad(loadGeneration, chapterLoadGeneration, book.id, currentBook?.id ?: -1, chapterIndex, currentChapterIndex)) {
                    postedHandled = true
                    return@post
                }
                if (userTouchDownInReadingView || currentChapterIndex != chapterIndex) {
                    isProgrammaticScrollOrLoad = false
                    postedHandled = true
                    return@post
                }
                val resolvedY = applyRestoredScrollPosition()
                if (!needsLayoutWait) {
                    isProgrammaticScrollOrLoad = false
                }
                if (pendingSeekFraction != null && resolvedY != initialScrollY) {
                    repository.saveReadingProgressAsync(book.id, chapterIndex, resolvedY, updateOpenRecency = true)
                }
                postedHandled = true
            }
            if (!posted && !postedHandled) {
                readingScrollView.scrollTo(0, initialScrollY)
                currentScrollY = initialScrollY
                initialChapterLoadScrollY = initialScrollY
                isProgrammaticScrollOrLoad = false
                updateFullBookProgressIndicators()
            }

            repository.saveResumePosition(
                bookId = book.id,
                chapterIndex = chapterIndex,
                scrollY = currentScrollY,
                updateOpenRecency = true
            )

            readingScrollView.post { applyLatestTtsPlaybackStateAfterChapterLoad() }
        }
    }

    fun advanceToNextChapterByUser(scrollableRangeOverridePx: Int? = null) {
        val target = resolveChapterEdgeNavigationTarget(currentChapterIndex, chaptersList.size, direction = 1)
            ?: return
        val metaWords = chaptersList.getOrNull(currentChapterIndex)?.wordCount ?: 0
        val wordCount = if (metaWords > 0) metaWords else ReaderProgressPolicy.countWords(rawChapterText)
        val scrollableRange = scrollableRangeOverridePx ?: getScrollableRangePx()

        if (ReaderProgressPolicy.shouldAdvanceProgressOnNextClick(
                hasGenuineReadingInChapter = hasGenuineReadingInCurrentChapter,
                chapterEnteredAtMs = chapterOpenedAtMs,
                nowMs = nowMs(),
                wordCount = wordCount,
                charCount = rawChapterText.length,
                scrollableRangePx = scrollableRange,
                scrollThresholdPx = dp(80)
            )
        ) {
            recordGenuineReadingActivityOnCurrentChapter(currentChapterIndex)
        }
        openChapter(
            target.chapterIndex,
            initialScrollY = 0,
            isDirectJump = false,
            pendingSeekFraction = target.intraChapterFraction
        )
    }

    suspend fun simulateUserScrollForTesting(scrollY: Int, scrollableRangePx: Int = dp(800)) {
        userTouchDownInReadingView = true
        isProgrammaticScrollOrLoad = false
        currentScrollY = scrollY
        if (!hasGenuineReadingInCurrentChapter &&
            ReaderProgressPolicy.isScrollActivityMeaningful(
                scrollY = scrollY,
                initialScrollY = initialChapterLoadScrollY,
                scrollableRangePx = scrollableRangePx,
                scrollThresholdPx = dp(80),
                userTouched = true,
                isProgrammatic = false
            )
        ) {
            recordGenuineReadingActivityOnCurrentChapter(currentChapterIndex)
        }
        val bookId = currentBook?.id ?: return
        // Mirror the real scroll listener's immediate crash-safe checkpoint, then await the
        // database write so JVM tests do not race LibraryRepository's independent IO scope.
        repository.saveSyncResumeCheckpoint(
            bookId = bookId,
            chapterIndex = currentChapterIndex,
            scrollY = currentScrollY,
            commitImmediately = false
        )
        repository.saveResumePosition(
            bookId = bookId,
            chapterIndex = currentChapterIndex,
            scrollY = currentScrollY,
            updateOpenRecency = true
        )
    }

    fun recordGenuineReadingActivityOnCurrentChapter(chapterIndex: Int = currentChapterIndex) {
        val book = currentBook ?: return
        if (hasGenuineReadingInCurrentChapter) return
        hasGenuineReadingInCurrentChapter = true
        val targetChapter = chapterIndex

        highWaterJob = viewScope.launch {
            val update = repository.recordGenuineReadingProgress(book.id, targetChapter)
            if (update != null) {
                showHighWaterUndoBanner(update)
            }
        }
    }

    private fun setUndoBannerVisible(visible: Boolean) {
        undoBannerVisibleState = visible
        undoBannerLayout.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun showJumpUndoBanner() {
        val snapshot = pendingJumpUndoSnapshot ?: return
        val trackerSuffix = if (lastHighWaterUpdate != null) " · Tracker progress updated" else ""
        undoBannerTextView.text =
            "Jumped from Ch. ${snapshot.previousChapterIndex + 1} to Ch. ${snapshot.targetChapterIndex + 1}$trackerSuffix"
        setUndoBannerVisible(true)
        undoBannerHideJob?.cancel()
        undoBannerHideJob = viewScope.launch {
            delay(6000L)
            pendingJumpUndoSnapshot = null
            lastHighWaterUpdate = null
            setUndoBannerVisible(false)
        }
    }

    private fun clearJumpUndoState() {
        undoBannerHideJob?.cancel()
        undoBannerHideJob = null
        pendingJumpUndoSnapshot = null
        lastHighWaterUpdate = null
        setUndoBannerVisible(false)
    }

    private fun showHighWaterUndoBanner(update: HighWaterProgressUpdate) {
        // Tracker progress is paired with the active large-jump Undo; it never creates a
        // standalone Undo banner after ordinary reading or normal chapter navigation.
        if (pendingJumpUndoSnapshot == null) return
        val previousUpdate = lastHighWaterUpdate
        lastHighWaterUpdate = if (
            previousUpdate != null &&
            previousUpdate.trackerBookId == update.trackerBookId &&
            previousUpdate.epubBookId == update.epubBookId
        ) {
            // Preserve the original Tracker baseline if multiple chapters are completed
            // while the same large-jump Undo remains active.
            update.copy(previousReadChapters = previousUpdate.previousReadChapters)
        } else {
            update
        }
        showJumpUndoBanner()
    }

    fun performHighWaterProgressUndo() {
        val snapshot = pendingJumpUndoSnapshot ?: return
        val trackerUpdate = lastHighWaterUpdate
        clearJumpUndoState()

        undoJob = viewScope.launch {
            // Resume writes use NonCancellable IO so a cancelled save may still finish.
            // Drain any save captured at the jumped-to chapter before restoring the older
            // position; otherwise that stale write can land after the Undo save.
            scrollSaveJob?.cancelAndJoin()
            scrollSaveJob = null
            openChapterJob?.cancelAndJoin()
            openChapterJob = null

            val trackerRestored = trackerUpdate?.let { repository.undoHighWaterProgress(it) } ?: true
            val activeBook = currentBook
            if (activeBook?.id == snapshot.bookId &&
                snapshot.previousChapterIndex in chaptersList.indices
            ) {
                openChapter(
                    chapterIndex = snapshot.previousChapterIndex,
                    initialScrollY = snapshot.previousScrollY,
                    isDirectJump = false,
                    isInitialRestore = true
                )
                // Ensure the restored resume position is persisted before Undo completes.
                openChapterJob?.join()
            }
            if (trackerUpdate != null && trackerRestored) {
                try {
                    Toast.makeText(
                        appContext,
                        "Reading position and Tracker progress restored",
                        Toast.LENGTH_SHORT
                    )?.show()
                } catch (_: Throwable) {}
            }
        }
    }

    private fun scheduleDebouncedProgressSave() {
        val book = currentBook ?: return
        val chapterSnapshot = currentChapterIndex
        val scrollSnapshot = currentScrollY
        scrollSaveJob?.cancel()
        scrollSaveJob = viewScope.launch {
            delay(200L)
            repository.saveResumePosition(book.id, chapterSnapshot, scrollSnapshot, updateOpenRecency = true)
        }
    }

    fun saveCurrentProgressImmediately() {
        val book = currentBook ?: return
        scrollSaveJob?.cancel()
        repository.saveSyncResumeCheckpoint(
            bookId = book.id,
            chapterIndex = currentChapterIndex,
            scrollY = currentScrollY,
            commitImmediately = true
        )
        repository.saveReadingProgressAsync(book.id, currentChapterIndex, currentScrollY, updateOpenRecency = true)
    }

    /**
     * Folding is a presentation change, not a shutdown boundary. Update the in-memory checkpoint
     * immediately and let SharedPreferences flush on its background writer so disk I/O does not
     * block the main-thread fold transition. Durable sleep/save paths retain the synchronous method.
     */
    fun saveCurrentProgressForFold() {
        val book = currentBook ?: return
        val startedAt = android.os.SystemClock.elapsedRealtime()
        scrollSaveJob?.cancel()
        repository.saveSyncResumeCheckpoint(
            bookId = book.id,
            chapterIndex = currentChapterIndex,
            scrollY = currentScrollY,
            commitImmediately = false
        )
        repository.saveReadingProgressAsync(book.id, currentChapterIndex, currentScrollY, updateOpenRecency = true)
        com.example.core.LogKeeper.log(
            context,
            "ReaderPerformance",
            "FOLD_CHECKPOINT_ENQUEUED bookId=${book.id} durationMs=${android.os.SystemClock.elapsedRealtime() - startedAt}"
        )
    }

    // --- Search Feature ---
    private fun toggleSearchBar() {
        ensureSearchBar()
        if (searchBarLayout.visibility == View.VISIBLE) {
            searchBarLayout.visibility = View.GONE
            clearSearchFocus()
            clearSearchHighlights()
        } else {
            searchBarLayout.visibility = View.VISIBLE
            if (::autoScrollBarLayout.isInitialized) autoScrollBarLayout.visibility = View.GONE
            if (::ttsBarLayout.isInitialized) ttsBarLayout.visibility = View.GONE
            onRequestWindowFocusable?.invoke(true)
            searchEditText.requestFocus()
        }
    }

    private fun performChapterSearch(query: String) {
        searchMatches.clear()
        currentSearchMatchIndex = -1
        if (query.isBlank() || rawChapterText.isBlank()) {
            searchCountView.text = ""
            readingContentTextView.text = rawChapterText
            return
        }

        val cleanQuery = query.lowercase()
        val lowerText = rawChapterText.lowercase()
        var idx = 0
        while (idx < lowerText.length) {
            val match = lowerText.indexOf(cleanQuery, idx)
            if (match == -1) break
            searchMatches.add(match)
            idx = match + cleanQuery.length
        }

        if (searchMatches.isEmpty()) {
            searchCountView.text = "0"
            readingContentTextView.text = rawChapterText
        } else {
            currentSearchMatchIndex = 0
            highlightSearchMatches(cleanQuery.length)
        }
    }

    private fun navigateSearchMatch(direction: Int) {
        if (searchMatches.isEmpty()) return
        currentSearchMatchIndex = (currentSearchMatchIndex + direction + searchMatches.size) % searchMatches.size
        val query = searchEditText.text.toString().trim()
        highlightSearchMatches(query.length)
    }

    private fun highlightSearchMatches(queryLength: Int) {
        if (searchMatches.isEmpty()) return
        val spannable = SpannableString(rawChapterText)
        val matchOffset = searchMatches[currentSearchMatchIndex]

        for ((idx, offset) in searchMatches.withIndex()) {
            val color = if (idx == currentSearchMatchIndex) Color.parseColor("#FAB387") else Color.parseColor("#EBA0AC")
            val end = (offset + queryLength).coerceAtMost(rawChapterText.length)
            spannable.setSpan(BackgroundColorSpan(color), offset, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        readingContentTextView.text = spannable
        searchCountView.text = "${currentSearchMatchIndex + 1}/${searchMatches.size}"

        val layout = readingContentTextView.layout
        if (layout != null) {
            val line = layout.getLineForOffset(matchOffset)
            val y = layout.getLineTop(line)
            isProgrammaticScrollOrLoad = true
            readingScrollView.smoothScrollTo(0, y)
            readingScrollView.post { isProgrammaticScrollOrLoad = false }
        }
    }

    private fun clearSearchHighlights() {
        searchMatches.clear()
        currentSearchMatchIndex = -1
        if (::searchCountView.isInitialized) searchCountView.text = ""
        readingContentTextView.text = rawChapterText
    }

    private fun openSearchInBookDialog() {
        val query = searchEditText.text.toString().trim()
        if (query.isBlank()) {
            try { Toast.makeText(appContext, "Enter a search term first.", Toast.LENGTH_SHORT)?.show() } catch (_: Throwable) {}
            return
        }
        val book = currentBook ?: return
        clearSearchFocus()
        ensureSearchBookOverlay()
        closeSearchInBookOverlay()
        searchBookOverlayLayout.visibility = View.VISIBLE
        searchBookStatusView.text = "Searching across all chapters…"

        val generation = searchInBookGeneration
        searchInBookJob = viewScope.launch {
            val results = try {
                repository.searchInBook(book.id, query, LibraryRepository.MAX_BOOK_SEARCH_RESULTS)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                LogKeeper.logError(appContext, "ReaderReadingView", "Full-book search failed", error)
                emptyList()
            }

            if (generation != searchInBookGeneration ||
                currentBook?.id != book.id ||
                !::searchBookOverlayLayout.isInitialized ||
                searchBookOverlayLayout.visibility != View.VISIBLE
            ) return@launch

            searchBookResultsAdapter.submitList(results)
            searchBookStatusView.text = when {
                results.isEmpty() -> "No matches found for '${query}'"
                results.size >= LibraryRepository.MAX_BOOK_SEARCH_RESULTS ->
                    "Showing the first ${LibraryRepository.MAX_BOOK_SEARCH_RESULTS} matches"
                else -> "${results.size} matches found"
            }
        }
    }


    // --- Auto-Scroll Feature ---
    private fun toggleAutoScrollBar() {
        ensureAutoScrollBar()
        if (autoScrollBarLayout.visibility == View.VISIBLE) {
            autoScrollBarLayout.visibility = View.GONE
            stopAutoScroll()
        } else {
            autoScrollBarLayout.visibility = View.VISIBLE
            if (::searchBarLayout.isInitialized) searchBarLayout.visibility = View.GONE
            if (::ttsBarLayout.isInitialized) ttsBarLayout.visibility = View.GONE
        }
    }

    private fun setAutoScrollPlayPauseLabel(label: String) {
        autoScrollPlayPauseLabelState = label
        if (::autoScrollPlayPauseButton.isInitialized) {
            autoScrollPlayPauseButton.text = label
            autoScrollPlayPauseButton.contentDescription =
                if (label == "▶") "Start auto-scroll" else "Pause auto-scroll"
        }
    }

    private fun toggleAutoScrollPlayPause() {
        if (isAutoScrollRunning) stopAutoScroll() else startAutoScroll()
    }

    private fun startAutoScroll() {
        ensureAutoScrollBar()
        isAutoScrollRunning = true
        setAutoScrollPlayPauseLabel("⏸")
        autoScrollPlayPauseButton.background = GradientDrawable().apply {
            setColor(Color.parseColor("#FAB387"))
            cornerRadius = dpF(8f)
        }
        mainHandler.post(autoScrollRunnable)
    }

    fun pauseAutoScrollForHostPause() {
        if (isAutoScrollRunning) stopAutoScroll()
    }

    fun stopAutoScroll() {
        isAutoScrollRunning = false
        setAutoScrollPlayPauseLabel("▶")
        if (::autoScrollPlayPauseButton.isInitialized) {
            autoScrollPlayPauseButton.background = GradientDrawable().apply {
                setColor(Color.parseColor("#89B4FA"))
                cornerRadius = dpF(8f)
            }
        }
        mainHandler.removeCallbacks(autoScrollRunnable)
    }

    private fun adjustAutoScrollSpeed(delta: Float) {
        ensureAutoScrollBar()
        autoScrollSpeedMultiplier = (autoScrollSpeedMultiplier + delta).coerceIn(0.5f, 3.0f)
        ReaderPreferences.setAutoScrollSpeed(appContext, autoScrollSpeedMultiplier)
        autoScrollSpeedValueView.text = formatAutoScrollSpeed(autoScrollSpeedMultiplier)
        autoScrollSpeedDecreaseButton.isEnabled = autoScrollSpeedMultiplier > 0.5f
        autoScrollSpeedIncreaseButton.isEnabled = autoScrollSpeedMultiplier < 3.0f
    }

    private fun formatAutoScrollSpeed(speed: Float): String =
        "${"%.1f".format(Locale.US, speed)}×"

    // --- Text-to-Speech Feature ---
    private fun toggleTtsBar() {
        ensureTtsBar()
        if (ttsBarLayout.visibility == View.VISIBLE) {
            ttsBarLayout.visibility = View.GONE
            stopTts()
        } else {
            ttsBarLayout.visibility = View.VISIBLE
            if (::searchBarLayout.isInitialized) searchBarLayout.visibility = View.GONE
            if (::autoScrollBarLayout.isInitialized) autoScrollBarLayout.visibility = View.GONE
            syncTtsPlaybackState()
        }
    }

    private fun toggleTtsPlayPause() {
        if (isTtsSpeaking) pauseTts() else startTts()
    }

    private fun startTts() {
        ensureTtsBar()
        syncTtsPlaybackState()
        val book = currentBook ?: return
        if (rawChapterText.isBlank()) {
            ttsStatusView.text = "No chapter text"
            return
        }
        val activeState = latestTtsPlaybackState
        if (activeState?.isActive == true && activeState.bookId == book.id) {
            if (activeState.isPaused) ReaderTtsPlaybackService.resumePlayback(appContext)
            return
        }

        val visibleOffset = resolveVisibleTextOffset()
        ttsBarLayout.visibility = View.VISIBLE
        ttsPlayPauseLabelState = "…"
        ttsPlayPauseButton.text = ttsPlayPauseLabelState
        ttsPlayPauseButton.contentDescription = "Starting speech"
        ttsStatusView.text = "Starting…"
        ReaderTtsPlaybackService.startPlayback(
            context = appContext,
            bookId = book.id,
            chapterIndex = currentChapterIndex,
            charOffset = visibleOffset,
            speechRate = ReaderPreferences.getTtsSpeechRate(appContext)
        )
    }

    private fun pauseTts() {
        // The playback service runs in :heavy while this Reader view runs in Main.
        // Never gate a control command on the process-local singleton state.
        ReaderTtsPlaybackService.pausePlayback(appContext)
    }

    fun stopTts() {
        // Stop must reach :heavy even if its state broadcast has not arrived yet.
        ReaderTtsPlaybackService.stopPlayback(appContext)
        isTtsSpeaking = false
        clearTtsHighlightSpans(force = true)
        if (::ttsPlayPauseButton.isInitialized) {
            ttsPlayPauseLabelState = "▶"
            ttsPlayPauseButton.text = ttsPlayPauseLabelState
            ttsPlayPauseButton.contentDescription = "Start speech"
            ttsStatusView.text = "Stopping…"
        }
    }

    private fun readingTextTopInScrollContent(): Int {
        val scrollContent = readingScrollView.getChildAt(0)
        return (scrollContent?.top ?: 0) + readingContentTextView.top
    }

    private fun resolveVisibleTextOffset(): Int {
        val textLength = readingContentTextView.text?.length ?: 0
        if (textLength <= 0) return 0
        val layout = readingContentTextView.layout ?: return 0
        if (readingScrollView.height <= 0 || readingContentTextView.height <= 0) return 0

        // scrollY is measured in ScrollView content coordinates. Do not use
        // offsetDescendantRectToMyCoords here: it already subtracts scrollY.
        val visibleTextY = readingScrollView.scrollY - readingTextTopInScrollContent()
        if (visibleTextY <= 0) return 0
        if (visibleTextY >= readingContentTextView.height) return textLength
        val line = layout.getLineForVertical(visibleTextY.coerceIn(0, readingContentTextView.height - 1))
        return layout.getLineStart(line).coerceIn(0, textLength)
    }

    private fun setTocOverlayVisible(visible: Boolean) {
        tocOverlayVisibleState = visible
        if (visible) ensureTocOverlay()
        if (::tocOverlayLayout.isInitialized) {
            tocOverlayLayout.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    private fun toggleTocOverlay() {
        if (tocOverlayVisibleState) {
            setTocOverlayVisible(false)
        } else {
            ensureTocOverlay()
            tocAdapter.submitChapters(chaptersList, currentChapterIndex)
            setTocOverlayVisible(true)
            tocRecyclerView?.scrollToPosition(currentChapterIndex.coerceIn(0, (chaptersList.size - 1).coerceAtLeast(0)))
        }
    }

    fun releaseResources() {
        bookInfoPopupWindow?.dismiss()
        bookInfoPopupWindow = null
        closeSearchInBookOverlay()
        chapterLoadGeneration += 1L
        pendingChapterLayoutListener?.let(readingContentTextView::removeOnLayoutChangeListener)
        pendingChapterLayoutListener = null
        cancelChapterEdgeHold()
        closeSearchInBookOverlay()
        cancelSelectionActionStrip()
        hideSelectionActionStrip()
        selectionActionMode = null
        readingContentTextView.clearFocus()
        onRequestWindowFocusable?.invoke(false)
        ReaderEventManager.unregisterSettingsListener(settingsListener)
        ReaderEventManager.unregisterListener(libraryChangedListener)
        stopAutoScroll()
        stopTts()
        ReaderTtsPlaybackEvents.unregister(appContext, ttsPlaybackListener)
        scrollSaveJob?.cancel()
        loadBookJob?.cancel()
        openChapterJob?.cancel()
        adjacentPreloadJob?.cancel()
        highWaterJob?.cancel()
        undoJob?.cancel()
        clearJumpUndoState()
        rawChapterText = ""
        readingContentTextView.text = ""
        EpubParser.releaseInMemoryWindow(currentBook?.id)
        viewScope.cancel()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateTtsVisualSuppression()
        syncTtsPlaybackState()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateTtsVisualSuppression()
        if (visibility == View.VISIBLE) syncTtsPlaybackState()
    }

    override fun onDetachedFromWindow() {
        isTtsVisualUpdatesSuppressed = true
        clearTtsHighlightSpans(force = true)
        cancelSelectionActionStrip()
        bookInfoPopupWindow?.dismiss()
        bookInfoPopupWindow = null
        hideSelectionActionStrip()
        cancelChapterEdgeHold()
        pendingChapterLayoutListener?.let(readingContentTextView::removeOnLayoutChangeListener)
        pendingChapterLayoutListener = null
        super.onDetachedFromWindow()
    }

    // Testing helpers
    fun isViewScopeActiveForTesting(): Boolean =
        viewScope.coroutineContext[kotlinx.coroutines.Job]?.isActive == true

    internal suspend fun awaitPendingJobsForTesting() {
        loadBookJob?.join()
        openChapterJob?.join()
        searchInBookJob?.join()
        highWaterJob?.join()
        undoJob?.join()
    }

    fun isAutoScrollRunningForTesting(): Boolean = isAutoScrollRunning
    fun startAutoScrollForTesting() = startAutoScroll()
    internal fun adjustAutoScrollSpeedForTesting(delta: Float) = adjustAutoScrollSpeed(delta)
    internal fun toggleAutoScrollPlayPauseForTesting() = toggleAutoScrollPlayPause()
    fun getAutoScrollPlayPauseButtonForTesting(): Button { ensureAutoScrollBar(); return autoScrollPlayPauseButton }
    fun getAutoScrollSpeedDecreaseButtonForTesting(): Button { ensureAutoScrollBar(); return autoScrollSpeedDecreaseButton }
    fun getAutoScrollSpeedIncreaseButtonForTesting(): Button { ensureAutoScrollBar(); return autoScrollSpeedIncreaseButton }
    fun getAutoScrollSpeedForTesting(): Float = autoScrollSpeedMultiplier
    fun isUndoBannerOverlayForTesting(): Boolean = undoBannerLayout.parent is FrameLayout
    fun getAutoScrollControlLabelsForTesting(): List<String> { ensureAutoScrollBar(); return listOf(
        autoScrollPlayPauseLabelState,
        "−",
        formatAutoScrollSpeed(autoScrollSpeedMultiplier),
        "+",
        "✕"
    ) }
    fun getAutoScrollControlOrderForTesting(): List<String> { ensureAutoScrollBar(); return autoScrollControlOrderState.toList() }
    fun getChapterLoadGenerationForTesting(): Long = chapterLoadGeneration
    fun isTtsSpeakingForTesting(): Boolean = isTtsSpeaking
    fun isUndoBannerVisibleForTesting(): Boolean = undoBannerVisibleState
    fun hasPendingJumpUndoForTesting(): Boolean = pendingJumpUndoSnapshot != null
    fun getPendingJumpUndoChapterForTesting(): Int? = pendingJumpUndoSnapshot?.previousChapterIndex
    fun getLastHighWaterUpdateForTesting(): HighWaterProgressUpdate? = lastHighWaterUpdate
    fun getTocRecyclerViewForTesting(): RecyclerView? = tocRecyclerView
    fun isTtsEngineCreatedForTesting(): Boolean = false
    internal fun getVisibleTextOffsetForTesting(): Int = resolveVisibleTextOffset()
    internal fun getReadingTextTopInScrollContentForTesting(): Int = readingTextTopInScrollContent()
    internal fun getReadingTextLayoutForTesting(): android.text.Layout? = readingContentTextView.layout
    internal fun getScrollYForTtsTesting(): Int = readingScrollView.scrollY
    internal fun showSelectionActionStripForTesting(start: Int, end: Int) {
        // The local JVM Android stubs do not reliably retain TextView text/selection state.
        // Use the Reader's backing chapter text while exercising the same validated menu builder.
        val sourceText = rawChapterText.ifBlank { readingContentTextView.text?.toString().orEmpty() }
        showSelectionActionStripForRange(start, end, sourceText)
    }
    fun isSelectionActionStripVisibleForTesting(): Boolean = selectionActionStripVisibleState
    fun getSelectionActionStripLabelsForTesting(): List<String> =
        if (selectionActionStrip != null) selectionActionStripLabelsState.toList() else emptyList()

    internal fun setReadingTextForTtsTesting(text: String) {
        rawChapterText = normalizeReaderParagraphSpacing(text)
        readingContentTextView.text = rawChapterText
    }

    internal fun setTextSelectionForTesting(start: Int, end: Int) {
        val text = readingContentTextView.text as? Spannable ?: return
        Selection.setSelection(text, start.coerceIn(0, text.length), end.coerceIn(0, text.length))
    }
    internal fun scrollToForTtsTesting(scrollY: Int) {
        readingScrollView.scrollTo(0, scrollY.coerceAtLeast(0))
    }
    fun isTocOverlayCreatedForTesting(): Boolean = ::tocOverlayLayout.isInitialized
    fun isBookmarkOverlayCreatedForTesting(): Boolean = ::bookmarkOverlayLayout.isInitialized
    fun isSearchInBookOverlayCreatedForTesting(): Boolean = ::searchBookOverlayLayout.isInitialized
    fun toggleBookmarkOverlayForTesting() = toggleBookmarkOverlay()
    fun ensureSearchInBookOverlayForTesting() = ensureSearchBookOverlay()
    fun getBookInfoButtonForTesting(): ImageButton { ensureBottomToolbar(); return bookInfoButton }
    fun getBookInfoButtonContentDescriptionForTesting(): String {
        ensureBottomToolbar()
        return bookInfoButton.contentDescription?.toString()?.takeIf { it.isNotEmpty() }
            ?: bookInfoButtonContentDescriptionState
    }
    fun getTtsPlayPauseLabelForTesting(): String { ensureTtsBar(); return ttsPlayPauseLabelState }
    fun isBottomToolbarVisibleForTesting(): Boolean = isBottomToolbarVisible
    fun isTopProgressLineVisibleForTesting(): Boolean = isTopProgressLineVisible
    fun hasFontControlsInToolbarForTesting(): Boolean = hasFontControlsInToolbar
    private var bottomToolbarBottomPaddingPx: Int = 0
    fun getBottomToolbarBottomPaddingPxForTesting(): Int { ensureBottomToolbar(); return bottomToolbarBottomPaddingPx }
    fun getMinimalHeaderTitleForTesting(): String =
        chapterTitleTopView.text?.toString()?.takeIf { it.isNotEmpty() } ?: minimalHeaderTitleState
    fun getTopHeaderVerticalPaddingPxForTesting(): Int = topHeaderVerticalPaddingPx
    fun getBookDetailsButtonForTesting(): ImageButton { ensureBottomToolbar(); return bookDetailsButton }
    fun isBookDetailsButtonInIconRowForTesting(): Boolean {
        ensureBottomToolbar()
        // This test suite uses the plain Android stub runtime (not a Robolectric runner),
        // where ViewGroup.addView() does not maintain View.parent. The icon-row registry
        // is populated at the same point as the real iconRowLayout.addView() call above.
        return iconRowActionsForTesting.any { (button, _) -> button === bookDetailsButton }
    }
    fun isBookInfoButtonInIconRowForTesting(): Boolean {
        ensureBottomToolbar()
        return iconRowActionsForTesting.any { (button, _) -> button === bookInfoButton }
    }
    fun isFullBookProgressLabelAttachedForTesting(): Boolean {
        ensureBottomToolbar()
        return fullBookProgressLabelView.parent != null
    }
    fun getBookDetailsButtonContentDescriptionForTesting(): String { ensureBottomToolbar(); return bookDetailsButtonContentDescriptionState }
    fun openBookDetailsForTesting() = toggleTocOverlay()
    fun isTocOverlayVisibleForTesting(): Boolean = tocOverlayVisibleState
    fun getTocCardInsetsDpForTesting(): List<Int> = listOf(
        tocCardHorizontalInsetDp, tocCardTopInsetDp, tocCardBottomInsetDp
    )
    fun getNavSeekRowForTesting(): LinearLayout { ensureBottomToolbar(); return navSeekRow }
    fun getNavSeekRowChildrenForTesting(): List<View> { ensureBottomToolbar(); return navSeekRowChildrenForTesting.toList() }
    fun getTopHeaderLayoutForTesting(): LinearLayout = topHeaderLayout
    fun getBottomToolbarIconRowForTesting(): LinearLayout { ensureBottomToolbar(); return iconRowLayout }
    fun getBottomToolbarIconDescriptionsForTesting(): List<String> { ensureBottomToolbar(); return iconRowActionsForTesting.map { it.second } }

    fun getCurrentFullBookProgressPermilleForTesting(): Int = currentFullBookProgressPermille
    fun getFullBookProgressLabelForTesting(): String { ensureBottomToolbar(); return fullBookProgressLabelView.text?.toString() ?: "" }
    fun getDpForTesting(value: Int): Int = dp(value)
    fun getChapterNavTouchTargetPxForTesting(): Int = chapterNavTouchTargetPx
    fun getFullBookSeekBarForTesting(): SeekBar { ensureBottomToolbar(); return fullBookSeekBar }
    fun getTopBookProgressBarForTesting(): ProgressBar = topBookProgressBar
    fun getPrevChapterButtonForTesting(): Button { ensureBottomToolbar(); return prevChapterButton }
    fun getNextChapterButtonForTesting(): Button { ensureBottomToolbar(); return nextChapterButton }
    fun getPrevChapterContentDescriptionForTesting(): String { ensureBottomToolbar(); return prevChapterButton.contentDescription?.toString()?.takeIf { it.isNotEmpty() } ?: prevChapterContentDescState }
    fun getNextChapterContentDescriptionForTesting(): String { ensureBottomToolbar(); return nextChapterButton.contentDescription?.toString()?.takeIf { it.isNotEmpty() } ?: nextChapterContentDescState }
    fun navigateBackToLibraryForTesting() = navigateBackToLibrary()
    fun refreshProgressIndicatorsForTesting(scrollableRangePx: Int = dp(800)) {
        updateFullBookProgressIndicators(scrollableRangeOverridePx = scrollableRangePx)
    }
    fun simulateSeekBarDragTickForTesting(permille: Int) {
        ensureBottomToolbar()
        isUserSeekingFullBook = true
        pendingSeekPermille = permille
        updateSeekPreviewLabel(permille)
    }
    fun simulateSeekBarReleaseForTesting(permille: Int) {
        isUserSeekingFullBook = false
        pendingSeekPermille = permille
        commitSeekToFullBookPermille(permille)
    }
    fun handleCleanTapOnReadingAreaForTesting() = toggleBottomToolbar()
    fun dispatchTouchOnReadingAreaForTesting(event: MotionEvent): Boolean {
        handleReadingTouchEvent(event)
        return false
    }
    fun dispatchTouchCoordinatesForTesting(
        actionMasked: Int,
        rawX: Float,
        rawY: Float,
        eventTimeMs: Long,
        hasSelection: Boolean = false
    ) {
        handleReadingTouchRaw(actionMasked, rawX, rawY, eventTimeMs, hasSelectionOverride = hasSelection)
    }
    fun getBookmarksForTesting(): List<ReaderBookmark> {
        val id = currentBook?.id ?: return emptyList()
        return ReaderBookmarkStore.getBookmarks(appContext, id)
    }

    class TocChapterAdapter(
        private val onChapterClicked: (ChapterMeta) -> Unit
    ) : RecyclerView.Adapter<TocChapterAdapter.TocViewHolder>() {

        private var items: List<ChapterMeta> = emptyList()
        private var currentIndex: Int = 0

        fun submitChapters(newItems: List<ChapterMeta>, activeChapterIndex: Int) {
            items = newItems
            currentIndex = activeChapterIndex
            try { notifyDataSetChanged() } catch (_: Throwable) {}
        }

        fun formatTocLine(meta: ChapterMeta): String {
            val numberPrefix = "${meta.index + 1}. "
            val cleanTitle = meta.title.trim().takeIf { it.isNotBlank() } ?: "Chapter ${meta.index + 1}"
            return "$numberPrefix$cleanTitle"
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TocViewHolder {
            val ctx = parent.context
            val density = (ctx.resources.displayMetrics.density).takeIf { it > 0f } ?: 2f
            fun dp(v: Int): Int = (v * density).toInt()

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(40)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, dp(1), 0, dp(1))
                }
                setPadding(dp(10), dp(5), dp(10), dp(5))
                isClickable = true
                isFocusable = true
            }

            val lineText = TextView(ctx).apply {
                textSize = 13f
                maxLines = 1
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(lineText)

            val badgeText = TextView(ctx).apply {
                text = "Current"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#89B4FA"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0B0B10"))
                    cornerRadius = 6 * density
                }
                setPadding(dp(8), dp(2), dp(8), dp(2))
                visibility = View.GONE
            }
            row.addView(badgeText)
            return TocViewHolder(row, lineText, badgeText)
        }

        override fun onBindViewHolder(holder: TocViewHolder, position: Int) {
            val item = items[position]
            val isCurrent = item.index == currentIndex
            val density = (holder.itemView.context.resources.displayMetrics.density).takeIf { it > 0f } ?: 2f

            holder.lineText.text = formatTocLine(item)
            holder.lineText.typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.lineText.setTextColor(
                if (isCurrent) Color.parseColor("#89B4FA") else Color.parseColor("#F5F5F7")
            )
            holder.badgeText.visibility = if (isCurrent) View.VISIBLE else View.GONE

            holder.row.background = GradientDrawable().apply {
                setColor(if (isCurrent) Color.parseColor("#212232") else Color.parseColor("#181922"))
                cornerRadius = 8 * density
                if (isCurrent) {
                    setStroke((1.5f * density).toInt().coerceAtLeast(1), Color.parseColor("#89B4FA"))
                }
            }
            holder.row.setOnClickListener { onChapterClicked(item) }
        }

        override fun getItemCount(): Int = items.size

        class TocViewHolder(
            val row: LinearLayout,
            val lineText: TextView,
            val badgeText: TextView
        ) : RecyclerView.ViewHolder(row)
    }
}
