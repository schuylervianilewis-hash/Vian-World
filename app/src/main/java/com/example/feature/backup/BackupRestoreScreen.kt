package com.example.feature.backup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.AppDatabase
import com.example.data.PwaEntity
import com.example.feature.pwa.PwaBackupCaptureCoordinatorActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.io.File
import java.util.ArrayList

private data class BackupModuleChoice(
    val id: String,
    val title: String,
    val description: String
)

private val backupModuleChoices = listOf(
    BackupModuleChoice(
        ModularBackupArchive.MODULE_LAUNCHER,
        "Launcher",
        "Home screen, folders, launcher preferences, gestures, app lists and custom icons."
    ),
    BackupModuleChoice(
        ModularBackupArchive.MODULE_FIREWALL,
        "Firewall",
        "Safe Firewall settings, app rules, blocklists, forwarding rules and domain exceptions. WireGuard is excluded."
    ),
    BackupModuleChoice(
        ModularBackupArchive.MODULE_SIDEBAR,
        "Sidebar",
        "All handles, gestures and persisted containers; full page configuration and elements; Hybrid/Apps/Widgets Grid content; supported metadata and icons; Scheduler reminders, App Tracker whitelist and notification filters."
    ),
    BackupModuleChoice(
        ModularBackupArchive.MODULE_READER_SETTINGS,
        "Reader Settings & Book Tracker",
        "Reader appearance, auto-scroll and text-to-speech settings, plus Book Tracker records. EPUB binaries, Reader library, reading resume state and SAF folder grants are excluded."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportSelection by remember {
        mutableStateOf(backupModuleChoices.map { it.id }.toSet())
    }
    var restoreSelection by remember { mutableStateOf(emptySet<String>()) }
    var parsedArchive by remember { mutableStateOf<ModularBackupArchive.Parsed?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pwaBackupEnabled by remember { mutableStateOf(false) }
    var showPwaBackupDialog by remember { mutableStateOf(false) }
    var installedPwas by remember { mutableStateOf(emptyList<PwaEntity>()) }
    var pwaDialogSelection by remember { mutableStateOf(emptySet<String>()) }
    var selectedPwaBackupIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingExportModules by remember { mutableStateOf(emptySet<String>()) }
    var pendingPwaSiteDataFiles by remember { mutableStateOf(emptyMap<String, File>()) }
    var restorePwaItems by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var restorePwaSelection by remember { mutableStateOf(emptySet<String>()) }

    DisposableEffect(parsedArchive) {
        val heldArchive = parsedArchive
        onDispose { heldArchive?.close() }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri == null) {
            pendingPwaSiteDataFiles.values.forEach { it.delete() }
            pendingPwaSiteDataFiles = emptyMap()
            busy = false
            status = "Backup creation cancelled."
        } else {
            val selected = pendingExportModules
            val selectedPwaIds = if (ModularBackupArchive.MODULE_PWAS in selected) selectedPwaBackupIds else emptySet()
            val siteDataFiles = pendingPwaSiteDataFiles
            busy = true
            status = "Creating backup…"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the selected destination")
                        output.use {
                            ModularBackupManager.export(context, selected, it, selectedPwaIds, siteDataFiles)
                        }
                    }.also {
                        siteDataFiles.values.forEach { file -> file.delete() }
                    }
                }
                pendingPwaSiteDataFiles = emptyMap()
                busy = false
                status = result.fold(
                    onSuccess = { "Backup created with ${selected.size} module(s)${if (selectedPwaIds.isNotEmpty()) " and ${selectedPwaIds.size} PWA(s)" else ""}." },
                    onFailure = { "Backup failed: ${it.message ?: "unknown error"}" }
                )
            }
        }
    }

    val capturePwas = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val ids = result.data?.getStringArrayListExtra(PwaBackupCaptureCoordinatorActivity.EXTRA_CAPTURED_IDS)
            val paths = result.data?.getStringArrayListExtra(PwaBackupCaptureCoordinatorActivity.EXTRA_CAPTURED_PATHS)
            if (ids != null && paths != null && ids.size == selectedPwaBackupIds.size && ids.size == paths.size) {
                pendingPwaSiteDataFiles = ids.zip(paths).associate { it.first to File(it.second) }
                createDocument.launch("vian-world-backup.zip")
            } else {
                paths?.forEach { File(it).delete() }
                pendingPwaSiteDataFiles = emptyMap()
                busy = false
                status = "PWA site-data capture returned an incomplete result. No backup was created."
            }
        } else {
            busy = false
            status = "PWA backup preparation failed: " +
                (result.data?.getStringExtra(PwaBackupCaptureCoordinatorActivity.EXTRA_ERROR) ?: "capture cancelled")
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Validating backup…"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("Could not open the selected backup")
                        input.use { ModularBackupManager.inspect(context, it) }
                    }
                }
                busy = false
                result.fold(
                    onSuccess = { archive ->
                        parsedArchive = archive
                        restoreSelection = archive.modules.keys - ModularBackupArchive.MODULE_PWAS
                        restorePwaItems = archive.modules[ModularBackupArchive.MODULE_PWAS]
                            ?.let(PwaBackupModule::pwaSummaries)
                            ?: emptyList()
                        restorePwaSelection = restorePwaItems.map { it.first }.toSet()
                        status = "Backup validated. Choose which modules and PWAs to restore."
                    },
                    onFailure = {
                        parsedArchive?.close()
                        parsedArchive = null
                        restoreSelection = emptySet()
                        restorePwaItems = emptyList()
                        restorePwaSelection = emptySet()
                        status = "Backup rejected: ${it.message ?: "invalid archive"}"
                    }
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Create one ZIP backup with independently selectable modules, or restore selected modules from an existing ZIP.",
                style = MaterialTheme.typography.bodyMedium
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Create backup", style = MaterialTheme.typography.titleMedium)
                    backupModuleChoices.forEach { choice ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = choice.id in exportSelection,
                                enabled = !busy,
                                onCheckedChange = { checked ->
                                    exportSelection = if (checked) exportSelection + choice.id
                                    else exportSelection - choice.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(choice.title, style = MaterialTheme.typography.bodyLarge)
                                Text(choice.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = pwaBackupEnabled,
                            enabled = !busy,
                            onCheckedChange = { checked ->
                                if (!checked) {
                                    pwaBackupEnabled = false
                                    selectedPwaBackupIds = emptySet()
                                    pwaDialogSelection = emptySet()
                                } else {
                                    scope.launch {
                                        val apps = withContext(Dispatchers.IO) {
                                            AppDatabase.getDatabase(context).pwaDao().getAllSync()
                                        }
                                        installedPwas = apps
                                        if (apps.isEmpty()) {
                                            status = "No installed PWAs are available to include."
                                        } else {
                                            pwaDialogSelection = selectedPwaBackupIds.intersect(apps.map { it.id }.toSet())
                                            showPwaBackupDialog = true
                                        }
                                    }
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include Offline PWAs", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (pwaBackupEnabled) "${selectedPwaBackupIds.size} PWA(s) selected"
                                else "Optional · off by default · select installed PWAs",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Button(
                        onClick = {
                            pendingExportModules = exportSelection +
                                if (pwaBackupEnabled) setOf(ModularBackupArchive.MODULE_PWAS) else emptySet()
                            pendingPwaSiteDataFiles = emptyMap()
                            if (pwaBackupEnabled) {
                                busy = true
                                status = "Preparing selected PWA data…"
                                capturePwas.launch(
                                    Intent(context, PwaBackupCaptureCoordinatorActivity::class.java)
                                        .putStringArrayListExtra(
                                            PwaBackupCaptureCoordinatorActivity.EXTRA_PWA_IDS,
                                            ArrayList(selectedPwaBackupIds.sorted())
                                        )
                                )
                            } else {
                                createDocument.launch("vian-world-backup.zip")
                            }
                        },
                        enabled = !busy && (exportSelection.isNotEmpty() || pwaBackupEnabled),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create ZIP backup")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Restore backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose a Vian World ZIP backup. Its contents are validated before any restore begins.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { openDocument.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Choose backup ZIP")
                    }

                    parsedArchive?.let { archive ->
                        HorizontalDivider()
                        Text("Backup preview", style = MaterialTheme.typography.titleSmall)
                        Text("App version: ${archive.appVersion}")
                        Text(
                            "Created: " + if (archive.createdAt > 0L) {
                                DateFormat.getDateTimeInstance().format(Date(archive.createdAt))
                            } else "Unknown"
                        )
                        backupModuleChoices.filter { it.id in archive.modules }.forEach { choice ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = choice.id in restoreSelection,
                                    enabled = !busy,
                                    onCheckedChange = { checked ->
                                        restoreSelection = if (checked) restoreSelection + choice.id
                                        else restoreSelection - choice.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(choice.title, style = MaterialTheme.typography.bodyLarge)
                                    Text(choice.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (restorePwaItems.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Offline PWAs", style = MaterialTheme.typography.titleSmall)
                            Text("Select which original dist packages and persistent site data to restore.", style = MaterialTheme.typography.bodySmall)
                            restorePwaItems.forEach { (id, name) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = id in restorePwaSelection,
                                        enabled = !busy,
                                        onCheckedChange = { checked ->
                                            restorePwaSelection = if (checked) restorePwaSelection + id
                                            else restorePwaSelection - id
                                        }
                                    )
                                    Text(name, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        Text(
                            "Not included: WireGuard profiles or secrets, floating mini-app runtime data, EPUB binaries, Reader library/resume state and SAF folder grants, PWA cookies/active login sessions and sessionStorage, App Lock credentials and biometric enrollment, Notification History records or its pending buffer, pinned shortcut IDs, active notifications and media sessions. Reader Settings and Book Tracker records are included when that module is selected. Android widget positions/provider hints are preserved, but widget instances must be rebound on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = {
                                val selected = restoreSelection +
                                    if (restorePwaSelection.isNotEmpty()) setOf(ModularBackupArchive.MODULE_PWAS) else emptySet()
                                val selectedPwas = if (ModularBackupArchive.MODULE_PWAS in selected) restorePwaSelection else emptySet()
                                busy = true
                                status = "Restoring selected modules…"
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            ModularBackupManager.restore(context, archive, selected, selectedPwas)
                                        }
                                    }
                                    busy = false
                                    status = result.fold(
                                        onSuccess = {
                                            parsedArchive = null
                                            restoreSelection = emptySet()
                                            restorePwaItems = emptyList()
                                            restorePwaSelection = emptySet()
                                            val restored = "Restored: ${it.restoredModules.joinToString(", ")}."
                                            val details = it.details.joinToString(" ")
                                            val warningText = if (it.warnings.isEmpty()) "" else
                                                " Warnings: " + it.warnings.take(8).joinToString(" ")
                                            listOf(restored, details, warningText).filter { part -> part.isNotBlank() }.joinToString(" ")
                                        },
                                        onFailure = { "Restore failed: ${it.message ?: "unknown error"}" }
                                    )
                                }
                            },
                            enabled = !busy && (restoreSelection.isNotEmpty() || restorePwaSelection.isNotEmpty()),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restore selected modules")
                        }
                    }
                }
            }

            if (busy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(1.dp))
                }
            }
            status?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    if (showPwaBackupDialog) {
        AlertDialog(
            onDismissRequest = { showPwaBackupDialog = false },
            title = { Text("Select PWAs to back up") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    installedPwas.forEach { pwa ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = pwa.id in pwaDialogSelection,
                                onCheckedChange = { checked ->
                                    pwaDialogSelection = if (checked) pwaDialogSelection + pwa.id
                                    else pwaDialogSelection - pwa.id
                                }
                            )
                            Text(pwa.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedPwaBackupIds = pwaDialogSelection
                        pwaBackupEnabled = pwaDialogSelection.isNotEmpty()
                        showPwaBackupDialog = false
                        status = if (pwaBackupEnabled) {
                            "${selectedPwaBackupIds.size} PWA(s) will be included in the Full App Backup."
                        } else {
                            "No PWAs selected; PWA backup remains off."
                        }
                    }
                ) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPwaBackupDialog = false
                        pwaBackupEnabled = selectedPwaBackupIds.isNotEmpty()
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
