# RECEIPTS_129 — Branch 025 Reader, Launcher, Shared Icon Picker, Recordings & Add Element Fixes

**Date:** 19 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/025-sidebar-reader-shield-fixes`  
**Tested source commit:** `a823a240596f16209906a9d43e2184ebf0f4d847`  
**Base audited commit:** `e04b79f36625c6fd21424c956551deae387c5f05`

## Scope implemented

### Add Element routing and Recordings placement
- Assigned the Privacy & Security child picker its own request code (`801`); the new-Folder editor remains on `800`.
- Removed Recordings from `ALL_SCREEN_CAPTURE_ACTIONS` and added it to Privacy & Security.
- Added explicit `recordings` parser compatibility so existing `system:recordings` elements still parse.
- Kept the existing dispatcher, recordings viewer, and recorded files/storage unchanged.

### Launcher icon refresh
- Added a focused trim-memory policy: ordinary `TRIM_MEMORY_UI_HIDDEN` app switching no longer clears the launcher catalogue or drawable cache.
- Added drawable-only eviction for actual memory pressure; cached app metadata remains available.
- Preserved the existing package-event/hidden/locked/archive refresh filtering.

### Reader fold/unfold and toolbar
- Made fold/unfold presentation-only across Library, Folder Browser, and Reading modes rather than routing non-reading modes through normal pause/resume refresh work.
- Avoided the unnecessary synchronous pause checkpoint on non-reading fold paths.
- Made IME focus clearing conditional and consolidated fold layout handling to avoid a redundant window-layout update.
- Kept TTS playback independent while folded.
- Replaced the horizontally scrolling eight-action row with an equal-weight compact row, fixed icon padding, and no horizontal scroll container.
- Added a regression test for retaining Library/Folder Browser modes and kept the existing eight-action presence test. The plain Android unit-test stub does not reliably expose view layout-param weight after parent attachment, so the implementation's explicit weight assignments are validated by source and require device-level layout verification.

### Shared Launcher-style icon picker
- Extracted the full Launcher options dialog (image, installed app, symbol, reset) into a shared picker.
- Reused it from Launcher item editing, Sidebar mini-app editing, and Sidebar folder icon editing.
- Kept `CustomIconManager` and `IconCacheManager` as separate caller-specific persistence stores.
- Added save-in-progress guards so the Sidebar editor cannot be closed or committed while asynchronous icon persistence is unfinished.

## Implementation commits

All code changes were committed to Branch 025; no new branch was created.

- `be08307d3ae13a3885899e6659dc8d84856a2118` — separate Privacy picker routing and move Recordings.
- `1be501441ad24f2f80cb6844df7dba96500e0503` — preserve Launcher icons across ordinary app switches.
- `06d04084a5b63aa3b597ac13fa681fe8fb66f32d` — Reader fold presentation and toolbar.
- `f387f479c1736894dc91b33f3be10302bd5d40f0` — valid ImageView sizing.
- `4571117fdb3288496e9586e429252cbea5f03d20` — shared picker for Sidebar mini-app editing.
- `73f6ee9d4228ebbe84d6da3f9826a3c957da6689` — shared picker for Sidebar folder icons.
- `4cd4fce9b9c606aea6c2634e8c2fcd9a34c66c39` — Privacy picker documentation.
- `15ce416a5170486ba0b159046eba6f1fcb4d60ac` — Reader non-reading fold and toolbar tests.
- `65d0744d1f39eb46acf1fbc3f6b7f3dd8d11bd7b` — async icon-save guards and explicit Reader weights.
- `1ef49eeed86094ff39b84512b6d3f66954541cf5` — explicit weights for toolbar action icons.
- `a823a240596f16209906a9d43e2184ebf0f4d847` — remove Android-stub-dependent weight introspection from the unit test.

## CI verification

**Workflow run:** [Branch 025 debug APK workflow #1709](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/50405064637)

- Launcher unit tests: passed.
- Firewall unit tests: passed.
- Reader app unit tests: passed.
- Uploaded test report: **729 tests, 0 failures, 0 errors, 0 skipped** across 102 XML report files.
- Workflow run #1709 concluded **success**. APK assembly and artifact upload both succeeded.
- Debug APK artifact: `vian-world-debug` (artifact ID `17274927435`, ZIP size 53,376,025 bytes); contains `app-debug.apk` (60,527,480 bytes).
- APK SHA-256: `302eca203f493e768ec2a8f3e22bd2179aea1d28b9b751b9aae2fae1582c1382`.
- The downloaded APK was verified as an Android package; ZIP integrity check passed and it contains `AndroidManifest.xml` and `classes.dex`.

An earlier run exposed one false-negative in the toolbar layout-param test because the plain Android unit-test runtime did not retain the view's weight value as expected. The assertion was removed rather than weakening the actual UI implementation. The final 729-test report is from the corrected source commit above.

## Verification boundaries and on-device QA still required

No local Gradle build or physical-device QA was performed in this session. GitHub Actions is the build/test verification source.

On-device checks still required:
1. Fold/unfold Reader in Library, Folder Browser, and Reading repeatedly; confirm the same screen and reading position return immediately.
2. Start TTS, fold Reader, and verify audio continues without interruption; unfold and verify controls/visual state return.
3. Check all eight Reader actions at minimum, normal, and wide floating-window widths; confirm no horizontal scrolling, clipping, or icon growth.
4. Launch other apps and return to the app drawer repeatedly; confirm icons do not visibly reload. Separately exercise actual memory pressure and package install/uninstall/archive/hide/lock transitions.
5. Open the shared icon picker from Launcher, Sidebar mini-app editing, and Sidebar folder editing; test image, installed app, symbol, reset, and rapid Save/Back attempts during icon persistence.
6. Confirm Recordings is absent from Add Element → Record and present under Privacy & Security; verify existing placed Recordings elements still open the same viewer.
7. Select Privacy & Security elements from Add Element; confirm no “Could not save folder” toast and correct return/selection behaviour. Create, save, and cancel a real Folder separately.

## Boundaries

- No merge to `main`; only the main README branch directory is updated separately.
- No blueprint or Master Plan changes.
- No changes to Reader chapter-loading architecture, TTS engine, recording storage, icon storage schemas, or unrelated mini-app folding.
- Existing Log Keeper/ReaderPerformance instrumentation was retained; no new Log Keeper subsystem or notification was added.
- No credentials, signing keys, or keystores were added.

**Status:** Source changes, all 729 automated tests, and debug APK assembly/upload are verified. Physical-device QA remains outstanding.
