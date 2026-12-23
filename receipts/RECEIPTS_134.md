# RECEIPTS_134 — Branch 032 Best-Effort Full App Backup

**Date:** 24 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/032-best-effort-backup-exports-20261224`  
**Base:** Branch 031, `1b874e29bf33ad9ef81d28600c93bff5884502bd`

## User request

The APK pipeline had failed again. The user also reported that if one selected item/module fails to back up, the remaining selected data should still be backed up. Previously, a failure could abort the entire Full App Backup.

## Pipeline diagnosis and retry

- Branch 031 run `51387476337` failed because the Reader unit-test runtime dependency `org.robolectric:nativeruntime-dist-compat:1.0.20` could not be downloaded from Maven Central; Maven Central returned HTTP 429 Too Many Requests.
- This was dependency resolution, not a Reader assertion/test failure.
- Launcher and Firewall unit-test tasks passed.
- The debug APK was assembled and uploaded: artifact `17686862372`.
- Failed job `158773059470` was re-run using GitHub Actions. Retry status was in progress at receipt preparation; final retry result remains pending.

## Code changes

- `ModularBackupManager.export` now attempts selected modules independently and captures ordinary per-module exceptions/validation failures instead of aborting the loop.
- Cancellation exceptions are rethrown, not swallowed.
- The manager returns `BackupExportReport` with included module IDs and skipped-module failure details.
- Each module JSON payload is checked against the archive's per-entry size limit before being accepted, so an oversized module does not invalidate otherwise valid modules.
- The ZIP is written only if at least one module succeeded. If every selected module fails, the operation reports failure and no empty archive is written.
- PWA capture coordinator continues with later selected PWAs after an individual WebView capture failure, invalid snapshot, or combined-size-limit failure. It returns successful IDs/files and per-PWA failures.
- The Backup & Restore screen retains non-PWA module selections if PWA capture fails or produces no successful captures. It includes only successfully captured PWA IDs.
- The UI reports included module names and skipped module/PWA reasons; failure details are mirrored to Copy Report and Log Keeper.
- Temporary PWA capture cleanup is constrained to the app's PWA staging directory.
- Restore transaction/rollback behaviour and archive schema are unchanged.

## Changed files

- `app/src/main/java/com/example/feature/backup/ModularBackupManager.kt`
- `app/src/main/java/com/example/feature/backup/ModularBackupArchive.kt`
- `app/src/main/java/com/example/feature/backup/BackupRestoreScreen.kt`
- `app/src/main/java/com/example/feature/pwa/PwaBackupCaptureCoordinatorActivity.kt`
- `app/src/test/java/com/example/feature/backup/ModularBackupManagerTest.kt` (new)

## Commits

- `a9e244105936074b51a918c121ee73a309620ff0` — independent module export attempts and report.
- `45e64fc025ab0137da8df659fa922d7ad8b4eb73` — cancellation propagation.
- `b149aeea9c6eebcd982a13ac8dfd69374ff2d3ef` — per-module archive JSON size validation and included-module reporting.
- `e17731295e581d0272eef76d4d59f650042169d5` — centralize partial PWA selection resolution.
- `801b85eb862968e98c904da6328e40375d8482d6` — preserve non-PWA modules after PWA capture failure.
- `5f8915287d8663c5691a51675621052cccb0fff1` — best-effort export and partial PWA selection tests.
- `8a0cf9af68696b0b4c6ae14f646d2475620d4ac5` — constrain temporary PWA cleanup to staging files.
- `6de0e1bf09141e3fea4134aa7245d96b8e901ad4` — validate returned PWA snapshot paths before accepting or deleting them.

## Verification status

- Unit tests: pending latest GitHub Actions run `51423864058`.
- APK assembly/upload: pending same run.
- Earlier Branch 032 run `51423651058` was superseded by the newer commit/run.
- Branch 031 CI retry: pending run `51387476337`.
- No local Gradle build was run.
- No physical-device QA was run.
- No claim of successful partial backup has been made on-device.

## Important failure boundary

Best-effort applies to selected module export and individual PWA capture failures. If the destination stream itself fails (permission revoked, storage full, I/O error, interrupted ZIP write), no valid ZIP can be guaranteed. The operation must report archive I/O failure rather than claim a partial backup.

## Security and scope boundaries

- Existing PWA ZIP remains unencrypted. localStorage/IndexedDB may contain authentication tokens; no encryption model was added.
- Restore remains validate-first and transactional; it does not continue applying later modules after a restore failure.
- No merge to `main`; no credentials or keystores changed.
- Unified Launcher/Sidebar lock feature from the earlier request remains outstanding and is not part of Branch 032.
- Next branch number after Branch 032 is 033.
