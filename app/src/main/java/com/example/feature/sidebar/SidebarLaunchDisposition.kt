package com.example.feature.sidebar

/**
 * Shared action-aware policy for deciding whether a successfully executed Sidebar element
 * should dismiss the Sidebar overlay.
 *
 * This is deliberately based on the action's behavior rather than the element's visual
 * category alone. Keep-open actions are controls or mini-app toggles; full-screen and
 * external destinations dismiss Sidebar after the dispatcher reports success.
 */
internal object SidebarLaunchDisposition {

    fun shouldCloseSidebarAfterSuccessfulLaunch(item: SidebarItem): Boolean = when (item) {
        is SidebarItem.App,
        is SidebarItem.Link,
        is SidebarItem.Pwa,
        is SidebarItem.IntentAction,
        is SidebarItem.SettingsShortcut,
        is SidebarItem.QuickCall -> true

        is SidebarItem.SystemAction -> shouldCloseForSystemAction(item.action)

        is SidebarItem.Folder,
        is SidebarItem.PopupWidget,
        is SidebarItem.Widget,
        is SidebarItem.Spacer,
        is SidebarItem.QuickTile,
        is SidebarItem.VolumeAction,
        is SidebarItem.MediaAction,
        is SidebarItem.DisplayAction,
        is SidebarItem.PageWindow,
        is SidebarItem.FloatingTrigger -> false
    }

    internal fun shouldCloseForSystemAction(action: String): Boolean = action in FULL_SCREEN_SYSTEM_ACTIONS

    private val FULL_SCREEN_SYSTEM_ACTIONS = setOf(
        "shield_settings",
        "text_file_splitter",
        "force_stop_running_apps",
        "log_keeper",
        "screen_record",
        "call_recorder",
        "recordings",
        "rf_radar",
        "knitting_camera",
        "camera_measure",
        "arrangement_checker",
        "ghost_camera",
        "settings"
    )
}
