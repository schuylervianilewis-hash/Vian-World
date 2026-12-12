# Vian World — Branch 019

**Branch number:** `019`  
**Branch role:** Reader performance, selection, navigation and backup hardening  
**Based on:** `feature/firewall-settings-appbar-repair-20261212` (`018`)  
**Base commit:** `47978b946c25c75a13824a0633ac67186bca9af6`  
**Implementation plan:** `work-in-progress/READER_PERFORMANCE_SELECTION_NAVIGATION_PLAN.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Branch 019 purpose

Branch `019` was created directly from the verified Branch `018` head. It preserves the Firewall Settings/AppBar repair and inherited Branch 017/016 work, and applies only the consolidated Reader performance, selection, navigation, and backup scope. GitHub is the implementation source of truth; no Google AI Studio changes are part of this branch.

### Reader implementation scope

- Create the Reader Library only when needed; when a last-book auto-open is pending, show a lightweight opening state and avoid constructing an unused Library tree.
- Create the Reading view only when a book is opened, and create the full File Browser only when requested.
- Defer the Library's embedded File Browser until its tab is selected; preserve SAF/DocumentFile access and IO-dispatched directory listing.
- Defer TOC, Bookmarks, and Search-in-Book panels until first use.
- Initialize Android TextToSpeech only when playback starts. Use utterance completion and range callbacks for progress and word highlighting, with paragraph highlighting when range callbacks are unavailable. Keep speech rate settings and suppress highlight/scroll work while the host is folded or hidden.
- Stabilize selectable-text context actions by retrying popup presentation after Android finishes updating the selection.
- Make edge-gesture chapter transitions explicit: next chapter starts at fraction 0; previous chapter from the start edge lands at fraction 1. Preserve the one-second hold gesture, progress accounting, and stale-load generation checks.
- Keep Book Info separate from the Chapter List/TOC action. Preserve the one-line chapter/percentage progress label and the existing rolling chapter cache.
- Harden the modular Book Tracker backup: persist a stable per-record origin key, merge progress monotonically, use metadata timestamps to avoid overwriting newer local details, and preserve only verified local EPUB links. Keep EPUB binaries, library rows, resume positions, and SAF grants outside this module. Continue accepting schema-v1 settings-only archives.
- Preserve existing warm-instance recovery, CLOSED/SLEEPING distinction, Tracker high-water progress, bookmark/search/TOC functionality, and undo behaviour.

### Verification and remaining device QA

- Focused unit tests cover lazy screen/panel creation, chapter-edge landing targets, Tracker backup merge semantics, and safe local EPUB link handling.
- GitHub Actions is the build/test authority. The workflow runs launcher, Firewall and Reader app tests as separate timed steps, still attempts debug APK assembly, uploads reports, and returns a failing status if any test suite fails. Existing Branch 018 failures must be distinguished from Reader regressions; this branch does not alter Firewall product code.
- Physical-device QA is still required for selection handles/context popup, cold/repeat startup, folded TTS/highlighting, SAF permissions, chapter edge gestures, process recovery, and backup/restore against real local EPUB records.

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

Branch `000` is reserved for `main`. Branch `019` follows Branch `018`; the next new branch is `020`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
