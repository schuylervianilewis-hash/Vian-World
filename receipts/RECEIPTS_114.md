# Receipt 114 — Combined Network Indicator, Brightness Toggle & Reader Settings Backup

**Date:** 2026-12-05  
**Repository:** schuylervianilewis-hash/Vian-World  
**Base branch:** feature/rf-radar-knitting-camera-elements-20261205  
**Implementation branch:** feature/speed-brightness-reader-settings-backup-20261205

## Scope

Implemented only the three approved backlog items:
- Combined upload + download throughput in the one status-bar network indicator.
- Display fixed brightness toggle between 100% and 10%.
- Independently selectable Reader Settings module in modular backup/restore.
- Fixed dark presentation for the Internet Speed foreground notification: white primary text, light-grey secondary text, dark-grey content surface, and a dark colorized notification tint independent of phone light/dark theme.

No Notion task-list changes were made. The RF Radar/Knitting Camera parent branch was not modified.

## Changes

### Combined network indicator
- `NetSpeedManager` now creates one `SpeedData` snapshot containing separate down/up rates and combined total rate/value/unit.
- Combined rate uses saturating addition and the existing kB/s / MB/s formatting thresholds.
- `HandleService` resolves the status-bar icon from combined throughput.
- Notification content remains direction-specific: Down and Up values are still shown separately.

### Brightness
- Added `display:brightness_toggle` under Display.
- Each tap alternates the persisted manual brightness value between 255/255 (100%) and 26/255 (approximately 10%).
- It explicitly switches Android brightness mode to manual; it does not restore adaptive brightness.
- No polling or live-state indicator was added. Write Settings permission is required.

### Reader Settings backup
- Added a separate `reader_settings` archive module with schema 1 and payload path `reader/reader-settings.json`.
- The module exports/restores only the five settings already exposed by Reader Settings: default font size, line spacing, theme preset, auto-scroll speed and TTS speech rate.
- Book files, library contents, reading progress, Book Tracker data and folder permissions are excluded.
- Integrated module validation/export/restore with `ModularBackupManager`; its existing pre-restore snapshot and rollback flow therefore covers Reader Settings too.
- Added Reader Settings to the module selection UI. Existing archives without the module remain supported.

## Changed files

- `app/src/main/java/com/example/core/NetSpeedManager.kt`
- `app/src/main/java/com/example/core/HandleService.kt`
- `app/src/main/java/com/example/feature/system_hub/DisplayHandler.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarItem.kt`
- `app/src/main/java/com/example/feature/backup/ReaderSettingsBackupModule.kt` (new)
- `app/src/main/java/com/example/feature/backup/ModularBackupManager.kt`
- `app/src/main/java/com/example/feature/backup/ModularBackupArchive.kt`
- `app/src/main/java/com/example/feature/backup/BackupRestoreScreen.kt`
- `app/src/test/java/com/example/core/NetSpeedManagerTest.kt` (new)
- `app/src/test/java/com/example/feature/system_hub/DisplayHandlerTest.kt` (new)
- `app/src/test/java/com/example/feature/backup/ReaderSettingsBackupModuleTest.kt` (new)
- `app/src/test/java/com/example/feature/backup/ModularBackupArchiveTest.kt`
- `app/src/test/java/com/example/feature/element/ElementSystemTest.kt`
- `external/tracker-control-android/app/src/main/java/eu/faircode/netguard/ShieldNotificationFactory.java`
- `external/tracker-control-android/app/src/main/res/layout/notification_shield_compact.xml`
- `external/tracker-control-android/app/src/main/res/layout/notification_shield_expanded.xml`
- `external/tracker-control-android/app/src/main/res/drawable/bg_notification_speed_dark.xml` (new)
- `blueprint/BLUEPRINT.md`

### Internet Speed notification appearance
- The shared Shield notification factory now applies the dark styling only when the Sidebar Internet Speed monitor is active; ordinary Shield notifications retain their existing theme-based styling.
- Both collapsed and expanded custom RemoteViews receive an explicit #303030 dark-grey surface, white title/action text and #E0E0E0 secondary text. The foreground notification is also marked colorized with a #303030 tint, where Android permits colorized ongoing foreground notifications.
- This removes dependence on the phone's light/dark theme for the custom notification content. Android System UI/OEM notification chrome remains OS-controlled and cannot be guaranteed pixel-identical on every device.

## Validation

- GitHub Actions run #912 (ID `47422802504`) completed successfully on implementation commit `9223ed1789ee75671b666f1d9965743d44b22e9f`.
- The workflow passed all steps: launcher unit tests, Firewall unit tests, app unit tests, report upload, Vian World debug APK assembly and APK artifact upload.
- Test report artifact: `vian-world-unit-test-reports`, artifact ID `15888064216`, ZIP size 276,424 bytes, artifact ZIP SHA-256 `c6d18f669742143e22970240dcc2f40b75193809b1ba8a25219dd0e115d4b609`.
- Debug APK artifact: `vian-world-debug`, artifact ID `15891220307`, ZIP size 52,798,597 bytes, artifact ZIP SHA-256 `429dd99b7e87bc7edee621bc0c0734e453165aca837557e8e416db8a4233ff93`.
- The CI log confirms `BUILD SUCCESSFUL` for both the test task and debug APK assembly. The APK artifact was uploaded successfully. The APK ZIP was not downloaded and independently inspected for its internal contents or signature in this verification pass; the digest above is the uploaded artifact ZIP digest, not the APK's own SHA-256.
- Physical-device QA has not been performed.

## Device QA still required

- Compare status icon against download-only, upload-only and simultaneous transfer; confirm notification Down/Up values remain separate.
- Verify brightness alternates 100%/10% and remains in manual mode after app restart.
- Export only Reader Settings, change settings, restore only Reader Settings, and verify all five settings return while books, progress and Tracker data remain unchanged.
