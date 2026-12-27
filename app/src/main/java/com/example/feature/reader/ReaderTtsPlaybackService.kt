package com.example.feature.reader

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.view.KeyEvent
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.core.LogKeeper
import com.example.data.EpubBook
import com.example.data.LibraryRepository
import eu.faircode.netguard.ShieldNotificationFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale


/** Maps only single media-button presses to Reader TTS transport commands. */
internal enum class ReaderTtsMediaButtonCommand {
    TOGGLE,
    PLAY,
    PAUSE,
    IGNORE
}

internal object ReaderTtsMediaButtonPolicy {
    fun command(keyCode: Int, action: Int, repeatCount: Int): ReaderTtsMediaButtonCommand? {
        val supported = keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
        if (!supported) return null
        if (action != KeyEvent.ACTION_DOWN || repeatCount > 0) {
            return ReaderTtsMediaButtonCommand.IGNORE
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK -> ReaderTtsMediaButtonCommand.TOGGLE
            KeyEvent.KEYCODE_MEDIA_PLAY -> ReaderTtsMediaButtonCommand.PLAY
            KeyEvent.KEYCODE_MEDIA_PAUSE -> ReaderTtsMediaButtonCommand.PAUSE
            else -> null
        }
    }
}

/**
 * Playback state model for the Reader UI and the independent :heavy playback service.
 * The in-memory event bus is process-local; package-scoped broadcasts bridge the two processes.
 */
internal data class ReaderTtsPlaybackState(
    val bookId: Int,
    val chapterIndex: Int,
    val chapterCount: Int,
    val bookTitle: String,
    val chapterTitle: String,
    val charOffset: Int,
    val rangeStart: Int,
    val rangeEnd: Int,
    val chunkStartOffset: Int,
    val chunkEndOffset: Int,
    val chunkIndex: Int,
    val chunkCount: Int,
    val isActive: Boolean,
    val isPlaying: Boolean,
    val isPaused: Boolean,
    val status: String,
    val chapterCompleted: Boolean = false
)

internal object ReaderTtsPlaybackEvents {
    const val ACTION_STATE_CHANGED = "shura.el.viabhronicat.reader.tts.STATE_CHANGED"
    const val ACTION_QUERY_STATE = "shura.el.viabhronicat.reader.tts.QUERY_STATE"

    private const val EXTRA_HAS_STATE = "reader_tts_has_state"
    private const val EXTRA_BOOK_ID = "reader_tts_book_id"
    private const val EXTRA_CHAPTER_INDEX = "reader_tts_chapter_index"
    private const val EXTRA_CHAPTER_COUNT = "reader_tts_chapter_count"
    private const val EXTRA_BOOK_TITLE = "reader_tts_book_title"
    private const val EXTRA_CHAPTER_TITLE = "reader_tts_chapter_title"
    private const val EXTRA_CHAR_OFFSET = "reader_tts_char_offset"
    private const val EXTRA_RANGE_START = "reader_tts_range_start"
    private const val EXTRA_RANGE_END = "reader_tts_range_end"
    private const val EXTRA_CHUNK_START = "reader_tts_chunk_start"
    private const val EXTRA_CHUNK_END = "reader_tts_chunk_end"
    private const val EXTRA_CHUNK_INDEX = "reader_tts_chunk_index"
    private const val EXTRA_CHUNK_COUNT = "reader_tts_chunk_count"
    private const val EXTRA_IS_ACTIVE = "reader_tts_is_active"
    private const val EXTRA_IS_PLAYING = "reader_tts_is_playing"
    private const val EXTRA_IS_PAUSED = "reader_tts_is_paused"
    private const val EXTRA_STATUS = "reader_tts_status"
    private const val EXTRA_CHAPTER_COMPLETED = "reader_tts_chapter_completed"

    private val listeners = LinkedHashSet<(ReaderTtsPlaybackState?) -> Unit>()
    private var stateReceiver: BroadcastReceiver? = null
    private var stateReceiverContext: Context? = null

    @Volatile
    var currentState: ReaderTtsPlaybackState? = null
        private set

    fun register(listener: (ReaderTtsPlaybackState?) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
        listener(currentState)
    }

    /**
     * Reader UI runs in the app's Main process while playback runs in :heavy.
     * A Kotlin singleton is process-local, so this receiver is the explicit state bridge.
     */
    fun register(context: Context, listener: (ReaderTtsPlaybackState?) -> Unit) {
        register(listener)
        val appContext = context.applicationContext
        synchronized(listeners) {
            if (stateReceiver == null) {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (intent?.action != ACTION_STATE_CHANGED) return
                        publish(readStateIntent(intent))
                    }
                }
                val registered = runCatching {
                    ContextCompat.registerReceiver(
                        appContext,
                        receiver,
                        IntentFilter(ACTION_STATE_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                }.isSuccess
                if (registered) {
                    stateReceiver = receiver
                    stateReceiverContext = appContext
                }
            }
        }
        requestCurrentState(appContext)
    }

    fun unregister(listener: (ReaderTtsPlaybackState?) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    fun unregister(context: Context, listener: (ReaderTtsPlaybackState?) -> Unit) {
        unregister(listener)
        val toRemove = synchronized(listeners) {
            if (listeners.isEmpty()) {
                val receiver = stateReceiver
                val receiverContext = stateReceiverContext
                stateReceiver = null
                stateReceiverContext = null
                if (receiver != null && receiverContext != null) receiver to receiverContext else null
            } else {
                null
            }
        }
        toRemove?.let { (receiver, receiverContext) ->
            runCatching { receiverContext.unregisterReceiver(receiver) }
        }
    }

    fun requestCurrentState(context: Context) {
        runCatching {
            context.applicationContext.sendBroadcast(
                Intent(ACTION_QUERY_STATE).setPackage(context.packageName)
            )
        }
    }

    fun broadcastState(context: Context, state: ReaderTtsPlaybackState?) {
        runCatching {
            context.applicationContext.sendBroadcast(createStateIntent(context, state))
        }
    }

    internal fun createStateIntent(context: Context, state: ReaderTtsPlaybackState?): Intent {
        return Intent(ACTION_STATE_CHANGED).setPackage(context.packageName).apply {
            putExtra(EXTRA_HAS_STATE, state != null)
            if (state != null) {
                putExtra(EXTRA_BOOK_ID, state.bookId)
                putExtra(EXTRA_CHAPTER_INDEX, state.chapterIndex)
                putExtra(EXTRA_CHAPTER_COUNT, state.chapterCount)
                putExtra(EXTRA_BOOK_TITLE, state.bookTitle)
                putExtra(EXTRA_CHAPTER_TITLE, state.chapterTitle)
                putExtra(EXTRA_CHAR_OFFSET, state.charOffset)
                putExtra(EXTRA_RANGE_START, state.rangeStart)
                putExtra(EXTRA_RANGE_END, state.rangeEnd)
                putExtra(EXTRA_CHUNK_START, state.chunkStartOffset)
                putExtra(EXTRA_CHUNK_END, state.chunkEndOffset)
                putExtra(EXTRA_CHUNK_INDEX, state.chunkIndex)
                putExtra(EXTRA_CHUNK_COUNT, state.chunkCount)
                putExtra(EXTRA_IS_ACTIVE, state.isActive)
                putExtra(EXTRA_IS_PLAYING, state.isPlaying)
                putExtra(EXTRA_IS_PAUSED, state.isPaused)
                putExtra(EXTRA_STATUS, state.status)
                putExtra(EXTRA_CHAPTER_COMPLETED, state.chapterCompleted)
            }
        }
    }

    internal fun readStateIntent(intent: Intent): ReaderTtsPlaybackState? {
        if (!intent.getBooleanExtra(EXTRA_HAS_STATE, false)) return null
        return ReaderTtsPlaybackState(
            bookId = intent.getIntExtra(EXTRA_BOOK_ID, -1),
            chapterIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0),
            chapterCount = intent.getIntExtra(EXTRA_CHAPTER_COUNT, 0),
            bookTitle = intent.getStringExtra(EXTRA_BOOK_TITLE).orEmpty(),
            chapterTitle = intent.getStringExtra(EXTRA_CHAPTER_TITLE).orEmpty(),
            charOffset = intent.getIntExtra(EXTRA_CHAR_OFFSET, 0),
            rangeStart = intent.getIntExtra(EXTRA_RANGE_START, -1),
            rangeEnd = intent.getIntExtra(EXTRA_RANGE_END, -1),
            chunkStartOffset = intent.getIntExtra(EXTRA_CHUNK_START, 0),
            chunkEndOffset = intent.getIntExtra(EXTRA_CHUNK_END, 0),
            chunkIndex = intent.getIntExtra(EXTRA_CHUNK_INDEX, 0),
            chunkCount = intent.getIntExtra(EXTRA_CHUNK_COUNT, 0),
            isActive = intent.getBooleanExtra(EXTRA_IS_ACTIVE, false),
            isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false),
            isPaused = intent.getBooleanExtra(EXTRA_IS_PAUSED, false),
            status = intent.getStringExtra(EXTRA_STATUS).orEmpty(),
            chapterCompleted = intent.getBooleanExtra(EXTRA_CHAPTER_COMPLETED, false)
        )
    }

    fun publish(state: ReaderTtsPlaybackState?) {
        currentState = state
        val copy = synchronized(listeners) { listeners.toList() }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            copy.forEach { listener -> runCatching { listener(state) } }
        } else {
            Handler(Looper.getMainLooper()).post {
                copy.forEach { listener -> runCatching { listener(state) } }
            }
        }
    }
}

/**
 * Owns Android TextToSpeech independently of ReaderReadingView.
 *
 * Starting speech from the visible Reader creates a media-playback foreground service in :heavy.
 * Reader UI lives in Main, so state is sent back through package-scoped broadcasts. Folding the
 * floating Reader therefore cannot destroy the TTS engine.
 * The service loads chapters itself, advances across chapter boundaries, and publishes source
 * character offsets so a reattached Reader can restore the current spoken word.
 */
class ReaderTtsPlaybackService : Service() {

    companion object {
        private const val ACTION_START = "com.example.reader.tts.START"
        private const val ACTION_PAUSE = "com.example.reader.tts.PAUSE"
        private const val ACTION_RESUME = "com.example.reader.tts.RESUME"
        private const val ACTION_STOP = "com.example.reader.tts.STOP"
        private const val ACTION_SEEK_CHAPTER = "com.example.reader.tts.SEEK_CHAPTER"
        private const val ACTION_SET_RATE = "com.example.reader.tts.SET_RATE"

        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_CHAPTER_INDEX = "chapter_index"
        private const val EXTRA_CHAR_OFFSET = "char_offset"
        private const val EXTRA_SPEECH_RATE = "speech_rate"


        fun startPlayback(
            context: Context,
            bookId: Int,
            chapterIndex: Int,
            charOffset: Int,
            speechRate: Float
        ) {
            if (bookId <= 0) return
            val intent = Intent(context, ReaderTtsPlaybackService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_BOOK_ID, bookId)
                putExtra(EXTRA_CHAPTER_INDEX, chapterIndex.coerceAtLeast(0))
                putExtra(EXTRA_CHAR_OFFSET, charOffset.coerceAtLeast(0))
                putExtra(EXTRA_SPEECH_RATE, speechRate.coerceIn(0.5f, 2f))
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (error: IllegalStateException) {
                LogKeeper.logError(context, "ReaderTtsPlaybackService", "Background playback start was not allowed", error)
                publishStartFailure(bookId, chapterIndex, charOffset, "Background playback unavailable")
            } catch (error: SecurityException) {
                LogKeeper.logError(context, "ReaderTtsPlaybackService", "Background playback permission was denied", error)
                publishStartFailure(bookId, chapterIndex, charOffset, "Background playback permission denied")
            }
        }

        private fun publishStartFailure(
            bookId: Int,
            chapterIndex: Int,
            charOffset: Int,
            status: String
        ) {
            ReaderTtsPlaybackEvents.publish(
                ReaderTtsPlaybackState(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    chapterCount = 0,
                    bookTitle = "",
                    chapterTitle = "",
                    charOffset = charOffset,
                    rangeStart = -1,
                    rangeEnd = -1,
                    chunkStartOffset = charOffset,
                    chunkEndOffset = charOffset,
                    chunkIndex = 0,
                    chunkCount = 0,
                    isActive = false,
                    isPlaying = false,
                    isPaused = false,
                    status = status
                )
            )
        }

        fun pausePlayback(context: Context) = sendCommand(context, ACTION_PAUSE)

        fun resumePlayback(context: Context) = sendCommand(context, ACTION_RESUME)

        fun stopPlayback(context: Context) = sendCommand(context, ACTION_STOP)

        fun seekToChapter(context: Context, bookId: Int, chapterIndex: Int) {
            val state = ReaderTtsPlaybackEvents.currentState ?: return
            if (!state.isActive || state.bookId != bookId) return
            sendCommand(context, ACTION_SEEK_CHAPTER) {
                putExtra(EXTRA_BOOK_ID, bookId)
                putExtra(EXTRA_CHAPTER_INDEX, chapterIndex.coerceAtLeast(0))
            }
        }

        fun updateSpeechRate(context: Context, speechRate: Float) {
            val state = ReaderTtsPlaybackEvents.currentState ?: return
            if (!state.isActive) return
            sendCommand(context, ACTION_SET_RATE) {
                putExtra(EXTRA_SPEECH_RATE, speechRate.coerceIn(0.5f, 2f))
            }
        }

        private fun sendCommand(
            context: Context,
            action: String,
            extras: Intent.() -> Unit = {}
        ) {
            try {
                val intent = Intent(context, ReaderTtsPlaybackService::class.java).apply {
                    this.action = action
                    extras()
                }
                context.applicationContext.startService(intent)
            } catch (error: IllegalStateException) {
                runCatching {
                    LogKeeper.logError(context, "ReaderTtsPlaybackService", "Could not send playback command", error)
                }
            } catch (error: SecurityException) {
                runCatching {
                    LogKeeper.logError(context, "ReaderTtsPlaybackService", "Playback command was blocked", error)
                }
            } catch (error: RuntimeException) {
                // A Reader may be torn down from a test/fallback Context without a running service.
                // Command dispatch must never crash Reader release or window-close cleanup.
                runCatching {
                    LogKeeper.logError(context, "ReaderTtsPlaybackService", "Playback command dispatch failed", error)
                }
            }
        }
    }

    private data class LoadedChapter(
        val book: EpubBook,
        val chapterTitle: String,
        val chapterCount: Int,
        val text: String
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null
    private var isChapterLoading = false
    private var chapterGeneration = 0L
    private var textToSpeech: TextToSpeech? = null
    private var isTtsInitialized = false
    private var ttsEngineGeneration = 0
    private var utteranceSequence = 0L
    private var activeUtteranceId: String? = null
    private var isForeground = false

    private var currentBookId = -1
    private var currentBookTitle = ""
    private var currentChapterIndex = 0
    private var currentChapterTitle = ""
    private var currentChapterCount = 0
    private var chunks: List<ReaderTtsChunk> = emptyList()
    private var chunkIndex = 0
    private var chunkOffset = 0
    private var utteranceStartOffset = 0
    private var currentCharOffset = 0
    private var currentRangeStart = -1
    private var currentRangeEnd = -1
    private var speechRate = 1f
    private var isActive = false
    private var isPlaying = false
    private var isPaused = false
    private var lastPlaybackState: ReaderTtsPlaybackState? = null
    private var stateQueryReceiver: BroadcastReceiver? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == ReaderTtsPlaybackEvents.ACTION_QUERY_STATE) {
                    ReaderTtsPlaybackEvents.broadcastState(this@ReaderTtsPlaybackService, lastPlaybackState)
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(ReaderTtsPlaybackEvents.ACTION_QUERY_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        stateQueryReceiver = receiver
        createMediaSession()
        LogKeeper.log(this, "ReaderTtsPlaybackService", "Playback service created")
        LogKeeper.recordComponentState(this, "ReaderTTS", "SERVICE_CREATED")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = intent ?: run {
            if (!isActive) stopSelf(startId)
            return START_NOT_STICKY
        }
        when (command.action) {
            ACTION_START -> {
                handleStart(command)
                if (isActive && !ensureForeground()) return START_NOT_STICKY
            }
            ACTION_PAUSE -> if (isActive) pauseInternal() else stopSelf(startId)
            ACTION_RESUME -> if (isActive) resumeInternal() else stopSelf(startId)
            ACTION_STOP -> stopInternal("Stopped")
            ACTION_SEEK_CHAPTER -> {
                val bookId = command.getIntExtra(EXTRA_BOOK_ID, -1)
                val targetChapter = command.getIntExtra(EXTRA_CHAPTER_INDEX, -1)
                if (isActive && bookId == currentBookId && targetChapter >= 0) {
                    loadChapter(bookId, targetChapter, 0, shouldPlay = isPlaying)
                } else if (!isActive) {
                    stopSelf(startId)
                }
            }
            ACTION_SET_RATE -> {
                if (isActive) {
                    speechRate = command.getFloatExtra(EXTRA_SPEECH_RATE, speechRate).coerceIn(0.5f, 2f)
                    textToSpeech?.setSpeechRate(speechRate)
                } else {
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val bookId = intent.getIntExtra(EXTRA_BOOK_ID, -1)
        if (bookId <= 0) {
            stopInternal("No book selected")
            return
        }
        speechRate = intent.getFloatExtra(EXTRA_SPEECH_RATE, 1f).coerceIn(0.5f, 2f)
        isActive = true
        isPlaying = true
        isPaused = false
        activateMediaSession()
        currentBookId = bookId
        currentBookTitle = ""
        currentChapterIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0).coerceAtLeast(0)
        currentChapterTitle = ""
        currentChapterCount = 0
        activeUtteranceId = null
        textToSpeech?.stop()
        loadChapter(
            bookId = bookId,
            chapterIndex = currentChapterIndex,
            charOffset = intent.getIntExtra(EXTRA_CHAR_OFFSET, 0).coerceAtLeast(0),
            shouldPlay = true
        )
    }

    private fun loadChapter(
        bookId: Int,
        chapterIndex: Int,
        charOffset: Int,
        shouldPlay: Boolean
    ) {
        val generation = ++chapterGeneration
        loadJob?.cancel()
        activeUtteranceId = null
        textToSpeech?.stop()
        isActive = true
        isPlaying = shouldPlay
        isPaused = !shouldPlay
        isChapterLoading = true
        currentBookId = bookId
        currentChapterIndex = chapterIndex.coerceAtLeast(0)
        chunks = emptyList()
        chunkIndex = 0
        chunkOffset = 0
        currentCharOffset = charOffset.coerceAtLeast(0)
        currentRangeStart = -1
        currentRangeEnd = -1
        publishState(if (shouldPlay) "Loading chapter…" else "Paused")

        loadJob = serviceScope.launch {
            val loaded = try {
                withContext(Dispatchers.IO) {
                    val repository = LibraryRepository(applicationContext)
                    val book = repository.getBook(bookId) ?: return@withContext null
                    val chapterList = repository.getChapters(bookId)
                    if (chapterIndex !in chapterList.indices) return@withContext null
                    val chapterText = repository.readChapterTextTransient(bookId, chapterIndex)
                    LoadedChapter(
                        book = book,
                        chapterTitle = chapterList[chapterIndex].title
                            .takeIf { it.isNotBlank() } ?: "Chapter ${chapterIndex + 1}",
                        chapterCount = chapterList.size,
                        text = ReaderReadingView.normalizeReaderParagraphSpacing(chapterText)
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                LogKeeper.logError(this@ReaderTtsPlaybackService, "ReaderTtsPlaybackService", "Chapter load failed", error)
                null
            }

            if (generation != chapterGeneration || !isActive) return@launch
            isChapterLoading = false
            if (loaded == null) {
                stopInternal("Chapter unavailable")
                return@launch
            }

            currentBookTitle = loaded.book.title.trim().ifBlank { "Reader" }
            currentChapterTitle = loaded.chapterTitle
            currentChapterCount = loaded.chapterCount
            chunks = ReaderTtsTextNavigator.createChunks(loaded.text)
            if (chunks.isEmpty()) {
                advanceAfterEmptyChapter()
                return@launch
            }

            val position = ReaderTtsTextNavigator.resolvePosition(chunks, charOffset)
            chunkIndex = position.chunkIndex
            chunkOffset = position.offsetWithinChunk
            currentCharOffset = charOffset.coerceIn(0, loaded.text.length)
            val shouldPlayNow = isPlaying
            publishState(if (shouldPlayNow) "Starting speech…" else "Paused")
            if (shouldPlayNow) {
                ensureTtsEngine()
                maybeSpeak()
            } else {
                updateNotification()
            }
        }
    }

    private fun ensureTtsEngine() {
        if (textToSpeech != null) {
            if (isTtsInitialized) maybeSpeak()
            return
        }
        val generation = ++ttsEngineGeneration
        try {
            val engine = TextToSpeech(this) { status ->
                mainHandler.post {
                    if (generation != ttsEngineGeneration || textToSpeech == null) return@post
                    if (status != TextToSpeech.SUCCESS) {
                        stopInternal("Speech engine unavailable")
                        return@post
                    }
                    isTtsInitialized = true
                    textToSpeech?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    textToSpeech?.language = Locale.getDefault()
                    textToSpeech?.setSpeechRate(speechRate)
                    maybeSpeak()
                }
            }
            textToSpeech = engine
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId && isPlaying) {
                            publishState("Speaking")
                        }
                    }
                }

                override fun onDone(utteranceId: String) {
                    mainHandler.post { handleUtteranceDone(utteranceId) }
                }

                override fun onError(utteranceId: String) {
                    mainHandler.post { handleUtteranceError(utteranceId) }
                }

                override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
                    if (start < 0 || end <= start) return
                    mainHandler.post {
                        if (utteranceId != activeUtteranceId || !isPlaying) return@post
                        currentRangeStart = utteranceStartOffset + start
                        currentRangeEnd = utteranceStartOffset + end
                        currentCharOffset = currentRangeStart
                        publishState("Speaking", updateNotification = false)
                    }
                }
            })
        } catch (error: Throwable) {
            LogKeeper.logError(this, "ReaderTtsPlaybackService", "TTS engine initialization failed", error)
            stopInternal("Speech engine unavailable")
        }
    }

    private fun maybeSpeak() {
        if (!isActive || !isPlaying || isChapterLoading || !isTtsInitialized || activeUtteranceId != null) return
        if (chunkIndex >= chunks.size) {
            finishCurrentChapter()
            return
        }

        val chunk = chunks[chunkIndex]
        val safeOffset = chunkOffset.coerceIn(0, chunk.text.length)
        if (safeOffset >= chunk.text.length) {
            chunkIndex += 1
            chunkOffset = 0
            maybeSpeak()
            return
        }
        val utteranceText = chunk.text.substring(safeOffset)
        utteranceStartOffset = chunk.startOffset + safeOffset
        currentCharOffset = utteranceStartOffset
        currentRangeStart = -1
        currentRangeEnd = -1
        utteranceSequence += 1L
        val utteranceId = "reader_background_tts_${chapterGeneration}_${utteranceSequence}"
        activeUtteranceId = utteranceId
        publishState("Speaking")
        val result = textToSpeech?.speak(
            utteranceText,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
        if (result == TextToSpeech.ERROR) handleUtteranceError(utteranceId)
    }

    private fun handleUtteranceDone(utteranceId: String) {
        if (utteranceId != activeUtteranceId || !isPlaying) return
        activeUtteranceId = null
        val chunk = chunks.getOrNull(chunkIndex)
        if (chunk != null) currentCharOffset = chunk.endOffset
        chunkIndex += 1
        chunkOffset = 0
        currentRangeStart = -1
        currentRangeEnd = -1
        maybeSpeak()
    }

    private fun handleUtteranceError(utteranceId: String) {
        if (utteranceId != activeUtteranceId) return
        activeUtteranceId = null
        LogKeeper.log(this, "ReaderTtsPlaybackService", "TTS utterance failed")
        stopInternal("Speech unavailable")
    }

    private fun pauseInternal() {
        if (!isActive || isPaused) return
        LogKeeper.recordComponentState(this, "ReaderTTS", "PAUSE_REQUESTED")
        isPlaying = false
        isPaused = true
        activeUtteranceId = null
        val position = ReaderTtsTextNavigator.resolvePosition(chunks, currentCharOffset)
        chunkIndex = position.chunkIndex
        chunkOffset = position.offsetWithinChunk
        try { textToSpeech?.stop() } catch (_: Throwable) {}
        publishState("Paused")
    }

    private fun resumeInternal() {
        if (!isActive || isPlaying) return
        LogKeeper.recordComponentState(this, "ReaderTTS", "RESUME_REQUESTED")
        isPlaying = true
        isPaused = false
        publishState("Resuming…")
        if (isTtsInitialized) {
            if (!isChapterLoading) maybeSpeak()
        } else {
            ensureTtsEngine()
        }
    }

    private fun finishCurrentChapter() {
        if (!isActive) return
        publishState("Chapter complete", chapterCompleted = true)
        val nextChapter = currentChapterIndex + 1
        if (nextChapter < currentChapterCount) {
            loadChapter(currentBookId, nextChapter, 0, shouldPlay = true)
        } else {
            stopInternal("Finished")
        }
    }

    private fun advanceAfterEmptyChapter() {
        val nextChapter = currentChapterIndex + 1
        if (nextChapter < currentChapterCount) {
            loadChapter(currentBookId, nextChapter, 0, shouldPlay = isPlaying)
        } else {
            stopInternal("Finished")
        }
    }

    private fun stopInternal(status: String) {
        LogKeeper.recordComponentState(this, "ReaderTTS", "STOPPED")
        chapterGeneration += 1L
        loadJob?.cancel()
        loadJob = null
        isChapterLoading = false
        activeUtteranceId = null
        try { textToSpeech?.stop() } catch (_: Throwable) {}
        val stopped = ReaderTtsPlaybackState(
            bookId = currentBookId,
            chapterIndex = currentChapterIndex,
            chapterCount = currentChapterCount,
            bookTitle = currentBookTitle,
            chapterTitle = currentChapterTitle,
            charOffset = currentCharOffset,
            rangeStart = -1,
            rangeEnd = -1,
            chunkStartOffset = 0,
            chunkEndOffset = 0,
            chunkIndex = chunkIndex,
            chunkCount = chunks.size,
            isActive = false,
            isPlaying = false,
            isPaused = false,
            status = status
        )
        isActive = false
        isPlaying = false
        isPaused = false
        chunks = emptyList()
        lastPlaybackState = stopped
        ReaderTtsPlaybackEvents.publish(stopped)
        ReaderTtsPlaybackEvents.broadcastState(this, stopped)
        updateMediaSession(stopped)
        releaseSharedNotificationAfterTts()
        stopSelf()
    }

    private fun publishState(
        status: String,
        updateNotification: Boolean = true,
        chapterCompleted: Boolean = false
    ) {
        val chunk = chunks.getOrNull(chunkIndex)
        val state = ReaderTtsPlaybackState(
            bookId = currentBookId,
            chapterIndex = currentChapterIndex,
            chapterCount = currentChapterCount,
            bookTitle = currentBookTitle,
            chapterTitle = currentChapterTitle,
            charOffset = currentCharOffset.coerceAtLeast(0),
            rangeStart = currentRangeStart,
            rangeEnd = currentRangeEnd,
            chunkStartOffset = chunk?.startOffset ?: currentCharOffset,
            chunkEndOffset = chunk?.endOffset ?: currentCharOffset,
            chunkIndex = chunkIndex,
            chunkCount = chunks.size,
            isActive = isActive,
            isPlaying = isPlaying,
            isPaused = isPaused,
            status = status,
            chapterCompleted = chapterCompleted
        )
        lastPlaybackState = state
        if (updateNotification) {
            updateMediaSession(state)
            // Word-range callbacks can arrive several times per second. Keep their IPC updates,
            // but do not rewrite shared notification preferences for every spoken word.
            ShieldNotificationFactory.setReaderTtsState(
                this,
                state.isActive,
                state.isPlaying,
                state.bookTitle,
                state.chapterTitle
            )
        }
        ReaderTtsPlaybackEvents.publish(state)
        ReaderTtsPlaybackEvents.broadcastState(this, state)
        if (updateNotification) updateNotification()
    }

    private fun createMediaSession() {
        if (mediaSession != null) return
        mediaSession = MediaSession(this, "VianWorldReaderTTS").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    resumeInternal()
                }

                override fun onPause() {
                    pauseInternal()
                }

                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                        ?: return false
                    val command = ReaderTtsMediaButtonPolicy.command(
                        event.keyCode,
                        event.action,
                        event.repeatCount
                    ) ?: return false
                    when (command) {
                        ReaderTtsMediaButtonCommand.TOGGLE -> {
                            if (isPlaying) pauseInternal() else resumeInternal()
                        }
                        ReaderTtsMediaButtonCommand.PLAY -> resumeInternal()
                        ReaderTtsMediaButtonCommand.PAUSE -> pauseInternal()
                        ReaderTtsMediaButtonCommand.IGNORE -> Unit
                    }
                    // Consume key-up/repeat events too, so one physical press cannot toggle twice.
                    return true
                }
            })
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
        }
    }

    private fun activateMediaSession() {
        val session = mediaSession ?: run {
            createMediaSession()
            mediaSession
        } ?: return
        runCatching { session.isActive = true }
    }

    private fun updateMediaSession(state: ReaderTtsPlaybackState) {
        val session = mediaSession ?: return
        if (!state.isActive) {
            runCatching {
                session.setPlaybackState(
                    PlaybackState.Builder()
                        .setState(PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f)
                        .setActions(0L)
                        .build()
                )
                session.isActive = false
            }
            return
        }

        activateMediaSession()
        runCatching {
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(
                        MediaMetadata.METADATA_KEY_TITLE,
                        state.bookTitle.ifBlank { "Reader" }
                    )
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, state.chapterTitle)
                    .build()
            )
            val playbackStatus = when {
                state.isPlaying -> PlaybackState.STATE_PLAYING
                state.isPaused -> PlaybackState.STATE_PAUSED
                else -> PlaybackState.STATE_BUFFERING
            }
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or
                            PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE
                    )
                    .setState(
                        playbackStatus,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        if (state.isPlaying) 1f else 0f
                    )
                    .build()
            )
        }
    }

    private fun ensureForeground(): Boolean {
        if (isForeground) return true
        return try {
            val notification = ShieldNotificationFactory.buildReaderTtsNotification(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ShieldNotificationFactory.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(ShieldNotificationFactory.NOTIFICATION_ID, notification)
            }
            isForeground = true
            true
        } catch (error: Throwable) {
            LogKeeper.logError(this, "ReaderTtsPlaybackService", "Could not enter media playback foreground state", error)
            if (isActive) {
                stopInternal("Background playback unavailable")
            } else {
                stopSelf()
            }
            false
        }
    }

    private fun updateNotification() {
        if (!isForeground) return
        try {
            getSystemService(NotificationManager::class.java)?.notify(
                ShieldNotificationFactory.NOTIFICATION_ID,
                ShieldNotificationFactory.buildReaderTtsNotification(this)
            )
        } catch (_: Throwable) {}
    }

    /**
     * The TTS service shares Vian World's existing notification ID with HandleService and Shield.
     * Detach rather than remove while another shared-notification owner is active.
     */
    private fun releaseSharedNotificationAfterTts() {
        ShieldNotificationFactory.setReaderTtsState(
            this,
            false,
            false,
            currentBookTitle,
            currentChapterTitle
        )
        if (isForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_DETACH)
            else stopForeground(false)
            isForeground = false
        }

        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (ShieldNotificationFactory.hasSharedNotificationOwner(this)) {
            manager.notify(
                ShieldNotificationFactory.NOTIFICATION_ID,
                ShieldNotificationFactory.buildCurrentSharedNotification(
                    this,
                    net.kollnig.missioncontrol.R.drawable.ic_rocket_white,
                    "Vian World",
                    "Sidebar and Shield are available"
                )
            )
        } else {
            manager.cancel(ShieldNotificationFactory.NOTIFICATION_ID)
        }
    }

    override fun onDestroy() {
        chapterGeneration += 1L
        loadJob?.cancel()
        activeUtteranceId = null
        try { textToSpeech?.stop() } catch (_: Throwable) {}
        try { textToSpeech?.shutdown() } catch (_: Throwable) {}
        textToSpeech = null
        isTtsInitialized = false
        serviceScope.cancel()
        stateQueryReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        stateQueryReceiver = null
        mediaSession?.let { session ->
            runCatching { session.isActive = false }
            runCatching { session.release() }
        }
        mediaSession = null
        LogKeeper.recordComponentState(this, "ReaderTTS", "SERVICE_DESTROYED")
        val wasActive = isActive
        if (wasActive || isForeground) {
            isActive = false
            isPlaying = false
            isPaused = false
            releaseSharedNotificationAfterTts()
        }
        if (wasActive) {
            lastPlaybackState = null
            ReaderTtsPlaybackEvents.publish(null)
            ReaderTtsPlaybackEvents.broadcastState(this, null)
        }
        LogKeeper.log(this, "ReaderTtsPlaybackService", "Playback service destroyed")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
