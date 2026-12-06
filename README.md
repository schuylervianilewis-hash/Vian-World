# Vian World

**Branch number:** `005`  
**Branch role:** Floating Reader refinements and lightweight Pomodoro mini-app  
**Based on:** `feature/sidebar-add-element-unified-flow-20261206`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using Google AI Studio, GitHub and ChatGPT, with a little Claude along the way.

## Purpose

Branch `005` is a focused follow-up to branch `004`. It implements two Main-process floating mini-app improvements:

- Floating eBook Reader: use the original full-colour Literader launcher icon only in the folded bubble; keep the unfolded top bar icon-free; reduce the top bar and bottom toolbar dimensions; add a compact Bookmark/Share/Dictionary/Close selection popup; save the selected passage's reading position through the existing per-chapter bookmark record without storing selected text; and add a deliberate one-second chapter-edge drag gesture.
- Pomodoro: add a dedicated fixed-size Main-process mini-app with 25-minute focus and 5-minute break phases, explicit acknowledgement between phases, pause/resume, a lightweight in-memory timer, a folded time-only bubble, and explicit close cleanup. It uses no background service, scheduled alarm, notification, boot receiver, or persistent timer state.
- Reuse the existing offline StarDict service for Reader dictionary handoff and report unavailable/no-match lookup outcomes with Toasts.
- Focused regression tests for bookmark reuse, chapter-edge gesture direction, Pomodoro phase transitions, pause/resume and fixed window sizing.

The exact implementation and verification state must be checked against the branch commits and CI/device QA; this README is a branch guide, not proof that every item has passed testing.

## Numbering

This is branch number `005`. New branches created from this point onward receive the next number (`006`, `007`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is used mainly to build the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
