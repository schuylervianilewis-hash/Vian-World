# Vian World

**Branch number:** `018`  
**Branch role:** Targeted Firewall Settings crash repair  
**Based on:** `feature/notes-edit-popover-scroll-20261211` (`017`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

Branch `018` is a targeted repair branch created directly from the verified Branch `017` head. It preserves all Branch 017 work and addresses only the Firewall Settings AppBar lookup crash, with a focused regression test. No whole-branch merge or cherry-pick is used.

Branch `017` remains the source for the Notes Edit popup, Pomodoro, Note accents, landscape handles, per-container Force Stop backup/restore, and Shield Ad Filter toolbar/navigation repair. This branch does not import Daily Usage Refresh, notification ownership changes, Reader changes, Sidebar lifecycle work, or broader Firewall/VPN behaviour.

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

## Targeted repair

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

## Baseline

Branch `018` starts at the verified Branch `017` head (`8e9a38c7f06dedb210d6b1928aa35370631e208c`). Branch 016 contains the Branch 008 recovery baseline plus the five approved, CI-passing features. No Branch 009 warm-cache lifecycle, page activation retry, z-order, or Sidebar lifecycle code is introduced by this batch.

## Numbering

Branch `000` is reserved for `main`. Branch `018` is the next numbered branch after Branch `017`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
