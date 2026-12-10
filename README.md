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

The immediate goal is to establish and verify the pre-009 baseline, then selectively restore later independent features in separately reviewed batches. No later feature implementation is imported by the creation of this branch.

## Recovery rules

- Keep Branch `015` and all later historical branches unchanged as references; do not delete, rewrite or merge them.
- Preserve Branch `008`'s Sidebar window lifecycle as the initial baseline.
- Do not import Branch `009)'s warm cached-Sidebar shell, related window reuse, page activation, or dependent lifecycle changes as part of unrelated feature restoration.
- Review each proposed feature batch with the user before importing it.
- For each batch, inspect the complete commit/file diff and shared dependencies; separate mixed-purpose files rather than copying them wholesale.
- Import only the agreed scope, with focused tests and a build/CI check where possible.
- Keep a record of imported commits, files, dependencies, tests and remaining device QA.
- Do not merge to `main` without approval.

## Baseline

Branch `016` was created directly from Branch `008` at its existing head. Branch `008)'s inherited Reader, Sidebar, Launcher and Firewall work remains present. The recovery branch initially contains no feature imports from Branches `009) through `015`.

## Numbering

Branch `000` is reserved for `main`. Branch `016` is the next numbered branch after Branch `015`. New branches receive the next sequential number. Older branches created before the numbering scheme remain untouched and are not retroactively renumbered.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
