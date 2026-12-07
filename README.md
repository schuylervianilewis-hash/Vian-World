# Vian World

**Branch number:** `008`  
**Branch role:** Connectivity-aware Internet Speed Monitor status-bar indicator  
**Based on:** `feature/sidebar-reader-interaction-and-integration-repairs-20261207` (`007`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

Branch `008` adds connectivity-aware status-bar states on top of the complete branch 007 implementation.

- Keep the combined upload + download speed number visible only while Android reports a validated default network and neither Internet Pause nor a fail-closed WireGuard data-path failure is active.
- Use one monochrome stop symbol for both checking and disconnected states.
- Preserve the existing combined throughput calculation, per-direction notification values, sampling cadence and foreground-service ownership.
- Debounce ordinary network handovers so a successful Wi-Fi-to-cellular transition does not flash a false disconnected state.

The task-specific implementation plan is `work-in-progress/NET_SPEED_CONNECTIVITY_INDICATOR_PLAN.md`. The exact implementation and verification state must be checked against commits, CI, artifacts and physical-device QA; this README is not proof of device success.

## Boundaries

- Preserve all branch 007 Reader, Sidebar, backup and lifecycle changes.
- Do not alter the combined upload/download calculation or separate notification rates.
- Do not treat an idle zero-byte sample as disconnection.
- Do not change Internet Pause or WireGuard enforcement/recovery semantics.
- Do not merge to `main` without approval.

- Restore Reader text selection and its ActionMode/selection-handle lifecycle in the focusable floating window without summoning the keyboard.
- Repair the one-second chapter edge hold-and-drag interaction, prevent ScrollView interception from swallowing the gesture, and show a direction-aware circular progress ring.
- Distinguish a Reader folded to `SLEEPING` from one explicitly closed as `CLOSED`; preserve warm fold/wake and reopen the last-used book after explicit close or cold process restart.
- Extend the main modular Backup & Restore Reader module to Reader Settings and Book Tracker records only. Do not include EPUB binaries, the Reader library, resume state or SAF folder grants.
- Route Sidebar-origin internal full-screen activities in a separate task when launched from non-Activity contexts, so Back can return to the foreground task. Preserve external app/link/Android Settings routing and the Launcher Home Screen shortcut-jump exception.
- Register Pomodoro in the Floating Window Mini-Apps catalogue.
- Open a newly created Folder in the existing Folder editor before the folder is placed in its parent.
- Separate folded speed-monitor throughput presentation from expanded Firewall actions, and tighten expanded notification spacing.
- Tighten Reader auto-scroll controls and use symbol-only play/pause labels.

The task-specific implementation/build plan is `work-in-progress/SIDEBAR_READER_INTEGRATION_REPAIRS_PLAN.md`. The exact implementation and verification state must be checked against commits, CI, artifacts and physical-device QA; this README is not proof of device success.

## Boundaries

- Keep the Main-process lightweight floating mini-app architecture and heavy-process memory reclamation.
- Do not change the Reader icon.
- Do not change the Launcher Home Screen shortcut-jump element's destination.
- Do not include EPUB binaries, full Reader library or reading resume state in the main modular backup.
- Do not alter external app, browser/link or Android Settings launches.
- No unrelated refactors, no new features beyond the agreed plan, and no merge to `main` without approval.

## Numbering

This is branch number `008`. New branches created from this point onward receive the next sequential number (`009`, `010`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is the source of truth for this implementation branch.

## License

GNU General Public License v3.0. See `LICENSE`. The upstream projects are also GPL-3.0 licensed.
