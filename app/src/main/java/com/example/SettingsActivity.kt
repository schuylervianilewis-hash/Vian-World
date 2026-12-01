package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.core.HandleService
import com.example.core.LogKeeper
import com.example.feature.settings.NetSpeedSettingsScreen
import com.example.feature.settings.OverlayExclusionsSettingsScreen
import com.example.feature.backup.BackupRestoreScreen
import com.example.feature.settings.PermissionManagerScreen
import com.example.feature.settings.ScreenCapSettingsScreen
import com.example.feature.settings.handle.HandleSettingsScreen
import eu.faircode.netguard.ShieldControl

/**
 * SettingsActivity: Dedicated Settings management activity running in the Heavy process (:heavy).
 * Manages floating Handles, multi-gesture bindings, permissions, and diagnostic logging.
 */
class SettingsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_RESTORE_READER_INSTANCE_ID = "extra_restore_reader_instance_id"
    }

    private var restoreReaderInstanceId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LogKeeper.log(this, "SettingsActivity", "onCreate entered")
        restoreReaderInstanceId = intent?.getStringExtra(EXTRA_RESTORE_READER_INSTANCE_ID)

        try {
            val startRoute = intent.getStringExtra("start_route") ?: "main"
            setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        SettingsNavigationApp(
                            initialRoute = startRoute,
                            onFinish = { finish() }
                        )
                    }
                }
            }
            LogKeeper.log(this, "SettingsActivity", "onCreate setContent executed successfully")
        } catch (t: Throwable) {
            LogKeeper.logError(this, "SettingsActivity", "Exception during onCreate", t)
            throw t
        }
    }

    override fun onDestroy() {
        val targetId = restoreReaderInstanceId
        if (isFinishing && !targetId.isNullOrBlank()) {
            try {
                com.example.feature.reader.ReaderEventManager.notifyExternalActivityClosed(this, targetId)
                com.example.core.ipc.HeavyProcessHost.getInstance(this).requestMainAction(
                    com.example.core.ipc.MainCommandRequest(
                        requestId = java.util.UUID.randomUUID().toString(),
                        action = com.example.core.ipc.MainActionType.CUSTOM,
                        targetId = "READER_ACTION",
                        parameters = mapOf(
                            "subAction" to "RESTORE_READER",
                            "instanceId" to targetId
                        )
                    )
                )
            } catch (_: Throwable) {}
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // Retry after returning from Android's overlay-permission settings screen.
        HandleService.startIfConfigured(this)
    }
}

@Composable
fun SettingsNavigationApp(initialRoute: String, onFinish: () -> Unit) {
    val context = LocalContext.current
    val backStack = remember {
        val stack = mutableStateListOf("main")
        if (initialRoute != "main") {
            stack.add(initialRoute)
        }
        stack
    }
    val currentRoute = backStack.lastOrNull() ?: "main"

    fun navigateTo(route: String) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.size - 1)
        } else {
            onFinish()
        }
    }

    BackHandler {
        navigateBack()
    }

    when {
        currentRoute == "handles" || currentRoute.startsWith("pages_") || currentRoute.startsWith("handle_") -> {
            HandleSettingsScreen(
                initialRoute = currentRoute,
                onNavigateBack = { navigateBack() }
            )
        }
        currentRoute == "netspeed" || currentRoute == "speed" -> {
            NetSpeedSettingsScreen(
                onBack = { navigateBack() }
            )
        }
        currentRoute == "overlay_exclusions" -> {
            OverlayExclusionsSettingsScreen(onBack = { navigateBack() })
        }
        currentRoute == "permissions" -> {
            PermissionManagerScreen(
                onContinue = { navigateBack() },
                isFirstLaunch = false
            )
        }
        currentRoute == "call_recorder" -> {
            com.example.feature.settings.CallRecorderSettingsScreen(
                onBack = { navigateBack() }
            )
        }
        currentRoute == "screencap" || currentRoute == "record" -> {
            ScreenCapSettingsScreen(
                onBack = { navigateBack() }
            )
        }
        currentRoute == "pwa_links" -> {
            com.example.feature.settings.PwaLinksManagerScreen(onBack = { navigateBack() })
        }
        currentRoute == "backup" -> {
            BackupRestoreScreen(onBack = { navigateBack() })
        }
        currentRoute == "reader_settings" || currentRoute == "reader" -> {
            com.example.feature.settings.ReaderSettingsScreen(onBack = { navigateBack() })
        }
        currentRoute == com.example.feature.settings.ROUTE_DICTIONARY_SETTINGS ||
            currentRoute == com.example.feature.settings.ROUTE_DICTIONARY_TRANSLATION_SETTINGS ||
            currentRoute == com.example.feature.settings.ROUTE_LEGACY_TRANSLATION_SETTINGS -> {
            com.example.feature.settings.DictionarySettingsScreen(onBack = { navigateBack() })
        }
        else -> {
            MainSettingsScreen(
                onNavigateToHandles = { navigateTo("handles") },
                onNavigateToNetSpeed = { navigateTo("netspeed") },
                onNavigateToOverlayExclusions = { navigateTo("overlay_exclusions") },
                onNavigateToCallRecorder = { navigateTo("call_recorder") },
                onNavigateToScreenCap = { navigateTo("screencap") },
                onNavigateToPermissions = { navigateTo("permissions") },
                onNavigateToShield = { context.startActivity(ShieldControl.createOpenShieldIntent(context)) },
                onNavigateToBackup = { navigateTo("backup") },
                onNavigateToReaderSettings = { navigateTo("reader_settings") },
                onNavigateToDictionary = { navigateTo(com.example.feature.settings.ROUTE_DICTIONARY_SETTINGS) },
                onNavigateToPwaLinks = { navigateTo("pwa_links") },
                onBack = onFinish
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainSettingsScreen(
    onNavigateToHandles: () -> Unit,
    onNavigateToNetSpeed: () -> Unit,
    onNavigateToOverlayExclusions: () -> Unit,
    onNavigateToCallRecorder: () -> Unit,
    onNavigateToScreenCap: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToShield: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onNavigateToReaderSettings: () -> Unit = {},
    onNavigateToDictionary: () -> Unit = {},
    onNavigateToPwaLinks: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("settings_main_list")
        ) {
            item {
                ListItem(
                    headlineContent = { Text("Handles & Sidebar") },
                    supportingContent = { Text("Customize trigger handles, edge gestures, and sidebar placement") },
                    modifier = Modifier
                        .clickable { onNavigateToHandles() }
                        .testTag("settings_item_handles")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Privacy Mode") },
                    supportingContent = { Text("Automatically hide Vian visual overlays in selected sensitive apps") },
                    modifier = Modifier.clickable { onNavigateToOverlayExclusions() }
                        .testTag("settings_item_overlay_exclusions")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Internet Speed Monitor") },
                    supportingContent = { Text("Configure status bar speed indicators, units, and app data usage") },
                    modifier = Modifier
                        .clickable { onNavigateToNetSpeed() }
                        .testTag("settings_item_netspeed")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Call Recorder") },
                    supportingContent = { Text("Configure phone call recording rules, audio format, and browse recordings") },
                    modifier = Modifier
                        .clickable { onNavigateToCallRecorder() }
                        .testTag("settings_item_call_recorder")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Record") },
                    supportingContent = { Text("Screenshot and screen recording location") },
                    modifier = Modifier
                        .clickable { onNavigateToScreenCap() }
                        .testTag("settings_item_record")
                )
                HorizontalDivider()
            }

            item {
                ListItem(
                    headlineContent = { Text("Reader Settings") },
                    supportingContent = { Text("Reading appearance, progress and Reader preferences") },
                    modifier = Modifier
                        .clickable { onNavigateToReaderSettings() }
                        .testTag("settings_item_reader")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Dictionary & Translation") },
                    supportingContent = { Text("Manage offline dictionaries and Translation availability") },
                    modifier = Modifier
                        .clickable { onNavigateToDictionary() }
                        .testTag("settings_item_dictionary")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Shield") },
                    supportingContent = { Text("Open Firewall protection, app rules, and connection controls") },
                    modifier = Modifier
                        .clickable { onNavigateToShield() }
                        .testTag("settings_item_shield")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Vian Permission") },
                    supportingContent = { Text("Complete Sidebar setup and review required system permissions") },
                    modifier = Modifier
                        .clickable { onNavigateToPermissions() }
                        .testTag("settings_item_permissions")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Log Keeper") },
                    supportingContent = { Text("View diagnostic running events and crash reports") },
                    modifier = Modifier
                        .clickable {
                            val intent = Intent(context, LogKeeperActivity::class.java).apply {
                                putExtra(LogKeeperActivity.EXTRA_LAUNCH_SOURCE, LogKeeperActivity.SOURCE_SETTINGS)
                            }
                            context.startActivity(intent)
                        }
                        .testTag("settings_item_log_keeper")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Launcher Settings") },
                    supportingContent = { Text("Customize the Home screen, app drawer, gestures, widgets, and launcher behaviour") },
                    modifier = Modifier
                        .clickable {
                            context.startActivity(
                                Intent(context, shura.home.activities.SettingsActivity::class.java)
                            )
                        }
                        .testTag("settings_item_launcher")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("PWA & Links Manager") },
                    supportingContent = { Text("Manage saved offline PWAs and website links") },
                    modifier = Modifier
                        .clickable { onNavigateToPwaLinks() }
                        .testTag("settings_item_pwa_links")
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text("Backup & Restore") },
                    supportingContent = { Text("Create or selectively restore a modular Vian World ZIP backup") },
                    modifier = Modifier
                        .clickable { onNavigateToBackup() }
                        .testTag("settings_item_backup_restore")
                )
                HorizontalDivider()
            }
        }
    }
}
