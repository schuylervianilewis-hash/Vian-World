package com.example.feature.backup

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import eu.faircode.netguard.ModularFirewallBackup
import org.json.JSONObject
import shura.home.helpers.BackupHelper
import shura.home.helpers.ITEM_TYPE_SHORTCUT
import shura.home.helpers.ITEM_TYPE_WIDGET
import shura.home.helpers.SIDEBAR_ELEMENT_CLASS_NAME
import java.io.InputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CancellationException

data class BackupRestoreReport(
    val restoredModules: List<String>,
    val rollbackAttempted: Boolean = false,
    val warnings: List<String> = emptyList(),
    val details: List<String> = emptyList()
)

data class BackupExportReport(
    val includedModules: List<String>,
    val failures: Map<String, String> = emptyMap()
)

internal data class ModuleExportCollection<T>(
    val exported: Map<String, T>,
    val failures: Map<String, String>
)

internal data class BackupExportSelection(
    val modules: Set<String>,
    val pwaIds: Set<String>
)

/** Keeps non-PWA modules selected even when PWA capture yields only a partial or empty result. */
internal fun resolveBackupExportSelection(
    requestedModules: Set<String>,
    requestedPwaIds: Set<String>,
    capturedPwaIds: Set<String>
): BackupExportSelection {
    val includedPwaIds = capturedPwaIds.intersect(requestedPwaIds)
    val modules = requestedModules - ModularBackupArchive.MODULE_PWAS +
        if (includedPwaIds.isNotEmpty()) setOf(ModularBackupArchive.MODULE_PWAS) else emptySet()
    return BackupExportSelection(modules, includedPwaIds)
}

/** Attempts every selected module independently; one adapter failure never skips later modules. */
internal fun <T> exportModulesIndependently(
    moduleIds: Collection<String>,
    exporter: (String) -> T
): ModuleExportCollection<T> {
    val exported = linkedMapOf<String, T>()
    val failures = linkedMapOf<String, String>()
    moduleIds.distinct().sorted().forEach { module ->
        try {
            exported[module] = exporter(module)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            failures[module] = failure.message?.take(1200)
                ?: failure.javaClass.simpleName
        }
    }
    return ModuleExportCollection(exported, failures)
}

private data class ModuleExportPayload(
    val metadata: JSONObject,
    val binaryEntries: Map<String, File> = emptyMap()
)

private data class ModuleRestoreOutcome(
    val warnings: List<String> = emptyList(),
    val details: List<String> = emptyList()
)

/**
 * Coordinates module adapters and takes pre-restore snapshots of every selected module.
 * Payload validation is completed before the first adapter is allowed to mutate state.
 */
object ModularBackupManager {
    private val supportedModules = setOf(
        ModularBackupArchive.MODULE_LAUNCHER,
        ModularBackupArchive.MODULE_FIREWALL,
        ModularBackupArchive.MODULE_SIDEBAR,
        ModularBackupArchive.MODULE_READER_SETTINGS,
        ModularBackupArchive.MODULE_SCREEN_CAP,
        ModularBackupArchive.MODULE_PWAS
    )

    fun export(
        context: Context,
        selectedModules: Set<String>,
        output: OutputStream,
        selectedPwaIds: Set<String> = emptySet(),
        siteDataFiles: Map<String, File> = emptyMap()
    ): BackupExportReport {
        require(selectedModules.isNotEmpty()) { "Select at least one module" }
        require(selectedModules.all { it in supportedModules }) { "Unknown backup module selected" }
        require((ModularBackupArchive.MODULE_PWAS in selectedModules) == selectedPwaIds.isNotEmpty()) {
            "Select one or more PWAs when the PWA backup option is enabled"
        }

        val temporaryFiles = linkedSetOf<File>()
        try {
            val collected = exportModulesIndependently(selectedModules) { module ->
                if (module == ModularBackupArchive.MODULE_PWAS) {
                    val pwaExport = PwaBackupModule.export(context, selectedPwaIds, siteDataFiles)
                    temporaryFiles.addAll(pwaExport.temporaryFiles)
                    validateModule(module, pwaExport.metadata)
                    PwaBackupModule.validateBinaryEntries(pwaExport.metadata, pwaExport.binaryEntries)
                    ModuleExportPayload(pwaExport.metadata, pwaExport.binaryEntries)
                } else {
                    val payload = exportModule(context, module)
                    validateModule(module, payload)
                    ModuleExportPayload(payload)
                }
            }

            require(collected.exported.isNotEmpty()) {
                val reasons = collected.failures.entries.joinToString("; ") { (module, reason) ->
                    "$module: $reason"
                }
                "No backup modules could be exported. $reasons"
            }

            val payloads = collected.exported.mapValuesTo(linkedMapOf()) { it.value.metadata }
            val binaryEntries = linkedMapOf<String, File>()
            collected.exported.values.forEach { binaryEntries.putAll(it.binaryEntries) }

            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                packageInfo.versionCode.toLong()
            }
            val buildType = if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                "debug"
            } else {
                "release"
            }
            ModularBackupArchive.write(
                output,
                context.packageName,
                packageInfo.versionName ?: "unknown",
                versionCode,
                buildType,
                payloads,
                binaryEntries
            )
            return BackupExportReport(
                includedModules = payloads.keys.toList(),
                failures = collected.failures
            )
        } finally {
            temporaryFiles.forEach { it.delete() }
            siteDataFiles.values.forEach { it.delete() }
        }
    }

    fun inspect(context: Context, input: InputStream): ModularBackupArchive.Parsed {
        val archive = ModularBackupArchive.read(
            input,
            context.packageName,
            File(context.cacheDir, "vian-backup-staging")
        )
        try {
            archive.modules[ModularBackupArchive.MODULE_PWAS]?.let { pwaPayload ->
                PwaBackupModule.validateBinaryEntries(pwaPayload, archive.binaryEntries)
            }
            return archive
        } catch (failure: Throwable) {
            archive.close()
            throw failure
        }
    }

    fun restore(
        context: Context,
        archive: ModularBackupArchive.Parsed,
        selectedModules: Set<String>,
        selectedPwaIds: Set<String> = emptySet()
    ): BackupRestoreReport {
        require(selectedModules.isNotEmpty()) { "Select at least one module to restore" }
        require(selectedModules.all { it in supportedModules && archive.modules.containsKey(it) }) {
            "A selected module is not present in this backup"
        }
        val includesPwas = ModularBackupArchive.MODULE_PWAS in selectedModules
        require(includesPwas == selectedPwaIds.isNotEmpty()) {
            "Choose one or more PWAs in the restore preview when restoring the PWA module"
        }

        selectedModules.filter { it != ModularBackupArchive.MODULE_PWAS }.forEach { module ->
            validateModule(module, archive.modules.getValue(module))
        }
        if (includesPwas) {
            PwaBackupModule.validateBinaryEntries(
                archive.modules.getValue(ModularBackupArchive.MODULE_PWAS),
                archive.binaryEntries
            )
            val allowedIds = PwaBackupModule.pwaSummaries(
                archive.modules.getValue(ModularBackupArchive.MODULE_PWAS)
            ).map { it.first }.toSet()
            require(selectedPwaIds.all { it in allowedIds }) { "A selected PWA is not present in this backup" }
        }

        // PWA restore is internally transactional and runs last. Its WebView storage is
        // applied on first launch after package staging; other modules retain snapshot rollback.
        val nonPwaModules = selectedModules - ModularBackupArchive.MODULE_PWAS
        val snapshots = linkedMapOf<String, JSONObject>()
        nonPwaModules.sorted().forEach { module ->
            snapshots[module] = exportModule(context, module)
        }

        val attempted = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val details = mutableListOf<String>()
        val orderedModules = nonPwaModules.sorted() +
            if (includesPwas) listOf(ModularBackupArchive.MODULE_PWAS) else emptyList()
        try {
            orderedModules.forEach { module ->
                attempted.add(module)
                if (module == ModularBackupArchive.MODULE_PWAS) {
                    val result = PwaBackupModule.restore(
                        context,
                        archive.modules.getValue(module),
                        archive.binaryEntries,
                        selectedPwaIds
                    )
                    warnings.addAll(result.warnings)
                    details.addAll(result.details)
                } else {
                    val outcome = applyModule(context, module, archive.modules.getValue(module))
                    warnings.addAll(outcome.warnings)
                    details.addAll(outcome.details)
                }
            }
            return BackupRestoreReport(restoredModules = attempted, warnings = warnings, details = details)
        } catch (failure: Throwable) {
            val rollbackErrors = mutableListOf<String>()
            attempted.asReversed().filter { it != ModularBackupArchive.MODULE_PWAS }.forEach { module ->
                try {
                    applyModule(context, module, snapshots.getValue(module), exactRollback = true)
                } catch (rollbackFailure: Throwable) {
                    rollbackErrors.add("${module}: ${rollbackFailure.message ?: rollbackFailure.javaClass.simpleName}")
                }
            }
            val detail = buildString {
                append("Backup restore failed: ")
                append(failure.message ?: failure.javaClass.simpleName)
                if (rollbackErrors.isNotEmpty()) {
                    append(". Non-PWA rollback was incomplete: ")
                    append(rollbackErrors.joinToString("; "))
                } else {
                    append(". Previously selected non-PWA modules were rolled back to their pre-restore snapshots.")
                }
            }
            throw IllegalStateException(detail, failure)
        }
    }

    private fun validateModule(module: String, payload: JSONObject) {
        val payloadBytes = payload.toString().toByteArray(Charsets.UTF_8)
        require(payloadBytes.isNotEmpty() && payloadBytes.size <= ModularBackupArchive.MAX_JSON_ENTRY_BYTES) {
            "$module backup payload exceeds the safe per-module archive size limit"
        }
        when (module) {
            ModularBackupArchive.MODULE_LAUNCHER -> validateLauncher(payload)
            ModularBackupArchive.MODULE_FIREWALL -> ModularFirewallBackup.validate(payload)
            ModularBackupArchive.MODULE_SIDEBAR -> SidebarBackupModule.validate(payload)
            ModularBackupArchive.MODULE_READER_SETTINGS -> ReaderSettingsBackupModule.validate(payload)
            ModularBackupArchive.MODULE_SCREEN_CAP -> ScreenCapBackupModule.validate(payload)
            ModularBackupArchive.MODULE_PWAS -> PwaBackupModule.validateMetadata(payload)
            else -> error("Unsupported backup module: $module")
        }
    }

    private fun exportModule(context: Context, module: String): JSONObject =
        when (module) {
            ModularBackupArchive.MODULE_LAUNCHER -> {
                val bytes = ByteArrayOutputStream()
                check(BackupHelper.exportBackup(context, bytes)) { "Launcher backup export failed" }
                JSONObject(bytes.toString(Charsets.UTF_8.name()))
            }
            ModularBackupArchive.MODULE_FIREWALL -> ModularFirewallBackup.export(context)
            ModularBackupArchive.MODULE_SIDEBAR -> SidebarBackupModule.export(context)
            ModularBackupArchive.MODULE_READER_SETTINGS -> ReaderSettingsBackupModule.export(context)
            ModularBackupArchive.MODULE_SCREEN_CAP -> ScreenCapBackupModule.export(context)
            else -> error("Unsupported backup module: $module")
        }

    private fun applyModule(
        context: Context,
        module: String,
        payload: JSONObject,
        exactRollback: Boolean = false
    ): ModuleRestoreOutcome =
        when (module) {
            ModularBackupArchive.MODULE_LAUNCHER -> {
                val warnings = launcherWarnings(context, payload)
                val bytes = payload.toString().toByteArray(Charsets.UTF_8)
                check(BackupHelper.importBackup(context, ByteArrayInputStream(bytes))) {
                    "Launcher restore failed"
                }
                ModuleRestoreOutcome(warnings = warnings)
            }
            ModularBackupArchive.MODULE_FIREWALL ->
                ModuleRestoreOutcome(warnings = ModularFirewallBackup.restore(context, payload))
            ModularBackupArchive.MODULE_SIDEBAR -> {
                val result = SidebarBackupModule.restoreDetailed(context, payload, exactRollback)
                ModuleRestoreOutcome(warnings = result.warnings, details = result.details)
            }
            ModularBackupArchive.MODULE_READER_SETTINGS -> {
                ReaderSettingsBackupModule.restore(context, payload, exactRollback)
                ModuleRestoreOutcome(
                    details = listOf(
                        "Reader settings restored",
                        if (payload.optInt("schemaVersion", 1) >= 2) {
                            "Book Tracker backup snapshots applied by backup origin key; existing local EPUB links preserved"
                        } else {
                            "Legacy Reader Settings archive: Book Tracker records left unchanged"
                        },
                        "EPUB binaries, Reader library and reading resume state were not restored"
                    )
                )
            }
            ModularBackupArchive.MODULE_SCREEN_CAP -> {
                ScreenCapBackupModule.restore(context, payload)
                ModuleRestoreOutcome(
                    details = listOf(
                        "Screenshot and recording preferences restored",
                        "A custom SAF save-folder permission may need to be granted again on another device"
                    )
                )
            }
            else -> error("Unsupported backup module: $module")
        }

    private fun launcherWarnings(context: Context, payload: JSONObject): List<String> {
        val warnings = linkedSetOf<String>()
        val items = payload.optJSONArray("grid_items") ?: return emptyList()
        if (payload.optJSONObject("config")?.optBoolean("appLockEnabled", false) == true) {
            warnings.add("App Lock is enabled in this backup, but its password hash and biometric/device enrollment are not transferred.")
        }
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val packageName = item.optString("package_name")
            if (packageName.isNotBlank()) {
                val installed = runCatching {
                    context.packageManager.getApplicationInfo(packageName, 0)
                }.isSuccess
                if (!installed) warnings.add("Launcher app is not installed: $packageName")
            }
            if (item.optInt("type", -1) == ITEM_TYPE_WIDGET && item.optInt("widget_id", -1) >= 0) {
                warnings.add("An Android widget position was preserved; it will be rebound with a new widget ID or shown as an unavailable placeholder.")
            }
            if (item.optInt("type", -1) == ITEM_TYPE_SHORTCUT &&
                item.optString("class_name") != SIDEBAR_ELEMENT_CLASS_NAME &&
                item.optString("shortcut_id").isNotBlank()) {
                warnings.add("A pinned shortcut ID cannot be transferred; its stale system ID was cleared.")
            }
        }
        return warnings.toList()
    }

    private fun validateLauncher(payload: JSONObject) {
        val version = payload.optInt("schema_version", 1)
        require(version in 1..2) { "Unsupported Launcher backup schema: $version" }
        BackupHelper.validateBackupPayload(payload)
    }
}
