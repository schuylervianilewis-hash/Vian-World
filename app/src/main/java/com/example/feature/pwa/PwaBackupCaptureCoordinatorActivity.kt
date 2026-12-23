package com.example.feature.pwa

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.core.LogKeeper
import java.io.File

/**
 * Runs one hidden PWA WebView capture at a time and returns the staged site-data files
 * to Full App Backup. Captures are on-demand only; no WebView is kept alive afterwards.
 */
class PwaBackupCaptureCoordinatorActivity : ComponentActivity() {
    private var pwaIds: ArrayList<String> = arrayListOf()
    private val capturedIds = arrayListOf<String>()
    private val capturedPaths = arrayListOf<String>()
    private val captureFailures = arrayListOf<String>()
    private var currentIndex = 0
    private var captureCompleted = false
    private var totalCapturedBytes = 0L
    private lateinit var statusText: TextView

    private val playerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        handlePlayerResult(result)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pwaIds = intent.getStringArrayListExtra(EXTRA_PWA_IDS) ?: arrayListOf()
        val captureRoot = File(filesDir, "pwa_backup_staging")
        if (captureRoot.exists() && !captureRoot.deleteRecursively()) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, "Unable to clear stale temporary PWA backup storage"))
            finish()
            return
        }
        if (!captureRoot.mkdirs() && !captureRoot.isDirectory) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, "Unable to create temporary PWA backup storage"))
            finish()
            return
        }
        if (pwaIds.isEmpty() || pwaIds.size > 16) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, "Invalid PWA backup selection"))
            finish()
            return
        }
        try {
            pwaIds.forEach { PwaSiteDataSnapshot.safeId(it) }
        } catch (failure: Throwable) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, failure.message))
            finish()
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        statusText = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
        }
        layout.addView(statusText)
        layout.addView(ProgressBar(this))
        setContentView(layout)
        launchNext()
    }

    private fun launchNext() {
        if (currentIndex >= pwaIds.size) {
            captureCompleted = true
            setResult(
                Activity.RESULT_OK,
                Intent()
                    .putStringArrayListExtra(EXTRA_CAPTURED_IDS, capturedIds)
                    .putStringArrayListExtra(EXTRA_CAPTURED_PATHS, capturedPaths)
                    .putStringArrayListExtra(EXTRA_CAPTURE_FAILURES, captureFailures)
            )
            finish()
            return
        }
        val id = pwaIds[currentIndex]
        statusText.text = "Preparing PWA data ${currentIndex + 1} of ${pwaIds.size}…"
        playerLauncher.launch(
            Intent(this, PwaPlayerActivity::class.java)
                .putExtra("PWA_ID", id)
                .putExtra("PWA_BACKUP_CAPTURE", true)
        )
    }

    private fun handlePlayerResult(result: ActivityResult) {
        if (result.resultCode != Activity.RESULT_OK) {
            val id = pwaIds.getOrNull(currentIndex) ?: "unknown"
            val message = result.data?.getStringExtra("ERROR") ?: "PWA site-data capture was cancelled"
            captureFailures.add("$id: $message")
            LogKeeper.logError(this, "PwaBackupCapture", "PWA_BACKUP_CAPTURE_FAILED pwa=$id stage=webview_result reason=$message")
            currentIndex++
            launchNext()
            return
        }
        val expectedId = pwaIds.getOrNull(currentIndex)
        val actualId = result.data?.getStringExtra("PWA_ID")
        val path = result.data?.getStringExtra("SITE_DATA_PATH")
        val file = path?.let(::File)
        if (expectedId == null || actualId != expectedId || file == null || !file.isFile ||
            file.length() !in 1..PwaSiteDataSnapshot.MAX_BYTES) {
            val id = expectedId ?: "unknown"
            file?.let { deleteStagedFile(it) }
            val message = "PWA site-data capture returned an invalid file"
            captureFailures.add("$id: $message")
            LogKeeper.logError(this, "PwaBackupCapture", "PWA_BACKUP_CAPTURE_FAILED pwa=$id stage=file_validation reason=$message")
            currentIndex++
            launchNext()
            return
        }
        val nextTotal = totalCapturedBytes + file.length()
        if (nextTotal > 128L * 1024L * 1024L) {
            file.delete()
            val message = "Combined PWA site data would exceed the 128 MiB limit"
            captureFailures.add("$expectedId: $message")
            LogKeeper.logError(this, "PwaBackupCapture", "PWA_BACKUP_CAPTURE_FAILED pwa=$expectedId stage=size_limit reason=$message")
            currentIndex++
            launchNext()
            return
        }
        totalCapturedBytes = nextTotal
        LogKeeper.log(this, "PwaBackupCapture", "PWA_BACKUP_CAPTURE_COMPLETE bytes=${file.length()}")
        capturedIds.add(actualId)
        capturedPaths.add(file.absolutePath)
        currentIndex++
        launchNext()
    }

    override fun onDestroy() {
        if (!captureCompleted) capturedPaths.forEach { path -> deleteStagedFile(File(path)) }
        super.onDestroy()
    }

    private fun deleteStagedFile(file: File) {
        runCatching {
            val root = File(filesDir, "pwa_backup_staging").canonicalFile
            val candidate = file.canonicalFile
            if (candidate.isFile && candidate.path.startsWith(root.path + File.separator)) {
                candidate.delete()
            }
        }
    }

    companion object {
        const val EXTRA_PWA_IDS = "vian.pwa.backup.ids"
        const val EXTRA_CAPTURED_IDS = "vian.pwa.backup.captured.ids"
        const val EXTRA_CAPTURED_PATHS = "vian.pwa.backup.captured.paths"
        const val EXTRA_CAPTURE_FAILURES = "vian.pwa.backup.capture.failures"
        const val EXTRA_ERROR = "vian.pwa.backup.error"
    }
}
