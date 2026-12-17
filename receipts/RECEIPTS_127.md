# Receipt 127 — Branch 025 Sidebar, Reader and Shield corrections

- **Date:** 18 December 2026
- **Branch:** `feature/025-sidebar-reader-shield-fixes` (`025`)
- **Source implementation head:** `b06dbb489b436276a9c9e130d66b588a42019aec`
- **Base:** Branch 024, `f503e43047ea491c2d3c044f81c3815cc4b9f697`
- **CI:** workflow #1677, run ID `50150966485`, exposed a missing opening brace on the Bookmarks action lambda; fixed in `b06dbb489b436276a9c9e130d66b588a42019aec`.
- Workflow #1678, run ID `50153260409`, attempt 1: APK assembly and artifact upload succeeded. Launcher and Firewall test tasks passed. Reader app test task could not resolve Robolectric `nativeruntime-dist-compat-1.0.20.jar` because Maven Central returned HTTP 429 Too Many Requests; Reader test execution did not complete, and no assertion failure was reported.
- Debug APK artifact: `vian-world-debug`, artifact ID `17160959807`, 53,360,023 bytes, expires 31 December 2026. Test-report artifact ID: `17163076486`.
- Failed job rerun (attempt 2) has been requested; new job ID `154663934452` is queued.
- **Device QA:** not performed.

## User-approved scope and implementation

### Sidebar normal grids

- Hybrid Grid parent and folder-popup long-press menus now expose Folder **Edit** and floating mini-app **Edit**, alongside Remove.
- Floating mini-app recognition uses all current `ALL_FLOATING_WINDOWS` catalogue entries, not the previous five-ID hard-coded subset.
- Edit opens the existing icon editor; icon change remains inside Edit. No separate Change Icon menu item was added.
- Hybrid Grid Folder Edit passes the correct parent context and commits the updated serialized Folder ID back into the Hybrid Grid JSON. It preserves grid cell coordinates/spans, supports nested folder replacement, checks the isolated/alternate/legacy grid keys, and broadcasts a scoped grid refresh.
- Existing Apps Grid Folder Edit remains on its existing Apps Grid save path.

### Reader and floating mini-app gestures

- Book Info moved into the bottom action row.
- The eight actions use fixed 40dp controls inside a horizontal scroll container so narrow floating windows do not squeeze the touch targets.
- Reader top-bar Edit opens Book Tracker for the currently open EPUB and is hidden when no book is open. Reader Settings remains in the bottom toolbar.
- Folding uses the non-blocking SharedPreferences checkpoint path; synchronous checkpointing remains in the durable sleep/save path.
- Fold/unfold timing includes checkpoint enqueue, Reader callback, bounds restore/update and total presentation timing.
- Shared floating mini-app hold-before-drag is 300 ms; existing movement cancellation is retained.

### Shield Settings

- ActivitySettings uses `${applicationId}.shield` task affinity.
- Toolbar Back finishes the Settings activity to return to the caller.
- Support ActionBar setup is null-safe, with a direct MaterialToolbar navigation fallback.
- Tests cover task affinity and the toolbar finish path.

## Exact files changed

- `app/src/main/java/com/example/feature/sidebar/AppsPageView.kt`
- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `app/src/main/java/com/example/SidebarEditActivity.kt`
- `app/src/main/java/com/example/feature/reader/ReaderReadingView.kt`
- `app/src/main/java/com/example/feature/reader/ReaderMiniAppInstance.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
- `app/src/test/java/com/example/feature/reader/ReaderMiniAppTest.kt`
- `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
- `external/tracker-control-android/app/src/main/AndroidManifest.xml`
- `external/tracker-control-android/app/src/main/java/eu/faircode/netguard/ActivitySettings.java`
- `external/tracker-control-android/app/src/test/java/eu/faircode/netguard/ActivitySettingsTest.java`
- Branch-local `README.md`
- `receipts/RECEIPTS_127.md`

The inherited `receipts/RECEIPTS_012.md` is preserved unchanged; the repository's previous highest receipt was 126.

## Other project work deliberately kept separate

- Task 29: full PWA backup/restore including safely exportable local data, binary streaming, integrity/staging/rollback and explicit session-data exclusions. Not implemented in Branch 025; Branch 026 is next sequential branch if this remains next in the approved order.
- Log Keeper UI/catcher split, general hardening/resource work, Reader APK/resource minification and the separate lightweight Reader loading rebuild remain queued. They were not folded into this implementation.

## Remaining verification

- Wait for workflow #1677 to finish APK assembly, upload and final conclusion.
- Install the resulting APK and complete the device QA checklist in Branch 025 README: Sidebar Apps/Hybrid grids and nested folder persistence; all floating mini-app Edit entries; Reader toolbar/Book Tracker/scrolling; fold/unfold timing and progress recovery; 300 ms drag behaviour; Shield Settings return from both entry points.
- CI passing does not prove runtime UI or task-stack behaviour on a physical device.
