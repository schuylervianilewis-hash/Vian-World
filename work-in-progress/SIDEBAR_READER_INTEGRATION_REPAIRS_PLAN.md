# Temporary Implementation & Rebuild Plan — Reader and Sidebar Integration Repairs

**Status:** Main repair scope implemented on branch 007; run #1144 passed for commit `a81e464`; latest Reader book-details/chapter-list refinement awaits CI run #1146 and physical-device QA  
**Branch:** `feature/sidebar-reader-interaction-and-integration-repairs-20261207` (**007**)  
**Base:** `feature/rf-radar-knitting-camera-reader-20261206` (**006**)  
**Date:** 7 December 2026

This is the task-specific working plan. It supplements, but does not replace, the permanent Vian World blueprint or permanent to-do list. Scope is limited to the agreed CHAT-0110 plan.

## Scope and hard boundaries

1. Reader text selection and chapter edge hold-and-drag with visible progress feedback.
2. Reader lifecycle recovery for sleeping, explicit close/reopen and process restart.
3. Main modular Backup & Restore: Reader Settings and Book Tracker records only.
4. Sidebar-origin internal full-screen activity return routing.
5. Pomodoro catalogue/parser integration.
6. New Folder → existing Folder editor → Save/Cancel transaction.
7. Internet speed notification compact/expanded presentation.
8. Reader auto-scroll and progress/chapter control density.

Preserve the 006 implementation and existing Add Element multi-add behavior. Keep external app/link and Android Settings launches unchanged. Keep Launcher Home Screen shortcut-jump behavior unchanged. Do not change the Reader icon. Do not add EPUB binaries, Reader library files, resume state or SAF grants to the main modular backup. Do not change the memory-reclamation architecture.

## Stage 1 — Reader text selection and chapter edge gesture

### Implementation
- Make the reading TextView focusable in touch mode and request the existing Reader window-focus callback before native text selection begins. Do not request the soft keyboard.
- Keep the floating window focusable while selection ActionMode/handles are active; restore non-focusable state when selection ends.
- Prevent the parent ScrollView from intercepting the first edge-drag recognition movement. Return non-chapter drags to normal scrolling.
- Latch a valid edge direction after recognition so continuing the drag does not cancel it merely for exceeding the initial threshold.
- Add a direction-aware circular progress ring, filling over the one-second hold. Cancel on release, reversal, leaving the edge or selection. Do not trigger beyond first/last chapter.
- Keep arrow-button navigation independent.

### Verification
- Unit tests cover warm-state decision, long-drag direction recognition and selection/release cancellation policy.
- Physical-device QA remains required: long-press text, move selection handles, use Bookmark/Share/Dictionary, dismiss selection, normal scroll/tap, both edge directions, ring progress, early release, reversal, edge departure, chapter boundaries and separate arrow-button operation.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending.

## Stage 2 — Reader lifecycle and last-used book

### Implementation
- Warm restoration is valid only when the durable snapshot was `SLEEPING` and the matching in-memory session is still warm.
- Explicit `CLOSED` reopen must be treated as cold recovery even if a stale warm-session marker existed.
- Clear Reader warm-session state after a successful explicit close.
- Process restart remains cold even if the last durable state was sleeping.
- Preserve exact screen/book/chapter/scroll on same-process sleeping wake.
- Use the existing last-active book recovery path for explicit reopen and cold restart; do not substitute Recent[0] when a valid saved book exists.
- Add low-PII Log Keeper decision records for snapshot state and warm/cold decision.

### Verification
- Unit tests cover the warm decision predicate.
- Physical-device QA required: sleeping bubble wake, explicit close/reopen, process restart, deleted/missing EPUB and last-active pointer validation.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending.

## Stage 3 — Reader Settings and Book Tracker backup

### Implementation
- Upgrade the modular Reader module schema from 1 to 2 while continuing to accept schema-1 settings-only archives.
- Export/import Reader settings and all Book Tracker fields/records.
- Deduplicate by `backupOriginKey`; safely match legacy blank-key same-device rows only when source ID and immutable identity fields agree.
- Preserve high-water progress and existing local EPUB links on normal merge.
- Ignore source EPUB IDs on normal cross-device import; new imported tracker rows remain unlinked unless a matching local tracker row already exists.
- Include source IDs/link IDs only so exact same-device rollback can reconstruct its pre-restore rows.
- Add DAO delete-all support for exact rollback only.
- Keep EPUB binaries, Reader library, resume state and SAF folder grants excluded.
- Preserve all non-Reader modules and modular rollback semantics.

### Verification
- Unit tests cover schema 1 compatibility, schema 2, required tracker array, duplicate origin keys, progress/rating validation and numeric settings.
- Physical-device QA required: export/import, repeat import idempotence, existing local link preservation, new unlinked tracker import, rollback after a later module failure, and confirmation that EPUB/library/resume/SAF data are untouched.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending.

## Stage 4 — Sidebar activity return routing

### Implementation
- Add a shared launcher that unwraps Activity contexts.
- Activity callers use their existing task; non-Activity Sidebar/service callers use `NEW_TASK | MULTIPLE_TASK` so a full-screen internal Activity does not reuse the existing Launcher Home task.
- Apply only to app-owned full-screen destinations: Internet Pause, Force Stop confirmation, Log Keeper, Screen Record, RF Radar, Knitting Camera, Camera Measure, Ghost Camera/Arrangement Checker, internal Settings, PWA Player, Recordings and recording permission/settings flows.
- Preserve external apps, browser links, arbitrary IntentAction and Android Settings launches.
- Do not change `SidebarElementLaunchActivity` or the Launcher Home Screen shortcut-jump path.

### Verification
- Unit test covers Activity vs non-Activity task flag policy.
- Physical-device QA required: launch each affected internal Activity from Sidebar over another app and verify Back returns to that app; separately verify launcher shortcut-jump still goes Home and external launches remain unchanged.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending.

## Stage 5 — Pomodoro

- Add `pomodoro_floating` to `ALL_FLOATING_WINDOWS` with the alarm icon.
- Preserve the existing dispatcher and Pomodoro mini-app runtime.
- Parser/catalogue regression test added.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending add/icon/tap/sleep/wake QA.

## Stage 6 — New Folder editor flow

- After style/name configuration, launch the existing `SidebarEditActivity` with the pending folder ID and metadata.
- The Folder editor owns Save/Cancel. Only after Save does AddElementActivity return the completed folder to the original destination.
- Cancel/Back leaves the pending folder unplaced.
- Preserve continuous child multi-add and Launcher Home Screen's native folder exception.
- Add transaction tests for pending children, commit and cancel.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending normal Sidebar, Hybrid Grid, Apps Grid multi-add and nested child multi-add QA.

## Stage 7 — Internet speed notification

- Folded speed-monitor notification: throughput data only; action views hidden.
- Expanded notification: same throughput data plus Firewall Pause and Open Shield actions.
- Shield-only notification with speed monitor off retains its compact actions.
- Split content binding from action binding and reduce expanded vertical padding while retaining 48dp action targets.

**Code status:** Implemented; automated test/build pending.  
**Device status:** Pending compact/expanded data and action-tap QA.

## Stage 8 — Reader toolbar density

- Auto-scroll play/pause is symbol-only with accessible content descriptions.
- Reduce auto-scroll control row height and bottom padding.
- Tighten progress/chapter row padding without shrinking the existing chapter-button touch targets.

**Code status:** Implemented; automated test run pending.  
**Device status:** Pending visual and touch-target QA.

## Build and verification plan

1. Run the repository CI workflow: `./gradlew :launcher:testDebugUnitTest :firewall:testGithubDebugUnitTest :app:testDebugUnitTest --no-daemon --stacktrace`.
2. Assemble the debug APK: `./gradlew :app:assembleDebug --no-daemon --stacktrace`.
3. Record workflow run URL, test counts, APK artifact name, size and SHA-256 in the next receipt.
4. Inspect failures and fix only failures caused by this branch. Re-run the full workflow after any correction.
5. Device QA is a separate gate; a successful CI build does not prove floating-window focus, Android task return, notification layout or lifecycle behavior on a physical device.

## Log Keeper and privacy rules

- Record lifecycle decision, task-routing destination/mode, backup record counts and Folder Save/Cancel outcomes.
- Do not log book titles, comments, selected text, EPUB paths, tracker content or other user reading content.
- Avoid per-frame/per-touch log spam. Log meaningful transitions only.

## Current implementation checkpoint

- Reader interaction/lifecycle, backup, activity routing, Pomodoro, Folder flow, notification and toolbar changes are committed to branch 007.
- Branch 007 remains separate from `main`; no merge or branch-number changes were made.
- Physical-device QA: pending.
- Permanent blueprint and permanent to-do list: unchanged.

## Follow-up — CI #1143 diagnosis and Reader book-details/chapter-list refinement (7 December 2026)

### CI diagnosis and recovery

- Run [#1143](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47818022751) tested commit `a93c82e3289754f8237df891d6a57e2518a53886` and failed in the Reader unit-test stage.
- Checkout, JDK 21, Android SDK, Gradle setup, Firewall Rust toolchain and locked dependency fetch all passed. APK assembly and upload were skipped.
- The only failed assertion expected `getAutoScrollPlayPauseButtonForTesting().contentDescription` to return `Start auto-scroll`. The production button sets this accessibility description, but the local JVM Android stub returns `null` from the View getter. This was a test-environment assertion defect, not evidence of a production control failure.
- Commit `a81e4646eea41c75a718eb68102f0e92f7b5a704` removed only that invalid getter assertion; production auto-scroll behavior was not changed.
- Run [#1144](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47860466583) passed on `a81e464`: 667 tests, 0 failures, 0 errors, 0 skipped. APK assembly and upload both succeeded.
- Verified APK artifact: `vian-world-debug`, 52,858,680 bytes, artifact ID `16076854514`, artifact ZIP SHA-256 `5cd50d9df9bc48dc042aa4428c63f71759137541308c8c0bbf003ec1df40822e`. This artifact predates the book-details/chapter-list refinement below and must not be treated as a build of that newer UI.

### Reader book details and chapter list

- Removed the full book-name TextView from the toolbar header row.
- Added a compact 40dp book/chapter icon button with accessibility description `Book details and chapters`; it opens the existing scrollable chapter list.
- Removed the duplicate Chapters icon from the bottom action row; the row now contains six actions.
- Expanded the chapter-list card using 6dp top/side margins and 6dp/4dp internal padding. Retained a 44dp bottom clearance for the floating window's shared bottom-right control pill rather than allowing the list to cover it.
- Added regression coverage for the compact button, opening/closing the chapter list, card insets and updated action count.
- Commits: `dc60956075b2f8ad913f3aa50adfba2e776f6d10` (UI) and `7b0ab1dd71a1f0a81378dc949c8338bc29eee700` (tests).

### Latest verification checkpoint

- Latest UI/test commit: `7b0ab1dd71a1f0a81378dc949c8338bc29eee700`.
- Push workflow [#1146](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47879354387) initially cancelled during Android SDK setup before tests ran; the job log ended with `The operation was canceled` while sdkmanager was fetching remote repository metadata. No test failure was reported and no artifact was produced by that attempt.
- The cancelled job was rerun. JDK 21, Android SDK, Gradle cache, Firewall Rust toolchain and locked dependency fetch all passed. The rerun entered the launcher/Firewall/host unit-test Gradle task but was also cancelled (`The operation was canceled`) before test reports were produced. APK assembly and upload were skipped; no test failure was reported and no artifact was produced. The cancellation source is not established from the available logs, so do not attribute it to code or guess at who/what cancelled it.
- Device QA remains pending. In particular, verify the new button's tap target, that it opens the chapter list, that the larger list does not collide with the floating control pill, and that selecting a chapter still navigates and closes the list.
