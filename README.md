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

Branch `008` adds connectivity-aware status-bar states on top of the branch 007 implementation.

- Show the existing combined upload + download speed number only while Android reports a validated default network and neither Internet Pause nor a fail-closed WireGuard data-path failure is active.
- Use one monochrome stop symbol for both checking and disconnected states.
- Preserve the combined throughput calculation, separate upload/download notification values, sampling cadence and foreground-service ownership.
- Allow a short network-handover grace period so a successful Wi-Fi-to-cellular transition does not flash a false disconnected state.
- Keep idle connected traffic at a numeric zero; a zero-byte sample alone is never treated as disconnection.

The task-specific implementation plan is `work-in-progress/NET_SPEED_CONNECTIVITY_INDICATOR_PLAN.md`. Verify implementation and build status against commits, CI, artifacts and physical-device QA; this README is not proof of device success.

## Preserved inherited work

Branch 008 retains branch 007's Reader text selection and chapter edge gesture/lifecycle work, Reader Settings and Book Tracker backup, Sidebar activity return routing, Pomodoro catalogue registration, Folder editor transaction, and notification/Reader toolbar refinements. It also retains the branch 006 RF Scanner, Knitting Camera and Reader work, plus the earlier Add Element flow changes.

## Boundaries

- Do not alter the existing combined throughput calculation or the notification's separate upload/download rates.
- Do not infer connectivity from TrafficStats speed being zero.
- Do not change Internet Pause or WireGuard enforcement/recovery semantics; only expose their effective blocked state to the indicator.
- Do not refactor unrelated Reader, Sidebar, Launcher or Firewall code.
- Do not merge to `main` without approval.

## Numbering

This is branch number `008`. New branches created from this point onward receive the next sequential number (`009`, `010`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is the source of truth for this implementation branch.

## License

GNU General Public License v3.0. See `LICENSE`. The upstream projects are also GPL-3.0 licensed.
