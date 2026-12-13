package com.example.feature.reader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.LogKeeper
import com.example.data.EpubBook
import com.example.data.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Playback state shared only inside the :heavy process. Reader and this Service are both declared
 * in :heavy, so the view can reconnect without binding its lifetime to the playback engine.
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
    private val listeners = LinkedHashSet<(ReaderTtsPlaybackState?) -> Unit>()

    @Volatile
    var currentState: ReaderTtsPlaybackState? = null
        private set

    fun register(listener: (ReaderTtsPlaybackState?) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
        listener(currentState)
    }

    fun unregister(listener: (ReaderTtsPlaybackState?) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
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
 * Starting speech from the visible Reader creates a media-playback foreground service in the same
 * :heavy process. Folding/detaching the floating Reader therefore cannot destroy the TTS engine.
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

        private const val CHANNEL_ID = "reader_tts_playback"
        private const val CHANNEL_NAME = "Reader audio"
        private const val NOTIFICATION_ID = 7419
        private const val REQUEST_PAUSE_RESUME = 7420
        private const val REQUEST_STOP = 7421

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
                LogKeeper.logError(context, "ReaderTtsPlaybackService", "Could not send playback command", error)
            } catch (error: SecurityException) {
                LogKeeper.logError(context, "ReaderTtsPlaybackService", "Playback command was blocked", error)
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

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        LogKeeper.log(this, "ReaderTtsPlaybackService", "Playback service created")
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
            ACTION_PAUSE -> pauseInternal()
            ACTION_RESUME -> resumeInternal()
            ACTION_STOP -> stopInternal("Stopped")
            ACTION_SEEK_CHAPTER -> {
                val bookId = command.getIntExtra(EXTRA_BOOK_ID, -1)
                val targetChapter = command.getIntExtra(EXTRA_CHAPTER_INDEX, -1)
                if (isActive && bookId == currentBookId && targetChapter >= 0) {
                    loadChapter(bookId, targetChapter, 0, shouldPlay = isPlaying)
                }
            }
            ACTION_SET_RATE -> {
                speechRate = command.getFloatExtra(EXTRA_SPEECH_RATE, speechRate).coerceIn(0.5f, 2f)
                textToSpeech?.setSpeechRate(speechRate)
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
            publishState(if (shouldPlay) "Starting speech…" else "Paused")
            if (shouldPlay) {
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
        if (!isActive || !isPlaying || !isTtsInitialized || activeUtteranceId != null) return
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
        isPlaying = true
        isPaused = false
        publishState("Resuming…")
        if (isTtsInitialized) {
            maybeSpeak()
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
        chapterGeneration += 1L
        loadJob?.cancel()
        loadJob = null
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
        ReaderTtsPlaybackEvents.publish(stopped)
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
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
        ReaderTtsPlaybackEvents.publish(state)
        if (updateNotification) updateNotification()
    }

    private fun ensureForeground(): Boolean {
        if (isForeground) return true
        return try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                description = "Controls for Reader text-to-speech playback"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    private fun buildNotification(): Notification {
        val resumeAction = if (isPlaying) ACTION_PAUSE else ACTION_RESUME
        val resumeLabel = if (isPlaying) "Pause" else "Resume"
        val resumeIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val resumeIntent = PendingIntent.getService(
            this,
            REQUEST_PAUSE_RESUME,
            Intent(this, ReaderTtsPlaybackService::class.java).setAction(resumeAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, ReaderTtsPlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val detail = when {
            currentChapterTitle.isNotBlank() -> currentChapterTitle
            else -> "Text to speech"
        }
        val stateLabel = if (isPlaying) "Reading aloud" else "Paused"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reader_tts_notification)
            .setContentTitle(currentBookTitle.ifBlank { "Reader" })
            .setContentText("$stateLabel · $detail")
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(resumeIcon, resumeLabel, resumeIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification() {
        if (!isForeground) return
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Throwable) {}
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
        if (isActive) ReaderTtsPlaybackEvents.publish(null)
        LogKeeper.log(this, "ReaderTtsPlaybackService", "Playback service destroyed")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
