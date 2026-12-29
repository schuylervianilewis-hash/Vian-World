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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Multi-process diagnostic logger. Ordinary events use a bounded queue and a
 * short-lived background writer. Fatal crash records use a synchronous best-effort path.
 * Log files stay app-private; export is explicit from the viewer.
 */
object LogKeeper {
internal data class ServiceDiagnosticSnapshot(
    val name: String,
    val process: String,
    val foreground: Boolean,
    val started: Boolean,
    val activeSinceMs: Long
)

internal fun formatServiceDiagnosticSummary(services: List<ServiceDiagnosticSnapshot>): String {
    if (services.isEmpty()) return "ownServices=0"
    return "ownServices=${services.size} ownServiceStates=" + services.joinToString("|") { service ->
        "${service.name}:process=${service.process}:foreground=${service.foreground}:" +
            "started=${service.started}:activeSinceElapsedMs=${service.activeSinceMs}"
    }
}

    private const val TAG = "LogKeeper"
    const val FILE_DIAGNOSTIC_LOG = "LiteReader_Log.txt"
    const val FILE_CRASH_LOG = "LiteReader_CrashLog.txt"
    private const val MAX_LOG_SIZE = 256 * 1024
    private const val QUEUE_CAPACITY = 500
    private const val MAX_MESSAGE_CHARS = 24 * 1024
    private const val PROCESS_SAMPLE_INITIAL_DELAY_SECONDS = 20L
    private const val PROCESS_SAMPLE_INTERVAL_SECONDS = 60L

    private data class PendingEntry(val context: Context, val fileName: String, val text: String, val memorySnapshotReason: String? = null)
    private data class WorkAccumulator(var count: Long = 0L, var totalDurationMs: Long = 0L, var maxDurationMs: Long = 0L, var failures: Long = 0L) {
        @Synchronized fun add(durationMs: Long, failed: Boolean) {
            count++
            totalDurationMs += durationMs.coerceAtLeast(0L)
            maxDurationMs = maxOf(maxDurationMs, durationMs.coerceAtLeast(0L))
            if (failed) failures++
        }
        @Synchronized fun drain(): String {
            val result = "count=$count totalMs=$totalDurationMs maxMs=$maxDurationMs failures=$failures"
            count = 0L; totalDurationMs = 0L; maxDurationMs = 0L; failures = 0L
            return result
        }
    }
    private val queue = BoundedLogQueue<PendingEntry>(QUEUE_CAPACITY)
    private val writerLock = Any()
    @Volatile private var writerRunning = false
    @Volatile private var isMasterEnabled = true
    @Volatile private var cachedProcessName: String? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var initialized = false
    @Volatile private var sampler: ScheduledExecutorService? = null
    @Volatile private var processStartedElapsedMs: Long = 0L
    @Volatile private var lastCpuSampleMs: Long = -1L
    @Volatile private var lastCpuWallMs: Long = -1L
    private val workAccumulators = ConcurrentHashMap<String, WorkAccumulator>()
    private val urlPattern = Regex("(?i)\\b(?:https?|ftp)://[^\\s]+")
    private val emailPattern = Regex("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b")
    private val macPattern = Regex("(?i)\\b(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}\\b")
    private val ipv4Pattern = Regex("(?<![\\d.])(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}(?![\\d.])")
    private val ipv6Pattern = Regex("(?i)(?<![0-9a-f:])(?:(?:[0-9a-f]{1,4}:){3,7}[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){0,7}:[0-9a-f:]{0,})(?![0-9a-f:])")
    private val coordinatePairPattern = Regex("(?<![\\d.])-?\\d{1,3}\\.\\d{4,}\\s*[,/]\\s*-?\\d{1,3}\\.\\d{4,}(?![\\d.])")
    private val sensitiveFieldPattern = Regex("(?i)\\b(phone(?:[_-]?number)?|msisdn|line1number|tel|ip(?:[_-]?address)?|mac|wifi_?mac|bluetooth_?address|bssid|ssid|wifi_ssid|wifi_bssid|url|uri|host|domain|address|server|endpoint|dns|gateway|peer|remote|local|latitude|longitude|coordinates|imei|imsi|iccid|simserial|serial|device_?id|android_?id|subscriber_?id)\\s*[:=]\\s*[^,;\\s]+")
    private val phonePattern = Regex("(?<![A-Za-z0-9])\\+?\\d(?:[\\s().-]*\\d){6,14}(?![A-Za-z0-9])")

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
            processStartedElapsedMs = SystemClock.elapsedRealtime()
            lastCpuSampleMs = Process.getElapsedCpuTime()
            lastCpuWallMs = processStartedElapsedMs
            logMemorySnapshot(context, "process-start")
            startPeriodicSampler(app)
            sampler?.execute { logRecentProcessExits(app) }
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

    fun setMasterEnabled(enabled: Boolean) {
        isMasterEnabled = enabled
        if (!enabled) workAccumulators.clear()
    }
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
        val safeMessage = sanitizeDiagnosticText(message)
        Log.d(tag, safeMessage)
        appContext?.let { log(it, tag, safeMessage) }
    }

    fun logLifecycle(context: Context, component: String, event: String, details: String = "") {
        val msg = if (details.isNotEmpty()) "$event - $details" else event
        log(context, "Lifecycle", "[$component] $msg")
    }

    fun log(context: Context, component: String, message: String) {
        if (!isLoggingAllowed(context)) return
        val process = getProcessName(context)
        val thread = sanitizeDiagnosticText(Thread.currentThread().name)
        val safeComponent = sanitizeDiagnosticText(component)
        enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG,
            "[${timestamp()}] [$process] [$thread] [$safeComponent] ${limit(sanitizeDiagnosticText(message))}\n"))
    }

    fun logError(context: Context, component: String, message: String, throwable: Throwable? = null) {
        if (!isLoggingAllowed(context)) return
        val process = getProcessName(context)
        val thread = sanitizeDiagnosticText(Thread.currentThread().name)
        val safeComponent = sanitizeDiagnosticText(component)
        val sb = StringBuilder("[${timestamp()}] [$process] [$thread] [ERROR:$safeComponent] ${limit(sanitizeDiagnosticText(message))}\n")
        if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            sb.append(limit(sanitizeDiagnosticText(sw.toString()))).append("\n")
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
            val safeStackTrace = sanitizeDiagnosticText(sw.toString())
            val stamp = timestamp()
            val safeThread = sanitizeDiagnosticText(threadName)
            val record = """
                ================================================================
                === UNCAUGHT EXCEPTION CRASH REPORT ===
                Timestamp: $stamp
                Process: $process
                Thread: $safeThread
                Exception: ${throwable.javaClass.name}
                StackTrace:
                $safeStackTrace
                ================================================================

            """.trimIndent().let(::limit) + "\n"
            appendToFile(context, FILE_CRASH_LOG, record, sync = true)
            appendToFile(context, FILE_DIAGNOSTIC_LOG,
                "[$stamp] [$process] [$safeThread] [CRASH] ${throwable.javaClass.name}\n", sync = true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record crash log", e)
        }
    }

        /** Queue memory sampling so Debug.getPss() never runs on a UI/lifecycle caller thread. */
    fun logMemorySnapshot(context: Context, reason: String) {
        if (!isLoggingAllowed(context)) return
        enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG, "", reason))
    }

    /**
     * Android 11+ retains recent process exit reasons, including LMK and ANR.
     * Read metadata only; never open or persist system trace contents.
     */
    private fun logRecentProcessExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !isLoggingAllowed(context)) return
        val currentProcessName = getProcessName(context)
        try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val preferences = context.getSharedPreferences("LogKeeperExitHistory", Context.MODE_PRIVATE or Context.MODE_MULTI_PROCESS)
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 12).filter { it.processName == currentProcessName }.forEach { exit ->
                val processName = exit.processName ?: "unknown"
                val key = "last_seen_" + processName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
                val lastSeen = preferences.getLong(key, 0L)
                if (exit.timestamp > lastSeen) {
                    log(context, "ProcessExit",
                        "process=$processName reason=${exitReasonName(exit.reason)} reasonCode=${exit.reason} " +
                            "status=${exit.status} importance=${exit.importance} " +
                            "pssKB=${exit.pss} rssKB=${exit.rss} exitTimestampMs=${exit.timestamp}")
                    preferences.edit().putLong(key, exit.timestamp).apply()
                }
            }
        } catch (t: Throwable) {
            log(context, "ProcessExit", "HISTORICAL_EXIT_QUERY_FAILED type=${t.javaClass.simpleName}")
        }
    }

    private fun exitReasonName(reason: Int): String =
        when (reason) {
            android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
            android.app.ApplicationExitInfo.REASON_ANR -> "ANR"
            android.app.ApplicationExitInfo.REASON_CRASH -> "CRASH"
            android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
            android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
            android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
            android.app.ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
            android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
            android.app.ApplicationExitInfo.REASON_OTHER -> "OTHER"
            else -> "UNKNOWN"
        }

    private fun buildMemorySnapshotEntry(context: Context, reason: String): String =
        buildProcessDiagnosticsEntry(context, reason, updateCpuBaseline = false)

    private fun buildOwnServiceDiagnostics(context: Context): String {
        return try {
            @Suppress("DEPRECATION")
            val services = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                ?.getRunningServices(100)
                .orEmpty()
                .filter { it.service.packageName == context.packageName }
                .take(8)
                .map { service ->
                    ServiceDiagnosticSnapshot(
                        name = service.service.className.substringAfterLast('.').take(48),
                        process = service.process.takeLast(32),
                        foreground = service.foreground,
                        started = service.started,
                        activeSinceMs = service.activeSince
                    )
                }
            formatServiceDiagnosticSummary(services)
        } catch (t: Throwable) {
            "serviceSnapshot=unavailable reason=${t.javaClass.simpleName}"
        }
    }

    private fun buildProcessDiagnosticsEntry(
        context: Context,
        reason: String,
        updateCpuBaseline: Boolean = true
    ): String {
        return try {
            val runtime = Runtime.getRuntime()
            val nowWall = SystemClock.elapsedRealtime()
            val nowCpu = Process.getElapsedCpuTime()
            val previousWall = lastCpuWallMs
            val previousCpu = lastCpuSampleMs
            val cpuPercent = if (updateCpuBaseline && previousWall > 0L && nowWall > previousWall && previousCpu >= 0L) {
                ((nowCpu - previousCpu).coerceAtLeast(0L).toDouble() /
                    (nowWall - previousWall).toDouble() * 100.0)
            } else -1.0
            if (updateCpuBaseline) {
                lastCpuWallMs = nowWall
                lastCpuSampleMs = nowCpu
            }

            val usedHeap = runtime.totalMemory() - runtime.freeMemory()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memory = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memory)
            val processState = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(processState)
            val screenInteractive = try {
                (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isInteractive
                    ?: "unknown"
            } catch (_: Throwable) { "unknown" }
            val serviceSummary = buildOwnServiceDiagnostics(context)
            val appProcessCount = am?.runningAppProcesses?.count {
                it.processName == context.packageName || it.processName.startsWith(context.packageName + ":")
            } ?: -1
            val message = StringBuilder()
                .append("reason=").append(reason)
                .append(" uptimeMs=").append(if (processStartedElapsedMs > 0L) nowWall - processStartedElapsedMs else -1L)
                .append(" cpuPct=").append(if (cpuPercent >= 0.0) String.format(Locale.US, "%.1f", cpuPercent) else "not-sampled")
                .append(" pssKB=").append(Debug.getPss())
                .append(" javaUsedKB=").append(usedHeap / 1024L)
                .append(" javaAllocatedKB=").append(runtime.totalMemory() / 1024L)
                .append(" javaMaxKB=").append(runtime.maxMemory() / 1024L)
                .append(" nativeAllocatedKB=").append(Debug.getNativeHeapAllocatedSize() / 1024L)
                .append(" nativeHeapKB=").append(Debug.getNativeHeapSize() / 1024L)
                .append(" nativeFreeKB=").append(Debug.getNativeHeapFreeSize() / 1024L)
                .append(" activeThreadEstimate=").append(Thread.activeCount())
                .append(" gcCount=").append(runtimeStat("art.gc.gc-count"))
                .append(" gcTimeMs=").append(runtimeStat("art.gc.gc-time"))
                .append(" processImportance=").append(processState.importance)
                .append(" processImportanceReason=").append(processState.importanceReasonCode)
                .append(" appProcessCount=").append(appProcessCount)
                .append(" screenInteractive=").append(screenInteractive)
                .append(" ").append(serviceSummary)
                .append(" deviceAvailKB=").append(memory.availMem / 1024L)
                .append(" deviceThresholdKB=").append(memory.threshold / 1024L)
                .append(" deviceTotalKB=").append(memory.totalMem / 1024L)
                .append(" lowMemory=").append(memory.lowMemory)
                .append(" lowRamDevice=").append(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) am?.isLowRamDevice ?: false else false)
                .append(" memoryClassMB=").append(am?.memoryClass ?: -1)
                .append(" largeMemoryClassMB=").append(am?.largeMemoryClass ?: -1)
                .toString()
            "[${timestamp()}] [${getProcessName(context)}] [LogKeeperSampler] [ProcessSample] $message\n"
        } catch (t: Throwable) {
            "[${timestamp()}] [${getProcessName(context)}] [LogKeeperSampler] [ProcessSample] sample-failed type=${t.javaClass.simpleName}\n"
        }
    }

    private fun runtimeStat(key: String): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Debug.getRuntimeStat(key) ?: "unavailable"
        else "unsupported"
    } catch (_: Throwable) {
        "unavailable"
    }

    private fun startPeriodicSampler(context: Context) {
        if (sampler != null) return
        synchronized(this) {
            if (sampler != null) return
            sampler = Executors.newSingleThreadScheduledExecutor { runnable ->
                Thread(runnable, "LogKeeperSampler").apply {
                    isDaemon = true
                    priority = Thread.MIN_PRIORITY
                }
            }.also { executor ->
                executor.scheduleAtFixedRate({
                    try {
                        if (isLoggingAllowed(context)) {
                            enqueue(PendingEntry(context.applicationContext, FILE_DIAGNOSTIC_LOG,
                                buildProcessDiagnosticsEntry(context, "periodic-60s")))
                            flushWorkSamples(context)
                        } else {
                            workAccumulators.clear()
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "Periodic diagnostic sample failed: ${t.javaClass.simpleName}")
                    }
                }, PROCESS_SAMPLE_INITIAL_DELAY_SECONDS, PROCESS_SAMPLE_INTERVAL_SECONDS, TimeUnit.SECONDS)
            }
        }
    }

    fun recordComponentState(context: Context, component: String, state: String, details: String = "") {
        val safeDetails = if (details.isBlank()) "" else " details=$details"
        log(context, "ComponentState", "component=$component state=$state$safeDetails")
    }

    fun recordWorkSample(context: Context, component: String, operation: String, durationMs: Long = 0L, failed: Boolean = false) {
        if (!isMasterEnabled) return
        val key = "${component.take(48)}/${operation.take(48)}"
        workAccumulators.computeIfAbsent(key) { WorkAccumulator() }.add(durationMs, failed)
    }

    private fun flushWorkSamples(context: Context) {
        workAccumulators.entries.toList().forEach { entry ->
            val summary = entry.value.drain()
            if (!summary.startsWith("count=0 ")) {
                log(context, "WorkAggregate", "componentOperation=${entry.key} $summary")
            }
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

    internal fun sanitizeDiagnosticText(value: String): String {
        val dates = mutableListOf<String>()
        var safe = Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}\\b").replace(value) { match ->
            val token = "__LK_DATE_${dates.size}__"
            dates.add(match.value)
            token
        }
        safe = sensitiveFieldPattern.replace(safe) { "${it.groupValues[1]}=[REDACTED]" }
        safe = urlPattern.replace(safe, "[URL_REDACTED]")
        safe = emailPattern.replace(safe, "[EMAIL_REDACTED]")
        safe = macPattern.replace(safe, "[MAC_REDACTED]")
        safe = ipv4Pattern.replace(safe, "[IP_REDACTED]")
        safe = ipv6Pattern.replace(safe, "[IP_REDACTED]")
        safe = coordinatePairPattern.replace(safe, "[COORDINATES_REDACTED]")
        safe = phonePattern.replace(safe) { match ->
            val digits = match.value.count(Char::isDigit)
            if (digits in 7..15) "[PHONE_REDACTED]" else match.value
        }
        dates.forEachIndexed { index, date -> safe = safe.replace("__LK_DATE_${index}__", date) }
        return safe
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
