# Receipt 121 — Branch 016 independent feature batch 1

**Date:** 11 December 2026  
**Branch:** `feature/sidebar-recovery-from-008-20261211` (Branch 016)  
**Baseline parent:** `68c626b31d37667cbb6207fe0ed54728bdce6a9a` (Branch 008 baseline plus Branch 016 README corrections)  
**Source reference:** `feature/sidebar-splitter-pomodoro-notification-consolidation-20261210` at `cd8bc8e55b7e73cc031fc30034747d48e69700ee` (Branch 015)

## Approved scope implemented

1. Shared Sidebar grid artwork reduction to `scaleX/scaleY=0.9596`, preserving the shared layout's 49dp maximum icon bounds, 8dp padding, grid cells and touch targets. The shared layout is used by Apps Grid, Hybrid Grid, Widgets Grid and their folder-grid rendering.
2. Lite Reader adaptive icon resources and references in the Sidebar element model and Floating Mini-Apps picker.
3. Move Internet Pause from Utilities to Privacy & Security; preserve parser support for existing `system:internet_pause` IDs.
4. Add the standalone Ringer Slider and combined Media + Ringer Sliders. The requests use `ADJUST_SAME` and `FLAG_SHOW_UI`; Android/OEM SystemUI determines what remains visible.
5. Add Text File Splitter with SAF input/output, streaming line-based split helper, preview, split-point validation, numbered output names, optional Markdown extension, single-thread IO with a UI busy guard (one preview/export task at a time), state restoration, and cleanup of partial output files.

## Files changed

- `README.md`
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_121.md`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/feature/element/ElementActionDispatcher.kt`
- `app/src/main/java/com/example/feature/element/ElementIdParser.kt`
- `app/src/main/java/com/example/feature/settings/PrivacySecurityPickerActivity.kt`
- `app/src/main/java/com/example/feature/settings/FloatingWindowMiniAppsPickerActivity.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarItem.kt`
- `app/src/main/java/com/example/feature/system_hub/MediaVolumeHandler.kt`
- `app/src/main/java/com/example/feature/utilities/TextFileSplitter.kt`
- `app/src/main/java/com/example/feature/utilities/TextFileSplitterActivity.kt`
- `app/src/main/res/layout/item_sidebar_app.xml`
- `app/src/main/res/mipmap-anydpi-v26/ic_literader.xml`
- Lite Reader adaptive foreground/background PNGs under `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}`
- `app/src/test/java/com/example/feature/element/ElementIdParserTest.kt`
- `app/src/test/java/com/example/feature/system_hub/MediaVolumeHandlerTest.kt`
- `app/src/test/java/com/example/feature/utilities/TextFileSplitterTest.kt`

## Dependency review

- No Gradle dependency change is needed: Branch 008 already declares AndroidX DocumentFile, JUnit, and the relevant AndroidX activity/lifecycle dependencies.
- The Branch 015 Gradle changes for Reader/Robolectric test infrastructure were deliberately excluded.
- The Text File Splitter Activity is registered as non-exported in the existing `:heavy` process.
- The Text File Splitter is UTF-8 text-only and normalizes line endings to LF; it does not preserve original bytes, CRLF endings, or arbitrary encodings.
- Volume UI requests do not intentionally alter stream volume or mute state, but simultaneous native slider visibility is not guaranteed by Android's public API.

## Explicitly excluded

No Sidebar warm-cache lifecycle, activation retry, z-order, Notes, Pomodoro, Reader lifecycle, backup/restore, daily usage, notification ownership, Firewall UI/notification, or landscape-handle changes. No changes to `MASTER_PLAN.md` because it is marked SKIPPED/archived.

## Validation

- Focused unit tests added/updated: Internet Pause parser/placement, Ringer and combined Media/Ringer request resolution, Text File Splitter split points, streaming output, filenames, line counting, preview, and CRLF-to-LF normalization.
- **Reader concurrency correction:** `LibraryRepository.recordGenuineReadingProgress()` now updates only `lastOpenedTimestamp` and `lastActivityTimestamp` through `EpubDao.updateBookActivityTimestamps()`. This avoids writing a stale `EpubBook` snapshot over a newer Reader resume chapter/scroll position saved concurrently. The `FakeEpubDao` test double implements the same partial-update semantics.
- **Reader fix commits:** `2d0adfd51d94dcc54cd73c34163c8876adc968b2` (partial DAO activity timestamp update); `74428c563cf288bff0a44e9fe80d0ae0ed109a9e` (stale progress overwrite prevention); `ba8194c0529ed6b2862e69d8383fcb3b829adf80` (test fake compatibility).
- **CI/build status:** PASS — [GitHub Actions run #48664052905](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/48664052905), commit `ba8194c0529ed6b2862e69d8383fcb3b829adf80`. Launcher, Firewall and host unit-test task passed; debug APK assembly passed; APK and unit-test report artifacts uploaded. Debug artifact: `vian-world-debug`, 53,284,313 bytes, SHA-256 `6fdd6847d6705d37ee08ee584dce3cc48ebd22eba482fa11373c82483effb6af`; artifact expires 24 December 2026.
- The earlier failing Reader regression assertion (expected scroll position 420, observed 0) is covered by the successful complete unit-test task after the partial-update fix and fake DAO correction. No test-count total is asserted here because the final workflow log exposed build success, not a reliable aggregate count.
- **Physical-device QA still required:** verify all Sidebar grid artwork/touch targets; Lite Reader icon on launcher/mini-app picker; Internet Pause picker and existing saved elements; Ringer and combined volume panel on target OEM; SAF file/folder selection, large-file splitting, naming/collision handling, Markdown output, and failure cleanup.
- CI is not a substitute for device QA.

## Log Keeper / privacy

Text File Splitter does not log file contents, selected paths, or document URIs. No new Log Keeper events or sensitive data capture were added.
