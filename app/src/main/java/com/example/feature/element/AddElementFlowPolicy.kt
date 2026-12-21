package com.example.feature.element

import org.json.JSONArray
import org.json.JSONObject

internal enum class AddElementDestination {
    LAUNCHER_HOME,
    FLOATING_TRIGGER,
    HANDLE_GESTURE,
    FOLDER,
    HYBRID_GRID,
    APPS_GRID
}

internal data class AddElementCapabilities(
    val destination: AddElementDestination,
    val showFullSizeWidget: Boolean,
    val showPopupWidget: Boolean,
    val showFolder: Boolean,
    val showFloatingTrigger: Boolean,
    val showQuickCalls: Boolean
)

/**
 * Single source of truth for which Add Element choices can be placed in each destination.
 * Widget Grid has its own picker and Floating Trigger / Launcher Home retain their legacy flows.
 */
internal fun shouldShowPrivacySecurityPicker(isFloatingTriggerSelection: Boolean): Boolean =
    !isFloatingTriggerSelection

internal object AddElementCapabilityPolicy {
    fun resolve(
        isLauncherHomePicker: Boolean,
        isFloatingTriggerSelection: Boolean,
        isHandleGestureSelection: Boolean,
        isFolderDestination: Boolean,
        isHybridGrid: Boolean
    ): AddElementCapabilities {
        val destination = when {
            isLauncherHomePicker -> AddElementDestination.LAUNCHER_HOME
            isFloatingTriggerSelection -> AddElementDestination.FLOATING_TRIGGER
            isHandleGestureSelection -> AddElementDestination.HANDLE_GESTURE
            isFolderDestination -> AddElementDestination.FOLDER
            isHybridGrid -> AddElementDestination.HYBRID_GRID
            else -> AddElementDestination.APPS_GRID
        }

        return when (destination) {
            AddElementDestination.LAUNCHER_HOME -> AddElementCapabilities(
                destination, showFullSizeWidget = true, showPopupWidget = true,
                showFolder = true, showFloatingTrigger = true, showQuickCalls = true
            )
            AddElementDestination.FLOATING_TRIGGER -> AddElementCapabilities(
                destination, showFullSizeWidget = false, showPopupWidget = false,
                showFolder = false, showFloatingTrigger = false, showQuickCalls = true
            )
            AddElementDestination.HANDLE_GESTURE -> AddElementCapabilities(
                destination, showFullSizeWidget = false, showPopupWidget = false,
                showFolder = false, showFloatingTrigger = true, showQuickCalls = true
            )
            AddElementDestination.FOLDER -> AddElementCapabilities(
                destination, showFullSizeWidget = false, showPopupWidget = false,
                showFolder = false, showFloatingTrigger = false, showQuickCalls = false
            )
            AddElementDestination.HYBRID_GRID -> AddElementCapabilities(
                destination, showFullSizeWidget = true, showPopupWidget = true,
                showFolder = true, showFloatingTrigger = true, showQuickCalls = true
            )
            AddElementDestination.APPS_GRID -> AddElementCapabilities(
                destination, showFullSizeWidget = false, showPopupWidget = false,
                showFolder = true, showFloatingTrigger = true, showQuickCalls = true
            )
        }
    }
}

/** Child pickers are reopened after successful selections for ordinary multi-add destinations. */
internal fun shouldReopenAddElementChildPicker(
    isMultiAddSession: Boolean,
    isHybridGrid: Boolean,
    requestCode: Int,
    isLauncherHomePicker: Boolean = false,
    isFloatingTriggerSelection: Boolean = false,
    isHandleGestureSelection: Boolean = false
): Boolean = !isLauncherHomePicker &&
    !isFloatingTriggerSelection &&
    !isHandleGestureSelection &&
    requestCode != 700 &&
    (isMultiAddSession || isHybridGrid)

/**
 * Holds Folder editor changes in memory until the explicit Folder-editor Save action.
 * The original JSON object is copied so metadata unknown to this editor is not discarded.
 */
internal class FolderEditTransaction(
    private val folderUuid: String,
    originalFolderJson: String?,
    initialChildren: List<String>
) {
    private val originalMetadata = try {
        JSONObject(originalFolderJson ?: "{}")
    } catch (_: Exception) {
        JSONObject()
    }
    private val pendingChildren = initialChildren.toMutableList()
    private var committedFolderId: String? = null

    fun replaceChildren(children: List<String>) {
        pendingChildren.clear()
        pendingChildren.addAll(children.filter { it.isNotBlank() })
        committedFolderId = null
    }

    fun pendingChildren(): List<String> = pendingChildren.toList()

    fun commit(
        name: String,
        colorHex: String,
        folderStyle: Int,
        popupColumns: Int,
        popupRows: Int
    ): String {
        val json = JSONObject(originalMetadata.toString()).apply {
            put("name", name)
            put("colorHex", colorHex)
            put("folderStyle", folderStyle)
            put("popupColumns", popupColumns)
            put("popupRows", popupRows)
            put("items", JSONArray().apply { pendingChildren.forEach { child -> put(child) } })
        }
        return "folder:$folderUuid:$json".also { committedFolderId = it }
    }

    fun cancel() {
        pendingChildren.clear()
        committedFolderId = null
    }

    fun committedResult(): String? = committedFolderId
}
