package com.example.feature.backup

import android.content.Context
import com.example.core.LogKeeper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Builds zero-content diagnostic reports and mirrors each operation stage into Log Keeper. */
object BackupRestoreDiagnostics {
    fun newReportId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    fun record(
        context: Context,
        reportId: String,
        operation: String,
        stage: String,
        outcome: String,
        errorMessage: String? = null,
        failure: Throwable? = null
    ): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date())
        @Suppress("DEPRECATION")
        val appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
        val chain = generateSequence(failure?.cause) { it.cause }
            .take(5)
            .joinToString(" -> ") { cause ->
                cause.javaClass.name + (cause.message?.let { ": " + sanitize(it) } ?: "")
            }.ifBlank { "none" }
        val errorType = failure?.javaClass?.name ?: if (errorMessage != null) "OperationError" else "none"
        val message = sanitize(errorMessage ?: failure?.message ?: "none")
        val report = """
            Vian World Backup & Restore
            Report ID: $reportId
            Timestamp: $timestamp
            App version: $appVersion
            Operation: $operation
            Stage: $stage
            Result: $outcome
            Error type: $errorType
            Error: $message
            Cause chain: $chain
        """.trimIndent()
        val logMessage = "reportId=$reportId operation=$operation stage=$stage result=$outcome errorType=$errorType error=$message causes=$chain"
        if (outcome.equals("Failed", ignoreCase = true)) {
            LogKeeper.logError(context, "BackupRestore", logMessage)
        } else {
            LogKeeper.log(context, "BackupRestore", logMessage)
        }
        return report
    }

    private fun sanitize(value: String): String = value
        .replace(Regex("(?i)(content|file)://[^\\s]+"), "<uri>")
        .replace(Regex("https?://[^\\s?#]+[?#][^\\s]*"), "<url>?<redacted>")
        .replace(Regex("(?i)(token|password|secret|authorization)\\s*[:=]\\s*[^,;\\s]+"), "<redacted>")
        .take(1200)
}
