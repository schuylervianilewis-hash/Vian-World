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

    // SystemAction is a broad bucket. Only known toggles and mini-app controls stay open;
    // navigation, one-shot tools and unknown/new actions dismiss Sidebar after success.
    internal fun shouldCloseForSystemAction(action: String): Boolean = action !in KEEP_OPEN_SYSTEM_ACTIONS

    private val KEEP_OPEN_SYSTEM_ACTIONS = setOf(
        "internet_pause",
        "next_vpn_profile",
        "firewall_toggle",
        "auto_scroll",
        "cursor",
        "test_notes",
        "note",
        "dictionary_floating",
        "dictionary_full",
        "translation_floating",
        "hybrid_grid_floating",
        "work_notes",
        "ebook_reader",
        "pomodoro_floating",
        "pomodoro",
        "audio_record"
    )
}
