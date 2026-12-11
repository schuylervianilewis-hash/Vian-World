# Receipt 123 — Branch 017 selective feature recreation

**Date:** 12 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/notes-edit-popover-scroll-20261211` (`017`)  
**Baseline:** Branch 016, `15c1879178ae39f48b60d56df27866025652ba9e`  
**Reference sources:** Branch 015 (`feature/sidebar-splitter-pomodoro-notification-consolidation-20261210`) and Branch 010 (`feature/shield-adfilter-force-stop-backup-20261209`)

## Approved scope

Recreate only the approved feature groups on Branch 017:

1. Pomodoro compact square and timer interaction.
2. Notes per-instance accent assignment.
3. Landscape side-handle behaviour.
4. App Tracker / Force Stop whitelist backup and restore.
5. Shield Ad Filter toolbar and Up navigation only.

The existing Notes Edit popup implementation remains intact. Branch 015, Branch 016 and Branch 010 are unchanged references/baselines. No merge or cherry-pick is used. No application code was merged into main; only main's README branch directory entry was updated.

## Implementation summary

### Pomodoro

- Enforce a compact 240dp square window, clamped to the available display dimensions.
- Keep 25-minute focus and 5-minute rest phases.
- Separate Pause/Resume from phase acknowledgement; completed phases wait for explicit user action.
- Add top-bar Pause/Resume control and completion dialog with Toast fallback.
- Show phase and time in the folded launcher bubble; notify on completion while folded.
- Preserve the in-memory session across folding; do not add timer persistence.

### Notes

- Add deterministic per-instance default accent assignment.
- Preserve explicit custom colours and already-assigned colours.
- Persist `accent_color_assigned` in Note snapshots.
- Allocate legacy/default colours before opening/reconstructing Note windows.
- Add allocator and bridge integration tests for legacy and newly created Notes.

### Landscape handle

- LEFT/RIGHT side handles use zero horizontal navigation-bar inset in landscape, aligning directly over the navigation-bar strip.
- Side handle height is reduced to 60% in landscape.
- Portrait and TOP/BOTTOM dimensions remain unchanged.
- This follows the user's explicit 9 December decision recorded in CHAT-0122 and supersedes the earlier 3 December inward-offset behaviour.
- Device QA must confirm Android/OEM SystemUI does not occlude the overlay or consume its touches in three-button and gesture navigation.

### App Tracker / Force Stop backup

- Preserve the legacy `appTrackerWhitelist` archive field.
- Add optional per-container `forceStopWhitelists`.
- Validate container keys and package names.
- Export empty per-container arrays so exact rollback can clear entries absent from the archive.
- Normal restore selects the most specific existing store (per-container Force Stop, then tracker, then primary legacy fallback) and merges incoming values.
- Exact rollback replaces the destination set, including empty lists, and clears destination-only per-container keys.
- Keep the existing bulk preference synchronization path.

### Firewall

- Replace the Ad Filter screen's implicit ActionBar dependency with an explicit MaterialToolbar above the existing ComposeView.
- Set only ActivityBlocklists to `AppTheme.NoActionBar`.
- Preserve existing blocklist manager, callbacks, downloads, imports and reload operations.
- Add a Robolectric activity test for toolbar title, retained Compose content, support ActionBar and Up-display state.
- The separate ActivitySettings AppBar null crash is not fixed by this work and remains open.

## Files changed

- `app/src/main/java/com/example/feature/floating/PomodoroMiniAppInstance.kt`
- `app/src/main/java/com/example/feature/floating/PomodoroTimerSession.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppLauncherBubble.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
- `app/src/test/java/com/example/feature/floating/PomodoroTimerSessionTest.kt`
- `app/src/test/java/com/example/feature/floating/FloatingMiniAppPopoverHierarchyTest.kt`
- `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
- `app/src/main/java/com/example/feature/floating/NoteAccentColorAllocator.kt`
- `app/src/test/java/com/example/feature/floating/NoteAccentColorAllocatorTest.kt`
- `app/src/main/java/com/example/feature/floating/NotePersistenceCoordinator.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
- `app/src/test/java/com/example/feature/floating/NoteRefinementAndLifecycleTest.kt`
- `app/src/main/java/com/example/core/TriggerHandleView.kt`
- `app/src/test/java/com/example/core/HandleBehaviorFixesTest.kt`
- `app/src/main/java/com/example/feature/backup/SidebarBackupV2.kt`
- `app/src/test/java/com/example/feature/backup/SidebarBackupV2Test.kt`
- `external/tracker-control-android/app/src/main/java/net/kollnig/missioncontrol/ActivityBlocklists.java`
- `external/tracker-control-android/app/src/main/AndroidManifest.xml`
- `external/tracker-control-android/app/src/test/java/net/kollnig/missioncontrol/ActivityBlocklistsToolbarTest.java`
- `README.md`
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_123.md`

## Explicit exclusions

- Notification consolidation and notification ownership changes.
- Sidebar warm-cache lifecycle, window reuse, page activation retry, z-order and touch-shield changes.
- Reader lifecycle and Reader backup coroutine changes.
- Broad Firewall, VPN, DNS, WireGuard or ServiceSinkhole changes.
- The ActivitySettings AppBar null crash.
- No application code merged to main.

## Validation status

- GitHub Actions [run #1382](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/48880602754) passed on Branch 017 code commit `a6f8f844206d4c1746de6cf9377434be92b48d50`.
- All three test tasks passed: `:launcher:testDebugUnitTest`, `:firewall:testGithubDebugUnitTest`, and `:app:testDebugUnitTest`. The Gradle test command completed successfully in 5m 41s.
- APK assembly completed successfully in 4m 36s and the upload step passed.
- Debug APK artifact: [`vian-world-debug`](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/48880602754/artifacts/16572008663) — artifact ID `16572008663`, 53,293,006 bytes, expires 25 December 2026.
- Unit-test report artifact: [`vian-world-unit-test-reports`](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/48880602754/artifacts/16572623103) — artifact ID `16572623103`, expires 25 December 2026.
- The first Ad Filter test attempt clicked the wrong toolbar child; the test was corrected to verify the support ActionBar, title, Compose content and Up-display flag. The Notes hierarchy test now makes the GONE Edit popover visible before measuring, so it tests the real open-editor state without weakening the scroll assertion.
- A transient KSP plugin-resolution failure on the first attempt was resolved by rerunning the same commit; no dependency-version change was required.
- No local Gradle build was run from this session.
- No physical-device QA was performed.

## Device QA required

1. Open Pomodoro, verify the 240dp square, Pause/Resume, focus completion prompt, explicit rest start, rest completion prompt and next focus.
2. Fold Pomodoro during focus/rest; verify folded icon shows phase and remaining time and completion notification appears; wake and confirm session continuity.
3. Open several Notes; verify default accents differ, remain stable after close/reopen, and explicit custom colours remain unchanged.
4. Rotate to landscape; verify left/right handles align over the navigation-bar strip and are 60% height; test three-button and gesture navigation, check for SystemUI occlusion/touch interception, then rotate back and verify portrait inset/height is unchanged.
5. Export a backup with several container-specific Force Stop lists; test normal restore merge, exact rollback replacement including empty lists, and restore of an older archive without the optional field.
6. Open Shield > Ad Filter; verify title, Compose list, Up navigation, blocklist enable/disable, import, download and reload behaviour.
7. Separately retest Settings only after its own AppBar null crash is diagnosed and fixed.

Passing CI does not replace device QA.
