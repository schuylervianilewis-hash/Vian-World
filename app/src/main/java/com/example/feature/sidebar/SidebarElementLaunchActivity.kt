package com.example.feature.sidebar

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.example.core.HandleManager
import com.example.core.LogKeeper
import com.example.core.SidebarElementLockStore
import com.example.feature.element.ElementActionDispatcher
import com.example.feature.element.ElementIdParser
import com.example.feature.element.ElementViewRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shura.home.activities.SimpleActivity
import shura.home.helpers.AppLockManager

/**
 * Central execution gate for Sidebar elements launched from the Launcher or Sidebar surfaces.
 * A locked element requires fresh authentication for each launch; no unlock session is recorded.
 */
class SidebarElementLaunchActivity : SimpleActivity() {

    private var containerId: String = "sidebar"
    private var closeSidebarAfterLaunch = false
    private var heavyConsumerTag: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        containerId = intent.getStringExtra(EXTRA_CONTAINER_ID) ?: "sidebar"
        closeSidebarAfterLaunch = intent.getBooleanExtra(EXTRA_CLOSE_SIDEBAR, false)
        heavyConsumerTag = intent.getStringExtra(EXTRA_HEAVY_CONSUMER_TAG).orEmpty()

        val elementId = intent.getStringExtra(EXTRA_ELEMENT_ID)
        if (elementId.isNullOrBlank()) {
            finish()
            return
        }
        val title = intent.getStringExtra(EXTRA_ELEMENT_TITLE).orEmpty().ifBlank { "Sidebar element" }

        if (intent.getBooleanExtra(EXTRA_UNLOCK_ONLY, false)) {
            authenticateAndUnlock(elementId, title)
            return
        }
        if (intent.getBooleanExtra(EXTRA_AUTH_ONLY, false)) {
            authenticateOnly(elementId, title)
            return
        }

        val item = ElementIdParser.parse(this, elementId)
        if (item == null) {
            Toast.makeText(this, "This Sidebar element is no longer available", Toast.LENGTH_SHORT).show()
            LogKeeper.log(this, TAG, "Unable to resolve Sidebar element: $elementId")
            finish()
            return
        }
        authorizeAndExecute(elementId, title, item)
    }

    private fun authorizeAndExecute(elementId: String, title: String, item: SidebarItem) {
        lifecycleScope.launch(Dispatchers.IO) {
            val locked = try {
                SidebarElementLockStore.isLocked(this@SidebarElementLaunchActivity, elementId)
            } catch (error: Exception) {
                LogKeeper.logError(this@SidebarElementLaunchActivity, TAG, "Unable to read Sidebar element lock state", error)
                null
            }
            withContext(Dispatchers.Main) {
                if (locked == null) {
                    Toast.makeText(this@SidebarElementLaunchActivity, "Could not verify this element's lock state", Toast.LENGTH_SHORT).show()
                    finish()
                } else if (locked) {
                    AppLockManager.authenticateAndLaunch(
                        activity = this@SidebarElementLaunchActivity,
                        packageName = AppLockManager.getSidebarElementLockKey(elementId),
                        appTitle = title,
                        onError = {
                            Toast.makeText(this@SidebarElementLaunchActivity, "Authentication required to open this element", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        recordSession = false,
                        onSuccess = { executeSidebarItem(item, elementId) }
                    )
                } else {
                    executeSidebarItem(item, elementId)
                }
            }
        }
    }

    private fun authenticateAndUnlock(elementId: String, title: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val locked = try {
                SidebarElementLockStore.isLocked(this@SidebarElementLaunchActivity, elementId)
            } catch (error: Exception) {
                LogKeeper.logError(this@SidebarElementLaunchActivity, TAG, "Unable to read Sidebar element lock state", error)
                null
            }
            withContext(Dispatchers.Main) {
                when (locked) {
                    null -> {
                        Toast.makeText(this@SidebarElementLaunchActivity, "Could not verify this element's lock state", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    false -> finish()
                    true -> AppLockManager.authenticateAndLaunch(
                        activity = this@SidebarElementLaunchActivity,
                        packageName = AppLockManager.getSidebarElementLockKey(elementId),
                        appTitle = title,
                        onError = {
                            Toast.makeText(this@SidebarElementLaunchActivity, "Authentication required to unlock this element", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        recordSession = false,
                        onSuccess = {
                            lifecycleScope.launch(Dispatchers.IO) {
                                val unlocked = try {
                                    SidebarElementLockStore.setLocked(this@SidebarElementLaunchActivity, elementId, title, false)
                                } catch (error: Exception) {
                                    LogKeeper.logError(this@SidebarElementLaunchActivity, TAG, "Unable to remove Sidebar element lock", error)
                                    false
                                }
                                withContext(Dispatchers.Main) {
                                    if (unlocked) {
                                        setResult(RESULT_OK)
                                        Toast.makeText(this@SidebarElementLaunchActivity, "Sidebar element unlocked", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(this@SidebarElementLaunchActivity, "Could not unlock this Sidebar element", Toast.LENGTH_SHORT).show()
                                    }
                                    finish()
                                }
                            }
                        }
                    )
                }
            }
        }
    }


    private fun authenticateOnly(elementId: String, title: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val locked = try {
                SidebarElementLockStore.isLocked(this@SidebarElementLaunchActivity, elementId)
            } catch (error: Exception) {
                LogKeeper.logError(this@SidebarElementLaunchActivity, TAG, "Unable to verify widget lock state", error)
                null
            }
            withContext(Dispatchers.Main) {
                when (locked) {
                    null -> {
                        Toast.makeText(this@SidebarElementLaunchActivity, "Could not verify this widget's lock state", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    false -> {
                        sendBroadcast(Intent(ACTION_ELEMENT_AUTHENTICATED)
                            .putExtra(EXTRA_ELEMENT_ID, elementId).setPackage(packageName))
                        finish()
                    }
                    true -> AppLockManager.authenticateAndLaunch(
                        activity = this@SidebarElementLaunchActivity,
                        packageName = AppLockManager.getSidebarElementLockKey(elementId),
                        appTitle = title,
                        onError = {
                            Toast.makeText(this@SidebarElementLaunchActivity, "Authentication required to use this widget", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        recordSession = false,
                        onSuccess = {
                            sendBroadcast(Intent(ACTION_ELEMENT_AUTHENTICATED)
                                .putExtra(EXTRA_ELEMENT_ID, elementId).setPackage(packageName))
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (heavyConsumerTag.isNotBlank()) {
            val releaseResult = try {
                com.example.core.ipc.HeavyProcessHost.getInstance(this)
                    .requestReleaseConsumer(heavyConsumerTag)
            } catch (error: Throwable) {
                com.example.core.ipc.IpcResult.error(
                    com.example.core.ipc.IpcErrorCode.UNKNOWN_ERROR,
                    error.message ?: "Heavy consumer release failed"
                )
            }
            LogKeeper.log(
                this,
                TAG,
                "HEAVY_CONSUMER_RELEASE_RESULT id=$heavyConsumerTag success=${releaseResult.success}"
            )
            heavyConsumerTag = ""
        }
        super.onDestroy()
    }

    private fun executeSidebarItem(item: SidebarItem, elementId: String) {
        when (item) {
            is SidebarItem.Folder -> showFolder(item)
            is SidebarItem.Widget -> {
                Toast.makeText(
                    this,
                    "Android widgets must be managed through the launcher's widget picker",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
            is SidebarItem.Spacer -> {
                Toast.makeText(this, "This Sidebar item has no action", Toast.LENGTH_SHORT).show()
                finish()
            }
            else -> {
                val handled = ElementActionDispatcher.execute(
                    context = this,
                    item = item,
                    containerId = containerId,
                    onShowFolder = { showFolder(it) },
                    onShowWidget = { widget -> showSidebarPopupWidget(widget) }
                )
                if (!handled) {
                    Toast.makeText(this, "Unable to open this Sidebar element", Toast.LENGTH_SHORT).show()
                }
                val shouldClose = closeSidebarAfterLaunch && SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(item)
                LogKeeper.log(this, TAG, "ELEMENT_LAUNCH_RESULT element=${item.id} route=${item::class.java.simpleName} handled=$handled closeRequested=$shouldClose")
                if (shouldClose && handled) {
                    // This Activity runs in :heavy. Use the existing authenticated Heavy-to-Main
                    // Binder callback; the old package broadcast had no reliable close receiver.
                    val closeResult = try {
                        com.example.core.ipc.HeavyProcessHost.getInstance(this)
                            .requestCloseSidebar(containerId)
                    } catch (error: Throwable) {
                        LogKeeper.logError(this, TAG, "Sidebar close IPC threw for element=${item.id}", error)
                        com.example.core.ipc.IpcResult.error(
                            com.example.core.ipc.IpcErrorCode.UNKNOWN_ERROR,
                            error.message ?: "Sidebar close IPC failed"
                        )
                    }
                    LogKeeper.log(
                        this,
                        TAG,
                        "SIDEBAR_CLOSE_IPC_RESULT element=${item.id} success=${closeResult.success} message=${closeResult.message}"
                    )
                } else if (shouldClose) {
                    LogKeeper.log(this, TAG, "SIDEBAR_CLOSE_SKIPPED_FAILED_LAUNCH element=${item.id}")
                }
                if (item !is SidebarItem.PopupWidget) finish()
            }
        }
    }

    private fun showSidebarPopupWidget(widget: SidebarItem.PopupWidget) {
        val appWidgetInfo = AppWidgetManager.getInstance(this).getAppWidgetInfo(widget.widgetId)
        if (appWidgetInfo == null) {
            Toast.makeText(this, "This Sidebar widget is no longer available", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        try {
            val renderer = ElementViewRenderer(
                context = this,
                prefs = getSharedPreferences(HandleManager.PREFS_NAME, android.content.Context.MODE_PRIVATE),
                scope = lifecycleScope,
                containerId = containerId,
                pageId = "launcher_home",
                onDimSidebar = { dimmed -> if (!dimmed && !isFinishing) finish() }
            )
            renderer.showWidgetPopup(window.decorView, widget)
        } catch (error: Exception) {
            LogKeeper.logError(this, TAG, "Unable to show Sidebar popup widget " + widget.id, error)
            Toast.makeText(this, "Unable to open this Sidebar widget", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun showFolder(folder: SidebarItem.Folder) {
        if (folder.items.isEmpty()) {
            Toast.makeText(this, "This Sidebar folder is empty", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val labels = folder.items.map { id ->
            ElementIdParser.parse(this, id)?.label ?: id.substringAfter(":").ifBlank { "Element" }
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(folder.name)
            .setItems(labels) { _, which ->
                val childId = folder.items[which]
                val child = ElementIdParser.parse(this, childId)
                if (child != null) {
                    // The folder itself is a keep-open action. Recompute the close disposition
                    // for each selected child so locked app/PWA launches close Sidebar too,
                    // while child toggles and mini-app actions still leave Sidebar open.
                    closeSidebarAfterLaunch =
                        SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(child)
                    LogKeeper.log(
                        this,
                        TAG,
                        "FOLDER_CHILD_DISPOSITION element=$childId route=${child::class.java.simpleName} closeSidebar=$closeSidebarAfterLaunch"
                    )
                    authorizeAndExecute(childId, child.label, child)
                } else {
                    Toast.makeText(this, "This folder item is no longer available", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    companion object {
        const val EXTRA_ELEMENT_ID = "ELEMENT_ID"
        const val EXTRA_ELEMENT_TITLE = "ELEMENT_TITLE"
        const val EXTRA_UNLOCK_ONLY = "UNLOCK_ONLY"
        const val EXTRA_AUTH_ONLY = "AUTH_ONLY"
        const val ACTION_ELEMENT_AUTHENTICATED = "com.example.SIDEBAR_ELEMENT_AUTHENTICATED"
        const val EXTRA_CONTAINER_ID = "CONTAINER_ID"
        const val EXTRA_CLOSE_SIDEBAR = "CLOSE_SIDEBAR"
        const val EXTRA_HEAVY_CONSUMER_TAG = "HEAVY_CONSUMER_TAG"
        private const val TAG = "SidebarElementLaunch"
    }
}
