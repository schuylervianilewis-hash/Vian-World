package com.example.core

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Environment
import android.provider.MediaStore
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-process diagnostic logger. Ordinary events use a bounded queue and a
 * short-lived background writer. Fatal crash records use a synchronous best-effort path.
 * Log files stay app-private; export is explicit from the viewer.
 */
object LogKeeper {
    private const val TAG = "LogKeeper"
    const val FILE_DIAGNOSTIC_LOG = "LiteReader_Log.txt"
    const val FILE_CRASH_LOG = "LiteReader_CrashLog.txt"
    private const val MAX_LOG_SIZE = 256 * 1024
    private const val QUEUE_CAPACITY = 500
    private const val MAX_MESSAGE_CHARS = 24 * 1024

    private data class PendingEntry(val context: Context, val fileName: String, val text: String, val memorySnapshotReason: String? = null)
    private val queue = BoundedLogQueue<PendingEntry>(QUEUE_CAPACITY)
    private val writerLock = Any()
    @Volatile private var writerRunning = false
    @Volatile private var isMasterEnabled = true
    @Volatile private var cachedProcessName: String? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var initialized = false

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        cachedProcessName = getProcessName(context)
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val processName = cachedProcessName ?: "unknown"
            val previousSession = readPreviousSession(app, processName)
            val currentSession = "${Process.myPid()}|${System.currentTimeMillis()}|${SystemClock.elapsedRealtime()}"
            writeSessionMarker(app, processName, currentSession)
            if (previousSession != null) {
                log(app, "Process", "PROCESS_RESTART_OBSERVED previousSessionPresent=true cause=unknown; no clean-exit signal was available")
            }

            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                logCrash(context, thread.name, throwable)
                try {
                    MainProcessRecovery.handleProcessCrash(context, thread.name, throwable)
                } catch (_: Exception) {
                    // Crash reporting must not be blocked by recovery scheduling.
                }
                defaultHandler?.uncaughtException(thread, throwable)
            }

            log(context, "Process", "PROCESS_STARTED pid=${Process.myPid()}")
            logMemorySnapshot(context, "process-start")
            if (app is Application) {
                app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                        logLifecycle(activity, activity.javaClass.simpleName, "CREATED")
                    }
                    override fun onActivityStarted(activity: Activity) {
                        logLifecycle(activity, activity.javaClass.simpleName, "STARTED")
                        logMemorySnapshot(activity, "activity-start:${activity.javaClass.simpleName}")
                    }
                    override fun onActivityResumed(activity: Activity) {
                        logLifecycle(activity, activity.javaClass.simpleName, "RESUMED")
                    }
                    override fun onActivityPaused(activity: Activity) {
                        logLifecycle(activity, activity.javaClass.simpleName, "PAUSED")
                    }
                    override fun onActivityStopped(activity: Activity) {
                        logLifecycle(activity, activity.javaClass.simpleName, "STOPPED")
                        logMemorySnapshot(activity, "activity-stop:${activity.javaClass.simpleName}")
                    }
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                    override fun onActivityDestroyed(activity: Activity) {
                        logLifecycle(activity, activity.javaClass.simpleName, "DESTROYED")
                    }
                })
            }
        }
    }

    fun setMasterEnabled(enabled: Boolean) { isMasterEnabled = enabled }
    fun isEnabled(): Boolean = isMasterEnabled && appContext?.let { isLoggingAllowed(it) } != false

    @Suppress("DEPRECATION")
    private fun isLoggingAllowed(context: Context): Boolean {
        if (!isMasterEnabled) return false
        return try {
            context.getSharedPreferences("Prefs", Context.MODE_PRIVATE or Context.MODE_MULTI_PROCESS)
                .getBoolean("log_keeper_enabled", true)
        } catch (_: Exception) { isMasterEnabled }
    }

    fun getProcessName(context: Context): String {
        cachedProcessName?.let { return it }
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            try {
                val pid = Process.myPid()
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName ?: "pid-$pid"
            } catch (_: Exception) { "unknown" }
        }
        cachedProcessName = name
        return name
    }

    fun writeLog(tag: String, message: String) {
        Log.d(tag, message)
        appContext?.let { log(it, tag, message) }
    }

    fun logLifecycle(context: Context, component: String, event: String, details: String = "") {
        val msg = if (details.isNotEmpty()) "$event - $details" else event
        log(context, "Lifecycle", "[$component] $msg")
    }

    fun log(context: Context, component: String, message: String) {
        if (!isLoggingAllowed(context)) return
        val process = getProcessName(context)
        val thread = Thread.currentThread().name
        enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG,
            "[${timestamp()}] [$process] [$thread] [$component] ${limit(message)}\n"))
    }

    fun logError(context: Context, component: String, message: String, throwable: Throwable? = null) {
        if (!isLoggingAllowed(context)) return
        val process = getProcessName(context)
        val thread = Thread.currentThread().name
        val sb = StringBuilder("[${timestamp()}] [$process] [$thread] [ERROR:$component] ${limit(message)}\n")
        if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            sb.append(limit(sw.toString())).append("\n")
        }
        val entry = sb.toString()
        enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG, entry))
        if (throwable != null) enqueue(PendingEntry(context.applicationContext, FILE_CRASH_LOG, entry))
    }

    /** Fatal crash records bypass the ordinary queue; persistence remains best effort. */
    fun logCrash(context: Context, threadName: String, throwable: Throwable) {
        if (!isLoggingAllowed(context)) return
        try {
            val process = getProcessName(context)
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val stamp = timestamp()
            val record = """
                ================================================================
                === UNCAUGHT EXCEPTION CRASH REPORT ===
                Timestamp: $stamp
                Process: $process
                Thread: $threadName
                Exception: ${throwable.javaClass.name}
                StackTrace:
                $sw
                ================================================================

            """.trimIndent().let(::limit) + "\n"
            appendToFile(context, FILE_CRASH_LOG, record, sync = true)
            appendToFile(context, FILE_DIAGNOSTIC_LOG,
                "[$stamp] [$process] [$threadName] [CRASH] ${throwable.javaClass.name}\n", sync = true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record crash log", e)
        }
    }

    /** Queue memory sampling so Debug.getPss() never runs on a UI/lifecycle caller thread. */
    fun logMemorySnapshot(context: Context, reason: String) {
        if (!isLoggingAllowed(context)) return
        enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG, "", reason))
    }

    private fun buildMemorySnapshotEntry(context: Context, reason: String): String {
        return try {
            val runtime = Runtime.getRuntime()
            val usedHeap = runtime.totalMemory() - runtime.freeMemory()
            val pssKb = Debug.getPss()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memory = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memory)
            val processCount = am?.runningAppProcesses?.count {
                it.processName == context.packageName || it.processName.startsWith(context.packageName + ":")
            } ?: -1
            val message = "reason=$reason pss=${pssKb}KB heapUsed=${usedHeap / 1024}KB heapAllocated=${runtime.totalMemory() / 1024}KB heapMax=${runtime.maxMemory() / 1024}KB deviceAvail=${memory.availMem / 1024}KB deviceTotal=${memory.totalMem / 1024}KB lowMemory=${memory.lowMemory} appProcessCount=$processCount"
            "[${timestamp()}] [${getProcessName(context)}] [LogKeeperWriter] [Memory] $message\n"
        } catch (t: Throwable) {
            "[${timestamp()}] [${getProcessName(context)}] [LogKeeperWriter] [Memory] snapshot-failed type=${t.javaClass.simpleName}\n"
        }
    }

    fun logMemoryTrim(context: Context, level: Int) {
        log(context, "Memory", "TRIM_MEMORY level=$level")
        logMemorySnapshot(context, "trim-level-$level")
    }

    private fun enqueue(entry: PendingEntry) {
        synchronized(writerLock) {
            queue.offer(entry)
            if (!writerRunning) {
                writerRunning = true
                try {
                    Thread({ drainQueue() }, "LogKeeperWriter").apply { isDaemon = true }.start()
                } catch (_: Throwable) {
                    writerRunning = false
                    Log.w(TAG, "Diagnostic writer unavailable; entry remains bounded in memory")
                }
            }
        }
    }

    private fun drainQueue() {
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) } catch (_: Exception) {}
        while (true) {
            val next = queue.poll()
            if (next == null) {
                synchronized(writerLock) {
                    if (queue.size() == 0) {
                        val dropped = queue.consumeDroppedCount()
                        if (dropped > 0) {
                            appContext?.let { ctx ->
                                appendToFile(ctx, FILE_DIAGNOSTIC_LOG,
                                    "[${timestamp()}] [${getProcessName(ctx)}] [LogKeeperWriter] [LogKeeper] DROPPED_OLDEST_ENTRIES count=$dropped queueCapacity=$QUEUE_CAPACITY\n")
                            }
                        }
                        writerRunning = false
                        return
                    }
                }
                continue
            }
            val context = next.context
            val output = next.memorySnapshotReason?.let { buildMemorySnapshotEntry(context, it) } ?: next.text
            if (output.isNotEmpty()) appendToFile(context, next.fileName, output)
        }
    }

    @Synchronized
    private fun appendToFile(context: Context, fileName: String, text: String, sync: Boolean = false) {
        try {
            val file = File(context.filesDir, fileName)
            RandomAccessFile(file, "rw").use { raf ->
                raf.channel.lock().use {
                    if (raf.length() > MAX_LOG_SIZE) {
                        val keepFrom = raf.length() / 2
                        raf.seek(keepFrom)
                        val retained = ByteArray((raf.length() - keepFrom).toInt())
                        raf.readFully(retained)
                        raf.setLength(0)
                        raf.seek(0)
                        raf.write("[... older log entries truncated ...]\n".toByteArray(Charsets.UTF_8))
                        raf.write(retained)
                    }
                    raf.seek(raf.length())
                    raf.write(text.toByteArray(Charsets.UTF_8))
                    if (sync) raf.fd.sync()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write $fileName", e)
        }
    }

    fun getDiagnosticLogs(context: Context): String = readLogFile(context, FILE_DIAGNOSTIC_LOG)
    fun getCrashLogs(context: Context): String = readLogFile(context, FILE_CRASH_LOG)
    fun getLogs(context: Context): String = getDiagnosticLogs(context)

    private fun readLogFile(context: Context, fileName: String): String = try {
        val file = File(context.filesDir, fileName)
        if (file.exists() && file.length() > 0L) file.readText() else "No records in $fileName."
    } catch (e: Exception) {
        "Error reading $fileName: ${e.javaClass.simpleName}"
    }

    fun exportLogsToDownloads(context: Context, content: String, label: String): Boolean {
        if (content.isBlank()) return false
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeLabel = label.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "VianWorld_${safeLabel}_${stamp}.txt"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                try {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(content.toByteArray(Charsets.UTF_8))
                        output.flush()
                    } ?: throw IllegalStateException("Unable to open exported log")
                    val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    context.contentResolver.update(uri, ready, null, null)
                    true
                } catch (t: Throwable) {
                    context.contentResolver.delete(uri, null, null)
                    throw t
                }
            } else {
                val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                if (!directory.exists() && !directory.mkdirs()) return false
                File(directory, fileName).writeText(content)
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export logs", e)
            false
        }
    }

    fun clearDiagnosticLogs(context: Context) = deleteLogFile(context, FILE_DIAGNOSTIC_LOG)
    fun clearCrashLogs(context: Context) = deleteLogFile(context, FILE_CRASH_LOG)
    fun clearLogs(context: Context) {
        clearDiagnosticLogs(context)
        clearCrashLogs(context)
    }

    private fun deleteLogFile(context: Context, fileName: String) {
        try { File(context.filesDir, fileName).delete() }
        catch (e: Exception) { Log.e(TAG, "Failed to clear $fileName", e) }
    }

    private fun timestamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
    private fun limit(value: String): String =
        if (value.length <= MAX_MESSAGE_CHARS) value else value.take(MAX_MESSAGE_CHARS) + "\n[entry truncated]"

    private fun sessionFile(context: Context, processName: String): File {
        val safe = processName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        return File(context.filesDir, "logkeeper_session_$safe.marker")
    }

    private fun readPreviousSession(context: Context, processName: String): String? =
        try { sessionFile(context, processName).takeIf { it.exists() }?.readText() } catch (_: Exception) { null }

    private fun writeSessionMarker(context: Context, processName: String, value: String) {
        try {
            val target = sessionFile(context, processName)
            val temp = File(context.filesDir, target.name + ".tmp")
            temp.writeText(value)
            if (!temp.renameTo(target)) {
                target.writeText(value)
                temp.delete()
            }
        } catch (_: Exception) {
            // A session breadcrumb must never block startup.
        }
    }
}
