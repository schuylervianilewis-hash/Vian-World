package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarLaunchDispositionTest {

    @Test
    fun externalDestinationsDismissSidebar() {
        val externalItems = listOf(
            SidebarItem.App("com.example.target", "App"),
            SidebarItem.Link("link-id", "https://example.com", "Link"),
            SidebarItem.Pwa("pwa-id", "PWA"),
            SidebarItem.IntentAction("intent:#Intent;action=android.intent.action.VIEW;end", "Intent"),
            SidebarItem.SettingsShortcut("wifi", "Wi-Fi settings", 0),
            SidebarItem.QuickCall("call-id", "Call")
        )

        externalItems.forEach { item ->
            assertTrue("${item::class.java.simpleName} should dismiss Sidebar", 
                SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(item))
        }
    }

    @Test
    fun controlsAndInSidebarActionsKeepSidebarOpen() {
        val keepOpenItems = listOf(
            SidebarItem.Folder("folder-id", "Folder", "#333333", emptyList()),
            SidebarItem.PopupWidget(1, "Popup"),
            SidebarItem.QuickTile("wifi", "Wi-Fi", 0),
            SidebarItem.VolumeAction("music", "up", "Volume", 0),
            SidebarItem.MediaAction("play_pause", "Media", 0),
            SidebarItem.DisplayAction("rotation", "Display", 0),
            SidebarItem.PageWindow("dictionary", "Dictionary", 0),
            SidebarItem.FloatingTrigger("folder-id", "Trigger"),
            SidebarItem.Widget(2, "Widget"),
            SidebarItem.Spacer("spacer-id", 8)
        )

        keepOpenItems.forEach { item ->
            assertFalse("${item::class.java.simpleName} should keep Sidebar open",
                SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(item))
        }
    }

    @Test
    fun systemActionDispositionFollowsActionSemantics() {
        val togglesAndMiniApps = listOf(
            "internet_pause",
            "next_vpn_profile",
            "firewall_toggle",
            "dictionary_floating",
            "dictionary_full",
            "translation_floating",
            "hybrid_grid_floating",
            "work_notes",
            "ebook_reader",
            "pomodoro_floating",
            "pomodoro",
            "audio_record",
            "auto_scroll",
            "cursor"
        )
        togglesAndMiniApps.forEach { action ->
            assertFalse(action, SidebarLaunchDisposition.shouldCloseForSystemAction(action))
        }

        val fullScreenActions = listOf(
            "back",
            "home",
            "lock_screen",
            "notifications",
            "quick_settings",
            "recents",
            "splitscreen",
            "screenshot",
            "long_screenshot",
            "redact_screenshot",
            "qr_scan",
            "barcode_scanner",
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
        fullScreenActions.forEach { action ->
            assertTrue(action, SidebarLaunchDisposition.shouldCloseForSystemAction(action))
        }
    }

    @Test
    fun systemActionItemsUseTheSameDispositionAsTheirActionKey() {
        assertFalse(
            SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(
                SidebarItem.SystemAction("firewall_toggle", "Firewall", 0)
            )
        )
        assertFalse(
            SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(
                SidebarItem.SystemAction("internet_pause", "Internet Pause", 0)
            )
        )
        assertTrue(
            SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(
                SidebarItem.SystemAction("settings", "Settings", 0)
            )
        )
        assertTrue(
            SidebarLaunchDisposition.shouldCloseSidebarAfterSuccessfulLaunch(
                SidebarItem.SystemAction("log_keeper", "Log Keeper", 0)
            )
        )
    }

    @Test
    fun unknownSystemActionsDefaultToDismissal() {
        assertTrue(SidebarLaunchDisposition.shouldCloseForSystemAction("accessibility_custom_action"))
    }
}
