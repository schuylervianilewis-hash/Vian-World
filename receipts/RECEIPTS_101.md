# Receipt 114 — Track A Runtime Repairs

**Date:** 29 November 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/track-a-runtime-repairs-20261129`  
**Base:** `feature/track-a-stability-20261128` at `0d2e29d11c2bb29a9f23a4b5801dc033f9e2a4d3`  
**Source commit under CI validation:** `11799a677875cbce498261ed15d5498054a15c55`

## Scope

Implement the reported Track A runtime failures from the 29 November device log and source audit. Preserve approved scope: no Track B imports, translation/ML Kit, Firewall policy, Map integration, or standalone Google AI Studio project changes. No PR or merge to `main`.

## Changes

- Corrected Floating Trigger click routing to use `FloatingTriggerManager.handleSidebarTriggerItem()`.
- Added Compass horizontal swipe forwarding through the existing Heavy-to-Main page-swipe route and reused `CalculatorHorizontalSwipeDetector`.
- Changed launcher folder preview generation to a second pass after ordinary child icon drawables are populated.
- Matched Sidebar folder popup width and grid-cell geometry to the live Sidebar; made the popup touchable but non-focusable with IME-preserving flags.
- Broadened App Tracker candidate discovery to a 24-hour recent lifecycle-event window, including foreground and background events. Preserved installed/stopped-state, own-app and whitelist filtering, existing page/Cache UI, and both manual Force Stop entry points.
- Guarded stale posted initial-page synchronisation in `SidebarView`; added App Tracker placeholder, ViewPager holder and surface lifecycle diagnostics.
- Added Scheduler loading/empty/unavailable/error states and Room Flow lifecycle/count diagnostics. Reminder content is not logged.
- Fixed slow-swipe consumption: a long-press with no configured action no longer marks the touch handled. A configured `MOVE_HANDLE` sentinel remains consuming.
- Added low-volume `HandleGesture` diagnostics after dispatch, avoiding synchronous file writes on ACTION_DOWN.
- Added unit tests for recent App Tracker candidate-window selection and long-press consumption.

## Files changed

- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `app/src/main/java/com/example/feature/sidebar/CompassPageView.kt`
- `app/src/main/java/com/example/feature/heavy/page/HeavyPageHostManager.kt`
- `launcher/src/main/kotlin/shura/home/views/HomeScreenGrid.kt`
- `app/src/main/java/com/example/utils/AppTrackerHelper.kt`
- `app/src/main/java/com/example/core/TriggerHandleView.kt`
- `app/src/main/java/com/example/core/HandleService.kt`
- `app/src/main/java/com/example/feature/sidebar/SchedulerPageView.kt`
- `app/src/main/res/layout/page_scheduler.xml`
- `app/src/main/java/com/example/feature/sidebar/HeavyPagePlaceholderView.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarView.kt`
- `app/src/test/java/com/example/utils/AppTrackerHelperCandidateTest.kt`
- `app/src/test/java/com/example/core/HandleGestureContainerTest.kt`
- `blueprint/BLUEPRINT.md`

## CI status

[GitHub Actions run #685, attempt 2](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/46189788090)

- Launcher, Firewall and host unit-test stage: **passed**, including the new regression tests.
- APK assembly and artifact upload: **in progress when this receipt was written**.
- Attempt 1 encountered Maven Central HTTP 429 while downloading `org.robolectric:nativeruntime-dist-compat:1.0.19`; the same source commit was retried without changing dependencies.
- Update this receipt with APK artifact verification and SHA-256 after the workflow completes.

## Device QA still required

- App Tracker page mount/actual view creation and recent candidate population.
- Both manual Force Stop entry points and the user-driven App Info → Force stop → Back sequence.
- Scheduler Room Flow emission and stored reminder rendering.
- Handle tap, double-tap, long-press and all swipe directions, including slow swipes.
- Floating Trigger activation, ON/OFF persistence and removal cleanup.
- Compass page switching while readings remain responsive.
- Launcher folder preview after restore and cold start.
- Sidebar folder popup sizing, icon/padding consistency and keyboard preservation.

## Boundaries

- App Tracker candidates are best-effort recent activity observations, not a complete inventory of live background processes; Android restricts ordinary apps from enumerating all other apps' processes.
- No automatic Force Stop, root, Shizuku or shell-based killing was introduced.
- No speculative gesture threshold changes were made.
- App Tracker mount, Scheduler data flow and full handle gesture behaviour remain device-verification gates.
- No credentials, keystores or generated local build state were committed.
