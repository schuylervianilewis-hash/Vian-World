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
- `blueprint/BLUEPRINT.md`

## Validation

- Source changes and focused regression tests are committed to the isolated branch.
- GitHub Actions and APK validation are pending. Do not treat compilation, test or APK success as established until the workflow completes.
- Physical-device QA has not been performed.

## Device QA still required

- Compare status icon against download-only, upload-only and simultaneous transfer; confirm notification Down/Up values remain separate.
- Verify brightness alternates 100%/10% and remains in manual mode after app restart.
- Export only Reader Settings, change settings, restore only Reader Settings, and verify all five settings return while books, progress and Tracker data remain unchanged.
