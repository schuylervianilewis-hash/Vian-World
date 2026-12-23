# RECEIPTS_133 — Branch 030 Reliability, Backup Coverage & Diagnostics

**Date:** 23 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/030-reliability-backup-diagnostics-20261223`  
**Base branch:** `feature/029-full-app-pwa-backup-restore-20261223`  
**Base commit:** `8dae1914c63fd2d4592550c89cad3ef755c33cb3`  
**Current code commit at receipt preparation:** `906402a0a1561464cf72a0c30e31d4bb730c6c31`

## Scope implemented

- Shield Settings now uses a uniquely named `activity_shield_settings.xml`; Firewall no longer inflates the colliding Launcher `activity_settings.xml`.
- PWA backup capture and restore use the same-origin intercepted `/__vian_capture__` and `/__vian_restore__` top-level documents. The scripts begin only after the matching document finishes loading.
- PWA capture completion/failure is recorded in Log Keeper.
- Launcher app-drawer binding skips a repeated identical cached app list, avoiding unnecessary RecyclerView row/icon rebinding.
- Network indicator refresh ordering now lets the connectivity monitor re-read Android's active network before the combined Internet Pause/WireGuard status is republished. Screen-on and user-present trigger a fresh network-state read.
- Sidebar backup now includes an explicit primary/current Force Stop whitelist snapshot as well as per-container data. Normal restore merges; exact rollback replaces. Package validation is retained.
- Added Screen Cap Full App Backup module for save location, screenshot delay, recording quality and audio preference. SAF permission grants are not portable.
- Added permanent Copy Report button. Backup export, PWA preparation, archive validation and restore outcomes are mirrored into Log Keeper with report IDs, timestamps, app version, stage and sanitized failure details.
- Reader chapter navigation controls use 40dp height.
- Launcher app long-press menu label is now Edit; icon picker behaviour is unchanged.

## Files changed

- `external/tracker-control-android/app/src/main/java/eu/faircode/netguard/ActivitySettings.java`
- `external/tracker-control-android/app/src/main/res/layout/activity_shield_settings.xml` (new; old colliding Firewall layout removed)
- `app/src/main/java/com/example/feature/pwa/PwaPlayerActivity.kt`
- `app/src/main/java/com/example/feature/pwa/PwaSiteDataSnapshot.kt`
- `app/src/main/java/com/example/feature/pwa/PwaBackupCaptureCoordinatorActivity.kt`
- `app/src/main/java/com/example/core/HandleService.kt`
- `launcher/src/main/kotlin/shura/home/fragments/AllAppsFragment.kt`
- `launcher/src/main/res/values/strings.xml`
- `app/src/main/java/com/example/feature/reader/ReaderReadingView.kt`
- `app/src/main/java/com/example/feature/backup/SidebarBackupV2.kt`
- `app/src/main/java/com/example/feature/backup/ModularBackupArchive.kt`
- `app/src/main/java/com/example/feature/backup/ModularBackupManager.kt`
- `app/src/main/java/com/example/feature/backup/ScreenCapBackupModule.kt` (new)
- `app/src/main/java/com/example/feature/backup/BackupRestoreScreen.kt`
- `app/src/main/java/com/example/feature/backup/BackupRestoreDiagnostics.kt` (new)
- Tests: `SidebarBackupV2Test.kt`, `ModularBackupArchiveTest.kt`, `ScreenCapBackupModuleTest.kt` (new), `PwaSiteDataSnapshotTest.kt` (new), and `ReaderUndoBannerLayoutTest.kt`.

## Code commits

- `9be60a8a97904502783b712f4d2b13e25070d2a0` — Shield resource collision and PWA capture document lifecycle.
- `fd79b598f0d1ea6b1ab65cbbbbaddb1d85a6b123` — Launcher idempotence and primary Force Stop whitelist snapshot.
- `b10337e29cf0bcf74f62495211cd95fb3583602e` — Screen Cap backup module and archive schema.
- `617db8493e05bf8a110c8ae100a5381fb21f63b5` — Copy Report and Log Keeper diagnostics.
- `f17dcc5a07491ae77565b83a314ae0686201e715` — PWA route, archive and Reader regression tests.
- `906402a0a1561464cf72a0c30e31d4bb730c6c31` — Preserve Force Stop normal-merge and exact-rollback semantics.

## Verification status

- GitHub Actions run for `906402a0a1561464cf72a0c30e31d4bb730c6c31`: pending at receipt preparation.
- Earlier runs on intermediate commits were cancelled when later commits superseded them; they are not verification evidence.
- No local Gradle build was run.
- Debug APK artifact inspection: pending.
- Merged APK Shield resource verification: pending.
- Physical-device QA: pending.

## Required device QA

1. Open Shield Settings repeatedly, navigate nested preference screens, and verify no crash and correct toolbar/insets.
2. Return to the app drawer repeatedly; confirm cached app icons do not rebind/flash, but install/update/uninstall still refreshes the changed app.
3. Toggle Internet Pause repeatedly and test Wi-Fi/mobile transitions; confirm the Stop icon switches promptly to the dynamic speed icon. Inspect Log Keeper transition records if delayed.
4. Back up and restore primary and secondary Force Stop whitelist entries; verify normal restore merges and exact rollback replaces.
5. Back up Screen Cap settings, change them, restore, and verify all four values. On another device, reselect the custom SAF folder if required.
6. Back up and restore a test PWA containing localStorage, IndexedDB, Cache Storage and a bundled service worker. Verify the original dist package and offline behaviour.
7. Trigger backup export failure, PWA capture failure, invalid archive and restore failure; copy each report and correlate its report ID in Log Keeper.
8. Verify Reader progress row height and the long-press Edit menu.

## Open security decision

The PWA archive remains an unencrypted ZIP and localStorage/IndexedDB may contain authentication tokens. Do not treat this as safe portable storage for sensitive PWA state until an encryption model is chosen. A user passphrase is portable across devices but lost passphrases make the encrypted site data unrecoverable.

## Boundaries

- No signing credentials, keystores or secrets were added.
- No merge to `main`.
- No historical branches were renumbered.
- `blueprint/MASTER_PLAN.md` remains unchanged because it is archived/skipped.
- CI success will not be represented as physical-device verification.
