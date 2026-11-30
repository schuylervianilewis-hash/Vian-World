# Receipt 119 — Vian World Sidebar Back, Link Favicon Recovery & Force Stop Task Fixes

**Date:** 30 November 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/pwa-links-force-stop-gate-20261130  
**Base commit:** 82cf1408f2d5127c4e17b2536f4439162563ddcf  
**Implementation head:** d0430a65fe29043d0924caafec1b9d75def4d341

## Scope

Implement the approved CHAT-0060 plan: repair launcher Back dispatch, make folder popup Back/toggle behaviour deterministic, isolate the Force Stop confirmation task, add pull-to-refresh for saved Link favicons, and recover missing automatic site favicons after backup restore without silently replacing custom icons.

## Changes

- Replaced the launcher process-local Back callback with a same-UID, non-exported ContentProvider call into the app's default process. The coordinator dispatches on its main thread and preserves normal launcher Back behaviour when Sidebar is closed.
- Back now dismisses an active folder popup before hiding the keyboard or closing Sidebar. Tapping the same open folder toggles it closed; tapping another folder switches the popup. Dismissal clears retained popup state.
- Force Stop confirmation now uses a dedicated task affinity and singleTask launch mode so FLAG_ACTIVITY_NEW_TASK does not reuse the launcher task/app-drawer task.
- Added pull-to-refresh to Settings → PWA & Links → Links list. It refreshes automatically fetched/site favicons, skips custom icons, bypasses the six-hour retry cooldown, limits concurrency to three requests, and reports the updated count.
- Manual refresh writes a new versioned icon file first. The existing icon remains intact on fetch failure; only after a successful metadata update are the old site-icon cache file and relevant memory caches invalidated.
- Backup export now records custom-Link-icon intent independently from the custom image file. Restore imports custom icon files before Link metadata, validates image files, restores target-local paths, and leaves a neutral fallback plus a reset-to-site-icon option when a custom image is missing or corrupt.
- Missing automatic site favicons are recovered after restore. Recovery is scheduled through a same-UID provider in the resident default process rather than depending on the disposable :heavy process to remain alive.
- LogKeeper failure messages contain only the favicon host and exception class, not full URLs, query strings, labels, accounts or Link content. Cancellation is propagated instead of being swallowed.

## Files changed

- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/core/FaviconFetcher.kt`
- `app/src/main/java/com/example/feature/backup/SidebarBackupV2.kt`
- `app/src/main/java/com/example/feature/settings/LinkPickerActivity.kt`
- `app/src/main/java/com/example/feature/sidebar/ElementMetadataStore.kt`
- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarBackProvider.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarFaviconRecoveryProvider.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarPageControllable.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarView.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarWindowCoordinator.kt`
- `launcher/src/main/kotlin/shura/home/activities/MainActivity.kt`
- `launcher/src/main/kotlin/shura/home/helpers/SidebarBackDispatcher.kt`

## Commit and CI receipts

- Commit `ad172b93831c9766e9ba5839cd8a8409774f3048` — Back IPC, folder popup toggle/Back handling, and Force Stop task isolation. GitHub Actions run [#46412502149](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/46412502149) passed tests, assembled the debug APK and uploaded the artifact.
- Commit `8b5aa41dcd53aeb640cf4254b55592379da0375e` — Link favicon refresh, custom-icon backup metadata, restore recovery and pull-to-refresh. GitHub Actions run [#46413724363](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/46413724363) passed tests, assembled the debug APK and uploaded the artifact.
- Commit `d0430a65fe29043d0924caafec1b9d75def4d341` — folder-first Back priority, privacy-safe logs, custom-icon decode/reset handling and main-process restore-recovery IPC. GitHub Actions run [#46415164987](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/46415164987) passed tests, assembled the debug APK and uploaded the artifact.
- Final debug artifact: `vian-world-debug`, artifact ID `15376751593`, 52,634,457 bytes, SHA-256 `a5c09e792c8a9a79847b1cb307438b23696853f459d72469e3be2eac873106e5`. [Download from GitHub Actions](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/46415164987).

## Verification status

- GitHub Actions unit-test step: passed on all three implementation commits.
- Final APK assembly: passed.
- Final artifact upload: passed.
- No local Gradle build or physical-device run was performed in this session.
- CI does not verify Android hardware/gesture Back dispatch, task switching, popup touch behaviour, real network favicon refresh, or backup import on-device. Those remain device QA items.

## Device QA

1. Open Sidebar over another app and test both gesture Back and hardware/system Back. Confirm Sidebar closes when no transient UI is open.
2. Open a folder popup. Back should dismiss the popup first; a second Back should close Sidebar. Tap the same folder again to toggle closed, and tap a different folder to switch.
3. With Sidebar closed, verify Back still performs the launcher's normal navigation.
4. From another app, invoke Force Stop. Confirm the gate appears without bringing the launcher app drawer forward. Test Cancel, Back, outside dismissal, and Start; verify the sequence starts once and returns to the previous app.
5. In Settings → PWA & Links → Links list, pull down. Confirm the spinner and completion message, then verify refreshed favicons in the Links list, Sidebar grid and folder popup.
6. Verify user-selected custom icons are never overwritten by manual refresh. For a missing/corrupt custom icon, verify the neutral fallback and reset-to-site-icon action.
7. Restore a backup with missing automatic favicon files. Confirm UUID, URL, label, browser/account metadata and saved-Link membership remain unchanged while missing site icons recover asynchronously.
8. Restore a backup containing custom icons and verify the custom artwork and target-local paths are restored.

## Compatibility and limitations

- New backups preserve custom-icon intent even when the custom image file is absent. Older backups that contain neither the custom image nor a custom-icon marker cannot reliably distinguish a missing custom icon from a missing automatic site favicon; that intent is not recoverable from absent data.
- If the device is offline or a site exposes no usable favicon, the existing/neutral fallback remains.
- No merge to `main`, PR, unrelated refactor, standalone Google AI Studio project change, or Firewall feature change was made.
