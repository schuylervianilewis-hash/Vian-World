# Vian World — Branch 022

**Branch number:** `022`  
**Branch role:** Corrective Reader rebuild after Branch 021 device QA failure  
**Based on:** `feature/reader-lightweight-rebuild-20261213` (`021`)  
**Base commit:** `17dcbce998fb7d3404179cb65d36e4500e04567d`  
**Implementation scope:** Reader TTS Main/:heavy IPC and lifecycle, visible-line start and word highlighting, LiteReader-style selection timing, Reader hide/show folding, toolbar/top-bar layout correction, and shared one-second hold-before-drag gestures for mini-app top bars and folded triggers  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Branch 022 purpose

Branch `022` corrects the Reader defects found during physical-device testing of Branch `021`. Branch `021` remains the immediate source baseline and is not merged or rewritten. This is a Reader corrective line with one narrowly scoped shared floating-window gesture correction; GitHub remains the implementation source of truth and no Google AI Studio changes are part of this branch.

### Approved implementation scope

1. Replace the invalid process-local TTS state assumption with explicit package-scoped state broadcasts between the Main-process Reader and the `:heavy` playback service. Support state replay when the Reader view reconnects.
2. Ensure Pause, Stop and explicit Reader release dispatch commands without depending on a process-local `currentState` value. Keep folding separate from explicit Reader close: folding must not stop audio.
3. Correct the visible-line character offset calculation and TTS reveal coordinates. Apply word-range highlighting from `onRangeStart`, retaining the existing chunk fallback when word-range callbacks are unavailable.
4. Rework selection-menu timing around LiteReader's post-`ACTION_UP` selection check. Preserve Vian's Copy, Share, Bookmark, Dictionary and Close actions and native selection handles; do not import LiteReader's unrelated Reader/backup implementation.
5. Keep one folded Reader bubble attached to the floating root and reuse it by visibility changes. Preserve the same Reader instance, chapter and scroll position; folded presentation remains audio-only.
6. Move the Chapter List/TOC action into the toolbar icon row. Move chapter/total/percentage progress into the floating top-bar title slot, replacing the chapter title there. Keep the progress SeekBar and the separate Book Info action.
7. Preserve the previous/current/next chapter-text working set and keep memory policy separate from disk-cache retention.
8. Correct the shared floating-mini-app gesture layer: top bars, generic folded launcher bubbles, and Reader's attached folded trigger must require a stationary one-second hold before drag begins. Early movement cancels the drag; clean taps, top-bar double-tap maximize/restore, independent folded/expanded positions, and each mini-app's existing lifecycle remain intact.

### Explicit boundaries

- Do not change non-Reader mini-app lifecycle, content, or fold/detach policy. The only non-Reader change allowed is the shared top-bar/folded-bubble hold-before-drag gesture.
- Do not change the three-chapter policy or introduce a three-file disk-retention limit.
- Do not move TTS into ReaderReadingView or stop TTS when the Reader is folded.
- Do not suppress, weaken or silently replace inherited tests to make CI green.
- Do not claim smoothness or memory improvement without device measurements.
- Do not merge to `main` without approval.

### Verification gates

- Verify Main-to-`:heavy` state delivery, initial state replay, word-range delivery, Pause, Resume, Stop, repeated commands and explicit Reader-exit cleanup.
- Verify the single shared Vian World notification clears Read Aloud after Stop/exit without breaking Shield or Internet Speed Monitor ownership.
- Verify TTS starts at the first visible line, follows the spoken word, and resumes from the correct offset after Pause.
- Verify selection handles and all five custom actions on-device, including selection after ActionMode dismissal.
- Verify repeated fold/unfold reuses the attached bubble/root, preserves Reader instance/chapter/scroll and leaves TTS audio running with no folded controls.
- Verify top-bar and folded-trigger drag requires a one-second stationary hold across Reader, Notes, Dictionary, Translation, Pomodoro and other mini-apps; verify early movement does not drag or accidentally trigger a tap, and clean taps/double-taps still work.
- Verify Chapter List/TOC is in the toolbar row, Book Info remains separate, and the top bar shows chapter/total/percentage while the progress SeekBar remains usable.
- Preserve and inspect the three inherited Reader test failures recorded by Branch 021; do not mark them resolved without identifying and testing each.
- Run the complete GitHub Actions test/build pipeline and inspect test reports and the APK artifact.
- Physical-device QA remains mandatory for Android TTS engine behaviour, notification ownership, selection handles, overlay lifecycle and low-end fold/unfold responsiveness.

### Branch status

Branch `022` is the current corrective development line. Branch `021` and all earlier branches remain unchanged. The next new numbered branch is `023`.

### Implementation and CI receipt — 16 December 2026 (Run #1623, attempt 2)

- Implementation commit: `3750b2aa2077118f0b092728cd0b3a94a5c99f97`.
- CI-tested commit: `373950b03ad5f8b0343142714a0fce0387e76f28` (the subsequent README documentation commit; application source is unchanged from the implementation commit).
- Workflow: [Build Vian World Android #1623](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49865445437).
- Attempt 1 was blocked before Reader tests ran because Maven Central returned HTTP 429 while Gradle downloaded `org.robolectric:nativeruntime-dist-compat:1.0.20`. This was a dependency-rate-limit failure, not a failing test. Attempt 2 completed successfully.
- Launcher unit tests: 3 passed, 0 failures.
- Firewall unit-test Gradle task: passed.
- Reader app unit tests: 715 passed, 0 failures, 0 errors, 0 skipped across 98 test suites. `ReaderMiniAppTest` ran 34 tests.
- The two previously failing Reader tests now pass:
  1. `testReadingViewMinimalHeaderAndBottomToolbarOrderAndTitle` — the fixture now seeds a real five-entry TOC and matching chapter cache files.
  2. `testRestoreAfterBookTrackerDoesNotReAddAttachedHiddenViewAndIdempotentRestore` — the explicit folded-presentation state seam and idempotence guard pass while preserving the attached root and real view visibility operations.
- APK assembly and artifact upload: passed. Artifact `vian-world-debug`, ID `17032943179`; APK size 60,497,596 bytes; SHA-256 `0e36c47a8001e40ebe50f64381a29d4fafd078eb6553daee6135666a37ac512e`.
- Gradle heap: 4 GB. The pre-package snapshot recorded 15.6 GB total RAM, approximately 11.9 GB available RAM, 3 GB free swap, and 81 GB free disk. APK packaging completed without an OutOfMemoryError.
- Overall workflow: **success** on attempt 2.
- Physical-device QA has not been performed. Do not treat CI success as verification of on-device Reader folding, TTS, selection, notification or overlay behaviour.
- No merge to `main`.

## CI receipt — 16 December 2026 (Run #1619)

- Workflow: [Build Vian World Android #1619](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49640581984)
- Tested commit: `98c1549d84c01506ce15f5e1f0c92b67722f038d`
- Launcher unit tests: passed.
- Firewall unit tests: passed.
- Reader unit tests: 715 tests executed; 712 passed and 3 failed.
- APK assembly: passed.
- APK artifact upload: passed; artifact `vian-world-debug` (53,344,456-byte ZIP; contains `app-debug.apk`, 60,497,316 bytes).
- APK SHA-256: `80ba2a05a438b76e9715edc15590f5bd1eb7c12ade995317302274f61bd42416`.
- Overall workflow: failed at the final unit-test gate because the Reader suite failed. Do not describe this run as CI-green.

Reader failures recorded without suppression:
1. `ReaderMiniAppTest.testReadingViewMinimalHeaderAndBottomToolbarOrderAndTitle` — assertion at line 1183; also present in Branch 021.
2. `ReaderMiniAppTest.testRestoreAfterBookTrackerDoesNotReAddAttachedHiddenViewAndIdempotentRestore` — assertion at line 1020; also present in Branch 021.
3. `ReaderMiniAppTest.chapterListMovesToToolbarAndProgressMovesToFloatingTopBar` — assertion at line 422; newly introduced in Branch 022 (not present in Branch 021). This is a regression/verification failure in the newly requested toolbar relocation and must be investigated; do not classify it as inherited or waive it.

The duplicate Kotlin accessor and missing `Spannable` import are corrected; production Kotlin compilation and APK assembly now complete. The APK is available as a CI artifact, but full CI remains failed and physical-device QA has not been performed.

## Inherited Branch 021 purpose — preserved implementation baseline

Branch `021` is a targeted Reader rebuild based on the exact verified Branch `020` head. Branches `019` and `020` remain unchanged. GitHub is the implementation source of truth; no Google AI Studio changes are part of this branch.

### Approved implementation scope

1. Replace the Reader's 21-chapter in-memory working window with a current/previous/next working set. Prioritize the current chapter and load neighbours opportunistically. Keep disk retention separate and do not introduce unsafe cross-process disk eviction.
2. Move Reader chapter extraction off Main, cancel obsolete loads, and reject stale results before applying text or scroll state.
3. Keep TTS in its foreground service, but load only the currently spoken chapter transiently and load the next chapter at the chapter transition.
4. Preserve the same active Reader instance during Reader-only folding. Keep the Reader root attached and switch its contents to the existing folded-book button presentation. Do not use the sleeping mini-app wake/sleep lifecycle and do not change other mini-app folding.
5. Create the toolbar shell and optional controls only when requested. Preserve existing Reader features.
6. Keep full-book search transient and chapter-by-chapter; use a bounded/paged RecyclerView result list and release the search screen/results when closed.
7. Throttle resume checkpoint persistence while guaranteeing a final flush on chapter change, fold, close and stop.
8. Replace the repeated selection PopupWindow retry approach with a compact Lite Reader-style in-layout selection strip, preserving Copy, Share, Bookmark, Dictionary and Close plus native selection handles.
9. Integrate TTS status into the existing single Vian World notification presentation. Do not create a separate Reader notification or add TTS notification actions. Preserve Shield and Internet Speed Monitor behaviour and coordinate state across the main and `:heavy` processes without invoking the shared notification factory's main-process initialization from the TTS process.

### Explicit boundaries

- Do not rewrite EPUB import, unrelated Sidebar, Launcher, Firewall, backup, or other mini-app behaviour.
- Do not enforce a three-file disk limit; memory and disk policies remain separate.
- Do not move TTS back into ReaderReadingView.
- Do not destroy/recreate the active Reader on fold.
- Do not claim memory or speed improvements without measurements.
- Do not weaken or conceal inherited test failures.
- Do not merge to `main` without approval.

### Verification gates

- Preserve the three inherited Reader test failures as visible baseline until individually verified and fixed.
- Test chapter cache boundaries, shifts, distant jumps, cancellation and stale-result guards.
- Test same-instance fold/unfold, geometry and scroll restoration, and unchanged folding for other mini-apps.
- Test TTS continuity, chapter transitions and process coordination.
- Verify exactly one Vian World notification while preserving Shield and speed monitor content.
- Test selection handles and all five menu actions.
- Test search cancellation, result bounds and cleanup.
- Run the full GitHub Actions test/build pipeline; inspect test reports and APK artifact.
- Measure main-process and TTS-process memory separately and combined.
- Physical-device QA remains a separate required gate for overlay attachment, TTS, notification behaviour, selection handles and low-end responsiveness.

## Inherited Branch 019 baseline

Branch 019 is retained unchanged as the source baseline for the Reader performance, selection, navigation and Tracker backup work. Its implementation details and earlier inherited recovery history remain below for traceability.


## Inherited Branch 018 baseline

Branch `018` is retained unchanged as the source baseline for the Firewall Settings AppBar lookup repair. Its historical purpose, feature batches, recovery rules, and validation notes remain below for traceability.

## Recovery rules

- Keep Branch `015`, Branch `016`, and all historical branches unchanged as references/baselines; do not delete, rewrite or merge them.
- Preserve Branch `008`'s Sidebar window lifecycle as the initial baseline.
- Do not import Branch `009`'s warm cached-Sidebar shell, related window reuse, page activation, or dependent lifecycle changes as part of unrelated feature restoration.
- Review each proposed feature batch with the user before implementing it.
- Recreate approved behaviour against the Branch `016` target using Branch `015` and Branch `010` only as references; never merge or cherry-pick their commits.
- Inspect complete source/target file diffs and dependencies before editing. A whole-file replacement is acceptable only when the complete diff is exclusively the approved feature; mixed-purpose files must be patched by targeted hunks.
- Import only the agreed scope, with focused tests and a build/CI check where possible.
- Keep a record of imported commits, files, dependencies, tests and remaining device QA.
- Do not merge to `main` without approval.

## Inherited Branch 018 targeted repair

### Batch 8 — Firewall Settings AppBar lookup crash (12 December 2026)

- Prevent the reported `ActivitySettings` null dereference when the `appbar` ID lookup returns null.
- Resolve the inset target from the explicit AppBar first, then the MaterialToolbar's AppBarLayout parent, then the toolbar itself.
- Log when the expected AppBar ID is missing; preserve top system-bar inset handling where a toolbar target remains available.
- Add Robolectric coverage for the Activity layout and all three resolution paths.
- Keep the Settings fragment, preferences, Firewall policy, VPN/WireGuard logic and notification ownership unchanged.

## Inherited feature batches from Branch 017

### Batch 2 — Floating Notes compact Edit popup (11 December 2026)

- Keep the Editor Options title and close affordance outside the scrolling viewport.
- Put all editing controls into a vertical `ScrollView` so narrow/short floating windows can reach lower controls.
- Wrap Font Size, Style, Wrap/Spacing, Actions, and Accent rows in independent `HorizontalScrollView` containers.
- Keep the custom Hex/RGB editor inside the vertical content; it expands below the accent row and remains vertically reachable.
- Preserve existing Note formatting, undo/redo, copy/clear, accent selection, custom color input, persistence, IME handling, window geometry, and non-Note mini-app behaviour.
- Implemented directly in the Branch 016 `FloatingMiniAppWindow.kt`; Branch 015 was inspected as a reference, not merged or copied wholesale.

### Batch 3 — Pomodoro compact timer and explicit phase acknowledgement (12 December 2026)

- Enforce a compact 240dp square Pomodoro window, constrained to available screen dimensions.
- Keep the focus/rest timer at 25/5 minutes.
- Separate Pause/Resume from phase acknowledgement. A completed phase waits for an explicit choice before starting the next phase.
- Add the top-bar Pause/Resume control, completion prompt with Toast fallback, and folded-bubble phase/time status.
- Preserve the in-memory timer session across folding; do not add persistence or change the existing process-restart policy.

### Batch 4 — Stable per-instance Notes accent colours (12 December 2026)

- Assign default accent colours deterministically across Note instances.
- Preserve explicit custom colours and previously assigned colours.
- Persist an assignment marker so the legacy shared default can be distinguished from a deliberate user choice.
- Run allocation before Note windows are reconstructed or opened; update the durable snapshots before the window is shown.

### Batch 5 — Landscape side-handle behaviour (12 December 2026)

- In landscape, LEFT/RIGHT side handles use zero horizontal navigation-bar inset, aligning directly over the navigation-bar strip.
- Reduce LEFT/RIGHT handle height to 60% of the configured height in landscape.
- Preserve portrait inset/dimensions and all TOP/BOTTOM handle dimensions.
- This is the explicitly approved 9 December placement refinement and supersedes the older inward-offset behaviour. Device QA must check both three-button and gesture navigation for SystemUI occlusion and touch interception.

### Batch 6 — App Tracker / Force Stop whitelist backup (12 December 2026)

- Preserve the legacy global `appTrackerWhitelist` field and add optional per-container `forceStopWhitelists`.
- Validate container keys, package names, array sizes, and archive compatibility.
- Export empty per-container arrays as well as populated arrays so exact rollback can clear a destination whitelist.
- Normal restore selects the most specific existing store (per-container Force Stop, then tracker, then primary legacy fallback) and merges incoming entries; exact rollback replaces the set and clears destination-only container keys.
- Keep the existing bulk preference synchronization path.

### Batch 7 — Shield Ad Filter toolbar and Up navigation (12 December 2026)

- Use an explicit MaterialToolbar and ComposeView vertical layout for the Ad Filter screen.
- Set the Activity to the NoActionBar theme and provide a visible title and Up affordance.
- Keep the existing BlocklistManager, Compose callbacks, downloads, import/export, and reload behaviour unchanged.
- This does not fix the separate ActivitySettings AppBar null crash.

## Prior recovery baseline

### Batch 1 — independent Sidebar utilities and presentation (11 December 2026)

- **Shared grid artwork:** scale the shared `item_sidebar_app.xml` artwork to `0.9596` for the Hybrid Grid, Apps Grid, Widgets Grid, and folder grids that use this shared item layout. Preserve the 49dp maximum icon bounds, 8dp inner padding, measured cells, and parent touch targets.
- **Lite Reader adaptive icon:** add the adaptive mipmap resources and use them in the Floating Mini-Apps picker and Sidebar element model.
- **Internet Pause:** move its picker entry from Utilities to Privacy & Security while keeping existing `system:internet_pause` element IDs parser-addressable.
- **Volume controls:** add the standalone Ringer Slider and combined Media + Ringer Sliders. Both use `ADJUST_SAME` with `FLAG_SHOW_UI`; they request native stream UI without intentionally changing either stream's volume or mute state. Actual presentation remains Android/OEM-controlled.
- **Text File Splitter:** add SAF source-file and destination-folder selection, line-number split points, numbered same-base-name outputs, optional Markdown extension, streaming reads/writes, a single-thread IO worker with a UI busy guard that prevents overlapping preview/export tasks, state restoration, and cleanup of partial outputs after failure. The source file is not modified.
- **Text encoding limitation:** the importer reads UTF-8 and writes normalized LF line endings; it is not a byte-preserving splitter and does not preserve original CRLF endings or other encodings.
- **Explicit exclusions:** no warm cached-Sidebar shell, page activation retry, z-order/lifecycle changes, Notes, Pomodoro, Reader lifecycle, backup/restore, daily usage/notification ownership, Firewall notification changes, or landscape handle changes are imported in this batch.
- **Validation:** focused tests and GitHub Actions build/test validation are recorded in the corresponding receipt after execution. Physical-device QA remains separate.

## Inherited Branch 018 baseline

Branch `018` started at the verified Branch `017` head (`8e9a38c7f06dedb210d6b1928aa35370631e208c`). Branch 016 contains the Branch 008 recovery baseline plus the five approved, CI-passing features. No Branch 009 warm-cache lifecycle, page activation retry, z-order, or Sidebar lifecycle code was introduced by Branch 018.

## Numbering

Branch `000` is reserved for `main`. Branch `022` is the current corrective Reader line; the next new branch is `023`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
