# Vian World — Branch 020

**Branch number:** `020`  
**Branch role:** Reader background TTS playback and visible-position synchronization  
**Based on:** `feature/reader-performance-selection-navigation-20261213` (`019`)  
**Base commit:** `22d4ef4358ebb2480d120d2c6e151e8806f91a72`  
**Implementation scope:** `ReaderTtsPlaybackService`, visible-offset start, fold/unfold audio continuity, Reader TTS UI reconnection  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Branch 020 purpose

Branch `020` was created from the verified Branch `019` head (`22d4ef4358ebb2480d120d2c6e151e8806f91a72`). It isolates the Reader background-TTS change; Branch `019` remains unchanged. GitHub is the implementation source of truth; no Google AI Studio changes are part of this branch.

### Branch 020 implementation scope

- Move TextToSpeech ownership out of ReaderReadingView into ReaderTtsPlaybackService, declared as a media-playback foreground service in the existing :heavy process.
- Start from the first visible text line at the current Reader scroll position, preserving the source character offset through chunking.
- Keep audio running when the floating Reader folds or its view is detached; suppress visual/highlight work while hidden and reconnect the view to the active playback state when it returns.
- Preserve chapter continuation, manual chapter seeking, pause/resume, stop, speech rate, current spoken offset, and Tracker high-water semantics.
- Show a private ongoing playback notification with Pause/Resume and Stop actions. This is only the Reader playback notification; do not change Sidebar speed-monitor or Firewall/VPN notification ownership.
- Keep explicit stop on Reader close/release. Folding is not a stop action.
- Focused tests cover chunk/source offsets, visible scroll-position resolution, and playback-state reattachment. Device QA is still required for fold/unfold audio continuity, Android foreground-service restrictions, notification controls, TTS engine variation, chapter changes, and process recovery.

### Verification status

- GitHub Actions run [1488](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359) tested commit `66ebf1830aa75913f532f9531235c59de0b67997`.
- Launcher tests: passed. Firewall tests: passed.
- Reader app tests: 707 executed, 704 passed and 3 failed in `ReaderMiniAppTest`. The new `ReaderTtsTextNavigatorTest` passed all 6 tests.
- The three Reader failures match the known Branch 019 failures: an `OverlayAccessPolicy.getPrefs()` null test-fixture failure; a TTS control label assertion expecting `▶` but receiving empty text (the construction code is unchanged from Branch 019); and the Chapter List content-description mismatch (`Chapter List` expected, `Book details and chapters` actual).
- Debug APK assembly and upload: passed. Artifact: [vian-world-debug](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359/artifacts/16666103964), ID `16666103964`, archive SHA-256 `bf97b8a6796b0dac49228e8c9be6ca1b4b455ee6913c8607cd952130b3406c5b`. The APK inside is 60,477,544 bytes, SHA-256 `16a12a6c083c710b01880ec62cfedca02442b70fe2f2655680d99eea4f19d965`.
- Test reports: [vian-world-unit-test-reports](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359/artifacts/16666415746), ID `16666415746`.
- Workflow conclusion: **failure**, because the final gate correctly rejects the 3 Reader test failures. Do not call this CI-green. Physical-device QA remains outstanding.
- No changes to Sidebar/VPN notification ownership, Pomodoro, Notes, Launcher refresh, Daily Usage correction, or backup whitelist behavior are included.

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

Branch `000` is reserved for `main`. Branch `020` follows Branch `019`; the next new branch is `021`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
