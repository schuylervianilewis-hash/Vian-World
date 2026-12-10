# Vian World

**Branch number:** `015`  
**Branch role:** Numbered development branch  
**Based on:** `feature/sidebar-touch-shield-pomodoro-compact-20261210` (`014`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

This branch continues from Branch 014 with a focused Sidebar lifecycle, utility, Pomodoro, volume and notification pass:

1. Reduce visible Apps Grid icon artwork by approximately 1dp while retaining the measured 49dp icon slot, grid cell, padding and touch target.
2. Keep the Pomodoro floating mini-app compact and square (240dp × 240dp), with its internal content scaled to fit.
3. Keep every Floating Notes Edit popup control reachable in very small windows through vertical and per-row horizontal scrolling.
4. Give each Note instance a stable default accent from a fixed six-color palette, persist the assignment, preserve existing custom/assigned colors, and repeat the palette after it is exhausted.
5. Keep Media mute/unmute behavior unchanged and add a separate native Ringer Slider action that requests the current Ringer stream UI without changing its volume or mute state.
6. Reassert the physical Sidebar-above-touch-shield WindowManager order on cached reopen, including cases where the shield object was retained by another hide/show path.
7. Repair selected-page reactivation after cached Sidebar reopen so a cleared Hybrid Grid is rendered again even when the first RecyclerView holder lookup misses its short retry window.
8. Add a streaming Text File Splitter utility with line-based split points, same-base-name numbered parts, and optional Markdown export.
9. Move Internet Pause from Utilities into the Privacy & Security subpage while preserving its existing system element ID.
10. Refine Pomodoro with an independent top-bar Pause/Resume control, explicit 5-minute rest acknowledgement, a completion dialog (toast fallback), and folded-bubble phase/time indication. Rest never starts automatically.
11. Consolidate Sidebar speed monitoring and Firewall/WireGuard state into one ongoing notification with the existing daily total, download/upload row, and expanded Pause/Open Shield actions.
12. Add a separate Media + Ringer Sliders element that requests both native stream UIs without changing either stream's volume or mute state.

## Implementation notes

- `item_sidebar_app.xml`: retain 49dp max measured icon bounds and scale only the displayed artwork to `0.9596`. The grid item layout, 8dp padding and parent click target are unchanged.
- `FloatingMiniAppWindow.kt`: keep the Edit popup header/close control fixed; put the controls in a vertical ScrollView and make compact horizontal control rows independently scrollable. The custom RGB panel remains inside the vertical content. Pomodoro windows are fixed at 240dp × 240dp and clamped to the available display bounds.
- `NoteAccentColorAllocator.kt`: allocate the six existing Note accent swatches in stable snapshot order on first migration. A durable `accent_color_assigned` payload marker distinguishes a saved assignment from legacy shared defaults. Non-default legacy/custom colors are preserved; newly assigned colors survive fold/wake and process restoration.
- `FloatingMiniAppBridge.kt`: migrate legacy Note snapshots before restoring/opening Notes, persist assignments, and update an already-live Note window if its accent changes during migration. Log Keeper records only the number of changed snapshots; it does not log note text.
- `MediaVolumeHandler.kt` and `SidebarItem.kt`: preserve the separate `Ringer Slider` and add `Media + Ringer Sliders`. Both streams are requested using `AudioManager.ADJUST_SAME` with `FLAG_SHOW_UI`; the requests do not change volume or mute state. Existing Media mute/unmute remains on `STREAM_MUSIC`.

- `SidebarWindowCoordinator.kt`: the full-screen outside-touch shield is a raw WindowManager overlay outside the managed z-order registry. On cached reopen, explicitly reattach the Sidebar above it whenever the shell was hidden or the shield was recreated; do not rely only on the manager's logical `already top` state.

## Native volume-panel behavior

The combined action issues display-only native UI requests for `STREAM_MUSIC` and `STREAM_RING` using `ADJUST_SAME` plus `FLAG_SHOW_UI`. This does not intentionally change either stream's volume or mute state. The actual panel layout and whether both controls remain visible together are determined by the device's Android SystemUI/OEM implementation; verify on the target device. No hidden SystemUI API or custom volume overlay is used.

## Boundaries

- Do not shrink the Apps Grid measured cell, icon slot, padding, labels or touch target; only visible icon artwork is scaled.
- Do not change Media mute/unmute semantics or alter Ringer volume/mute state when displaying either slider.
- Do not use hidden/SystemUI APIs to force multiple volume sliders.
- Do not change Note text, formatting, bounds, undo/redo, window lifecycle or backup format. The accent assignment is an additional payload field, not a database/schema migration.
- Preserve explicit custom Note colors and all non-Note mini-app behavior.
- No Firewall packet filtering, DNS, VPN, WireGuard, Reader or launcher behavior changes.
- The Sidebar ordering fix is limited to cached reopen; it does not change intended outside-tap dismissal or element launch/close semantics.
- Do not merge this branch into `main` without approval.

## Validation

- Unit coverage added for palette allocation, legacy Note color migration, compact Edit popup scroll-container creation, display-only Ringer Slider requests, and the combined Media/Ringer stream selection.
- GitHub Actions must pass launcher, Firewall and app unit tests, debug APK assembly and artifact upload.
- Physical-device QA remains required for the 240dp Pomodoro window/content fit, repeated Sidebar close/reopen taps (including tile, Edit and Settings controls), narrow/tiny Note windows, grid artwork/cell touch behavior, and the OEM volume panel. CI cannot verify WindowManager measurements or SystemUI presentation.

## Numbering

Branch `000` is reserved for `main`. Branch `015` follows Branch `014`; the next new numbered branch is `016`. Older branches created before the numbering scheme remain untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
