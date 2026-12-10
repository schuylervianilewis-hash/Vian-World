# Vian World

**Branch number:** `014`  
**Branch role:** Numbered development branch  
**Based on:** `feature/sidebar-notes-grid-volume-refinements-20261210` (`013`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

This branch applies a focused runtime refinement pass on top of Branch 013:

1. Reduce visible Apps Grid icon artwork by approximately 1dp while retaining the measured 49dp icon slot, grid cell, padding and touch target.
2. Keep the Pomodoro floating mini-app compact and square (240dp × 240dp), with its internal content scaled to fit.
3. Keep every Floating Notes Edit popup control reachable in very small windows through vertical and per-row horizontal scrolling.
4. Give each Note instance a stable default accent from a fixed six-color palette, persist the assignment, preserve existing custom/assigned colors, and repeat the palette after it is exhausted.
5. Keep Media mute/unmute behavior unchanged and add a separate native Ringer Slider action that requests the current Ringer stream UI without changing its volume or mute state.
6. Reassert the physical Sidebar-above-touch-shield WindowManager order on cached reopen, including cases where the shield object was retained by another hide/show path.

## Implementation notes

- `item_sidebar_app.xml`: retain 49dp max measured icon bounds and scale only the displayed artwork to `0.9596`. The grid item layout, 8dp padding and parent click target are unchanged.
- `FloatingMiniAppWindow.kt`: keep the Edit popup header/close control fixed; put the controls in a vertical ScrollView and make compact horizontal control rows independently scrollable. The custom RGB panel remains inside the vertical content. Pomodoro windows are fixed at 240dp × 240dp and clamped to the available display bounds.
- `NoteAccentColorAllocator.kt`: allocate the six existing Note accent swatches in stable snapshot order on first migration. A durable `accent_color_assigned` payload marker distinguishes a saved assignment from legacy shared defaults. Non-default legacy/custom colors are preserved; newly assigned colors survive fold/wake and process restoration.
- `FloatingMiniAppBridge.kt`: migrate legacy Note snapshots before restoring/opening Notes, persist assignments, and update an already-live Note window if its accent changes during migration. Log Keeper records only the number of changed snapshots; it does not log note text.
- `MediaVolumeHandler.kt` and `SidebarItem.kt`: add `Ringer Slider` under Volume. It uses `AudioManager.ADJUST_SAME` with `FLAG_SHOW_UI`, so it requests the native Ringer stream UI without changing volume or mute state. Existing Media mute/unmute remains on `STREAM_MUSIC`.

- `SidebarWindowCoordinator.kt`: the full-screen outside-touch shield is a raw WindowManager overlay outside the managed z-order registry. On cached reopen, explicitly reattach the Sidebar above it whenever the shell was hidden or the shield was recreated; do not rely only on the manager's logical `already top` state.

## Platform limitation

Android's public AudioManager API selects one stream per volume adjustment. It does not provide an app-facing documented control to force Media and Ringer sliders to remain visible simultaneously. This branch therefore keeps Media mute's existing native UI and exposes a separate Ringer Slider action as the reliable native fallback. Do not claim that both sliders appear simultaneously; verify the actual system panel on the target OEM/device.

## Boundaries

- Do not shrink the Apps Grid measured cell, icon slot, padding, labels or touch target; only visible icon artwork is scaled.
- Do not change Media mute/unmute semantics or alter Ringer volume/mute state when Media is toggled.
- Do not use hidden/SystemUI APIs to force multiple volume sliders.
- Do not change Note text, formatting, bounds, undo/redo, window lifecycle or backup format. The accent assignment is an additional payload field, not a database/schema migration.
- Preserve explicit custom Note colors and all non-Note mini-app behavior.
- No Firewall packet filtering, DNS, VPN, WireGuard, Reader or launcher behavior changes.
- The Sidebar ordering fix is limited to cached reopen; it does not change intended outside-tap dismissal or element launch/close semantics.
- Do not merge this branch into `main` without approval.

## Validation

- Unit coverage added for palette allocation, legacy Note color migration, compact Edit popup scroll-container creation, and the display-only Ringer Slider request.
- GitHub Actions must pass launcher, Firewall and app unit tests, debug APK assembly and artifact upload.
- Physical-device QA remains required for the 240dp Pomodoro window/content fit, repeated Sidebar close/reopen taps (including tile, Edit and Settings controls), narrow/tiny Note windows, grid artwork/cell touch behavior, and the OEM volume panel. CI cannot verify WindowManager measurements or SystemUI presentation.

## Numbering

Branch `000` is reserved for `main`. Branch `014` follows Branch `013`; the next new numbered branch is `015`. Older branches created before the numbering scheme remain untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
