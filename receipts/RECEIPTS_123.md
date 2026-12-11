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

The existing Notes Edit popup implementation remains intact. Branch 015, Branch 016, Branch 010 and main are references/baselines and are not modified. No merge or cherry-pick is used.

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

- Side handles use zero horizontal navigation-bar inset in landscape.
- LEFT/RIGHT side handle height is reduced to 60% in landscape.
- Portrait and TOP/BOTTOM dimensions remain unchanged.

### App Tracker / Force Stop backup

- Preserve the legacy `appTrackerWhitelist` archive field.
- Add optional per-container `forceStopWhitelists`.
- Validate container keys and package names.
- Export empty per-container arrays so exact rollback can clear entries absent from the archive.
- Normal restore selects the most specific existing store (per-container Force Stop, then tracker, then primary legacy fallback) and merges incoming values; exact rollback replaces and clears destination-only keys.
- Exact rollback replaces the destination set and clears destination-only per-container keys.
- Keep the existing bulk preference synchronization path.

### Firewall

- Replace the Ad Filter screen's implicit ActionBar dependency with an explicit MaterialToolbar above the existing ComposeView.
- Set only ActivityBlocklists to `AppTheme.NoActionBar`.
- Preserve existing blocklist manager, callbacks, downloads, imports and reload operations.
- Add a Robolectric activity test for toolbar title and Up affordance.
- The separate ActivitySettings AppBar null crash is not fixed by this work and remains open.

## Files changed

- `app/src/main/java/com/example/feature/floating/PomodoroMiniAppInstance.kt`
- `app/src/main/java/com/example/feature/floating/PomodoroTimerSession.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppLauncherBubble.kt`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
- `app/src/test/java/com/example/feature/floating/PomodoroTimerSessionTest.kt`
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

## Explicit exclusions

- Notification consolidation and notification ownership changes.
- Sidebar warm-cache lifecycle, window reuse, page activation retry, z-order and touch-shield changes.
- Reader lifecycle and Reader backup coroutine changes.
- Broad Firewall, VPN, DNS, WireGuard or ServiceSinkhole changes.
- The ActivitySettings AppBar null crash.
- No merge to main.

## Validation status

- Focused tests added/updated for Pomodoro state transitions, Note accent assignment, landscape handle sizing, Force Stop whitelist validation/merge/replace, and Ad Filter toolbar structure.
- GitHub Actions status: **pending verification**. Record exact run, commit SHA, failed tests, and artifact status after Actions completes.
- No local Gradle build was run from this session.
- No physical-device QA was performed.

## Device QA required

1. Open Pomodoro, verify the 240dp square, Pause/Resume, focus completion prompt, explicit rest start, rest completion prompt and next focus.
2. Fold Pomodoro during focus/rest; verify folded icon shows phase and remaining time and completion notification appears; wake and confirm session continuity.
3. Open several Notes; verify default accents differ, remain stable after close/reopen, and explicit custom colours remain unchanged.
4. Rotate to landscape; verify left/right handles occupy the intended edge strip and are 60% height; rotate back and verify portrait placement/height is unchanged.
5. Export a backup with several container-specific Force Stop lists; test normal restore merge, exact rollback replacement including empty lists, and restore of an older archive without the optional field.
6. Open Shield > Ad Filter; verify title, Compose list, Up navigation, blocklist enable/disable, import, download and reload behaviour.
7. Separately retest Settings only after its own AppBar null crash is diagnosed and fixed.

Passing CI does not replace device QA.
