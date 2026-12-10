# Vian World

**Branch number:** `016`  
**Branch role:** Recovery and selective feature-restoration branch  
**Based on:** `feature/net-speed-connectivity-indicator-20261208` (`008`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

Branch `016` is a controlled recovery line created from Branch `008`, before the Branch `009` warm cached-Sidebar lifecycle changes.

The immediate goal is to establish and verify the pre-009 baseline, then selectively restore later independent features in separately reviewed batches. At creation, Branch 016 contained no later feature implementation. The first selectively restored batch is recorded below; subsequent imports remain separately reviewed.

## Recovery rules

- Keep Branch `015` and all later historical branches unchanged as references; do not delete, rewrite or merge them.
- Preserve Branch `008`'s Sidebar window lifecycle as the initial baseline.
- Do not import Branch `009`'s warm cached-Sidebar shell, related window reuse, page activation, or dependent lifecycle changes as part of unrelated feature restoration.
- Review each proposed feature batch with the user before importing it.
- For each batch, inspect the complete commit/file diff and shared dependencies; separate mixed-purpose files rather than copying them wholesale.
- Import only the agreed scope, with focused tests and a build/CI check where possible.
- Keep a record of imported commits, files, dependencies, tests and remaining device QA.
- Do not merge to `main` without approval.

## Imported feature batches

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

Branch `016` was created directly from Branch `008` at its existing head. Its initial application baseline is Branch `008`; the first selective import from Branch `015` is documented below. No Branch `009` warm-cache lifecycle code is included in this batch.

## Numbering

Branch `000` is reserved for `main`. Branch `016` is the next numbered branch after Branch `015`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
