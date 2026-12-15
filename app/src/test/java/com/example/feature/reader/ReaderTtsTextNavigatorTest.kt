package com.example.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderTtsTextNavigatorTest {

    @Test
    fun longParagraphsAreSplitAtWordBoundariesAndKeepExactSourceOffsets() {
        val source = "alpha beta gamma delta ".repeat(35).trim()
        val chunks = ReaderTtsTextNavigator.createChunks(source, maxUtteranceChars = 128)

        assertTrue(chunks.size > 1)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.length <= 128)
            assertEquals(chunk.text, source.substring(chunk.startOffset, chunk.endOffset))
        }
        assertEquals(
            source.replace(Regex("\\s+"), " "),
            chunks.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ")
        )
    }

    @Test
    fun visibleCharacterOffsetResolvesInsideTheCorrectChunk() {
        val source = "Opening paragraph.\nThe visible sentence begins here."
        val chunks = ReaderTtsTextNavigator.createChunks(source)
        val visibleOffset = source.indexOf("visible") + 3

        val position = ReaderTtsTextNavigator.resolvePosition(chunks, visibleOffset)
        val chunk = chunks[position.chunkIndex]

        assertEquals(visibleOffset, chunk.startOffset + position.offsetWithinChunk)
        assertEquals("ible", chunk.text.substring(position.offsetWithinChunk).take(4))
    }

    @Test
    fun offsetInWhitespaceAdvancesToNextSpokenChunk() {
        val source = "First paragraph\n\nSecond paragraph"
        val chunks = ReaderTtsTextNavigator.createChunks(source)
        val secondParagraphOffset = source.indexOf("Second")

        val position = ReaderTtsTextNavigator.resolvePosition(chunks, secondParagraphOffset + 2)
        val chunk = chunks[position.chunkIndex]

        assertEquals("Second paragraph", chunk.text)
        assertEquals(2, position.offsetWithinChunk)
    }

    @Test
    fun offsetAtChapterEndReturnsTerminalPosition() {
        val chunks = ReaderTtsTextNavigator.createChunks("One paragraph.\nAnother paragraph.")
        val position = ReaderTtsTextNavigator.resolvePosition(chunks, "One paragraph.\nAnother paragraph.".length)

        assertEquals(chunks.size, position.chunkIndex)
        assertEquals(0, position.offsetWithinChunk)
    }

    @Test
    fun readerStartsTtsAtTheFirstVisibleTextLineAfterScrolling() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val view = ReaderReadingView(context, onBackToLibrary = {})
        val source = (1..90).joinToString("\n") { index ->
            "Paragraph $index contains enough words to wrap across the Reader text column."
        }

        try {
            view.setReadingTextForTtsTesting(source)
            val width = android.view.View.MeasureSpec.makeMeasureSpec(360, android.view.View.MeasureSpec.EXACTLY)
            val height = android.view.View.MeasureSpec.makeMeasureSpec(640, android.view.View.MeasureSpec.EXACTLY)
            view.measure(width, height)
            view.layout(0, 0, 360, 640)
            view.scrollToForTtsTesting(320)

            val visibleOffset = view.getVisibleTextOffsetForTesting()
            val layout = view.getReadingTextLayoutForTesting()!!
            val visibleTextY = (
                view.getScrollYForTtsTesting() - view.getReadingTextTopInScrollContentForTesting()
            ).coerceIn(0, view.getReadingTextLayoutForTesting()!!.height)
            val expectedLine = layout.getLineForVertical(visibleTextY)
            val expectedOffset = layout.getLineStart(expectedLine)
            assertEquals(
                "TTS must start at the first line actually visible in the TextView, not a double-scrolled offset",
                expectedOffset,
                visibleOffset
            )
            assertTrue("TTS should not restart at chapter offset zero after scrolling", visibleOffset > 0)
            assertTrue("Visible offset must remain inside the chapter text", visibleOffset < source.length)
        } finally {
            view.releaseResources()
        }
    }

    @Test
    fun selectionStripAppearsAfterTouchUpEvenWhenActionModeHasAlreadyEnded() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val view = ReaderReadingView(context, onBackToLibrary = {})
        try {
            view.setReadingTextForTtsTesting("Select this passage and show the custom Reader actions.")
            val width = android.view.View.MeasureSpec.makeMeasureSpec(360, android.view.View.MeasureSpec.EXACTLY)
            val height = android.view.View.MeasureSpec.makeMeasureSpec(640, android.view.View.MeasureSpec.EXACTLY)
            view.measure(width, height)
            view.layout(0, 0, 360, 640)
            view.setTextSelectionForTesting(0, 6)

            view.dispatchTouchCoordinatesForTesting(
                actionMasked = android.view.MotionEvent.ACTION_UP,
                rawX = 40f,
                rawY = 40f,
                eventTimeMs = System.currentTimeMillis(),
                hasSelection = true
            )
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(60, java.util.concurrent.TimeUnit.MILLISECONDS)

            assertTrue(
                "Selection menu must be based on the settled TextView selection, not a live ActionMode",
                view.isSelectionActionStripVisibleForTesting()
            )
            assertEquals(
                listOf("Copy", "Share", "Bookmark", "Dictionary", "Close"),
                view.getSelectionActionStripLabelsForTesting()
            )
        } finally {
            view.releaseResources()
        }
    }

    private class RecordingServiceContext(base: android.content.Context) :
        android.content.ContextWrapper(base) {
        val startedServices = mutableListOf<android.content.Intent>()

        override fun getApplicationContext(): android.content.Context = this

        override fun startService(service: android.content.Intent): android.content.ComponentName? {
            startedServices += android.content.Intent(service)
            return android.content.ComponentName(packageName, ReaderTtsPlaybackService::class.java.name)
        }
    }

    @Test
    fun pauseAndStopCommandsAreDispatchedEvenWithoutLocalPlaybackState() {
        val base = org.robolectric.RuntimeEnvironment.getApplication()
        val context = RecordingServiceContext(base)
        ReaderTtsPlaybackEvents.publish(null)

        ReaderTtsPlaybackService.pausePlayback(context)
        ReaderTtsPlaybackService.stopPlayback(context)

        val actions = context.startedServices.mapNotNull { it.action }
        assertEquals(2, actions.size)
        assertTrue(actions.any { it.endsWith(".PAUSE") })
        assertTrue(actions.any { it.endsWith(".STOP") })
    }

    @Test
    fun playbackStateIntentRoundTripsPlaybackAndWordRangeAcrossProcesses() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val state = ReaderTtsPlaybackState(
            bookId = 19,
            chapterIndex = 4,
            chapterCount = 28,
            bookTitle = "Bridge Test",
            chapterTitle = "Chapter Five",
            charOffset = 812,
            rangeStart = 812,
            rangeEnd = 818,
            chunkStartOffset = 760,
            chunkEndOffset = 940,
            chunkIndex = 3,
            chunkCount = 9,
            isActive = true,
            isPlaying = true,
            isPaused = false,
            status = "Speaking",
            chapterCompleted = false
        )

        val intent = ReaderTtsPlaybackEvents.createStateIntent(context, state)
        val decoded = ReaderTtsPlaybackEvents.readStateIntent(intent)

        assertEquals(context.packageName, intent.getPackage())
        assertEquals(state, decoded)
    }

    @Test
    fun mainProcessReceiverAcceptsPlaybackBroadcastFromHeavyService() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        ReaderTtsPlaybackEvents.publish(null)
        val received = mutableListOf<ReaderTtsPlaybackState?>()
        val listener: (ReaderTtsPlaybackState?) -> Unit = { received += it }
        val state = ReaderTtsPlaybackState(
            bookId = 23,
            chapterIndex = 1,
            chapterCount = 7,
            bookTitle = "Remote State",
            chapterTitle = "Chapter Two",
            charOffset = 145,
            rangeStart = 145,
            rangeEnd = 151,
            chunkStartOffset = 120,
            chunkEndOffset = 220,
            chunkIndex = 1,
            chunkCount = 5,
            isActive = true,
            isPlaying = true,
            isPaused = false,
            status = "Speaking"
        )

        try {
            ReaderTtsPlaybackEvents.register(context, listener)
            ReaderTtsPlaybackEvents.broadcastState(context, state)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

            assertEquals(state, received.last())
            assertEquals(state, ReaderTtsPlaybackEvents.currentState)
        } finally {
            ReaderTtsPlaybackEvents.unregister(context, listener)
            ReaderTtsPlaybackEvents.publish(null)
        }
    }

    @Test
    fun playbackStateIsImmediatelyAvailableWhenReaderReattaches() {
        ReaderTtsPlaybackEvents.publish(null)
        val received = mutableListOf<ReaderTtsPlaybackState?>()
        val listener: (ReaderTtsPlaybackState?) -> Unit = { received += it }
        val state = ReaderTtsPlaybackState(
            bookId = 7,
            chapterIndex = 3,
            chapterCount = 12,
            bookTitle = "Test book",
            chapterTitle = "Chapter 4",
            charOffset = 240,
            rangeStart = 240,
            rangeEnd = 246,
            chunkStartOffset = 200,
            chunkEndOffset = 280,
            chunkIndex = 2,
            chunkCount = 8,
            isActive = true,
            isPlaying = true,
            isPaused = false,
            status = "Speaking"
        )

        ReaderTtsPlaybackEvents.publish(state)
        ReaderTtsPlaybackEvents.register(listener)

        assertTrue(received.isNotEmpty())
        assertSame(state, received.last())
        assertSame(state, ReaderTtsPlaybackEvents.currentState)

        ReaderTtsPlaybackEvents.unregister(listener)
        ReaderTtsPlaybackEvents.publish(null)
        assertFalse(received.last() === ReaderTtsPlaybackEvents.currentState)
    }
}
