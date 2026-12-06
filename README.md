# Vian World

**Branch number:** `006`  
**Branch role:** RF Scanner, Knitting Camera and Floating Reader corrections  
**Based on:** `feature/floating-reader-pomodoro-20261206` (`005`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

Branch `006` is a focused implementation follow-up to branch `005`. It covers:

- RF Scanner session-only Noted Points history, Copy, a distinct exact-centre phone marker and honest qualitative signal presentation.
- Knitting Camera compact framing and actionable feedback refinements while preserving its existing CameraX, capture, Auto Capture and review workflow.
- Correct Literader icon treatment: grey book symbol only in the folded Reader bubble; consistent original full-colour Literader launcher artwork for the Floating Window Mini-Apps picker, Sidebar element and Launcher Home Screen element.
- A focused audit of the existing Floating Reader mini-app, preserving working branch 005 functionality and fixing only Reader-specific defects.

Cellular/SIM information, other floating mini-app redesigns, Add Element/Folder changes and unrelated refactors are out of scope.

The task-specific implementation blueprint is `work-in-progress/RF_RADAR_KNITTING_CAMERA_TEMP_PLAN.md`. The exact implementation and verification state must be checked against commits, tests, CI and device QA; this README is a branch guide, not proof of completion.

## Numbering

This is branch number `006`. New branches created from this point onward receive the next sequential number (`007`, `008`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is used as the source of truth for this implementation branch.

## License

GNU General Public License v3.0. See `LICENSE`. The upstream projects are also GPL-3.0 licensed.


## Reader follow-up (branch 006)

- Preserve Reader in the main process and keep the existing warm fold/unfold instance and rolling chapter cache.
- Cold start prefers the saved last-active book, then a valid snapshot book, then the most recent Recent entry whose EPUB file exists.
- Reader/Tracker share one Undo for direct jumps greater than four chapters; normal Next/Previous and smaller jumps do not create Undo.
- The existing one-second chapter-edge hold-and-drag gesture remains in place.
