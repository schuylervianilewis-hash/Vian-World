# Vian World

**Branch number:** `010`  
**Branch role:** Sidebar Home Grid and Floating Reader responsiveness  
**Based on:** `feature/net-speed-connectivity-indicator-20261208` (`008`) at `382b6cd47bc5734e2bc039d194e259da0ac886b0`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

Branch `009` targets the slow, frequently used Sidebar and Reader interactions without redesigning their existing features.

- Reuse the existing Sidebar window shell after a normal close. Suspend the selected page, release element runtime instances and detach the outside-touch shield; recreate the shield and resume the page on the next open.
- Evict the hidden Sidebar shell when Android reports background-level memory pressure. Keep the existing lazy page creation and ViewPager2 behavior.
- Keep the Reader's existing floating view tree attached but `GONE` during a normal fold, so unfold can reveal the same live view instead of removing and re-adding the overlay. Bulk/memory-trim folding still detaches it.
- Instantiate Reader Library, Reading and Folder Browser screens only when each screen is first needed. Create Android TextToSpeech only when the user taps Speak.
- Add transition-only timing diagnostics for Sidebar open/close and Reader fold/unfold. Diagnostics must not capture book titles, text, paths, selections or network payloads.
- Replace the Lite Reader's approximate tile artwork with the original Android adaptive-icon layers in both the Add Element picker and Sidebar catalog. Keep the folded Reader control's separate simple book glyph unchanged.

The task-specific plan is `work-in-progress/SIDEBAR_READER_PERFORMANCE_PLAN.md`. Verify implementation and build status against source, CI, APK artifacts and physical-device QA; this README is not proof of device success.

## Preserved inherited work

Branch 009 retains branch 008's connectivity-aware Internet Speed Monitor and all inherited Firewall, Sidebar, Launcher, Reader, backup, Folder, RF Scanner and Knitting Camera work.

## Boundaries

- Do not change Firewall enforcement, Internet Pause, WireGuard behavior, HandleService process ownership or NetSpeedManager sampling/lifecycle.
- Optimize the Main-process Sidebar first page/Home Grid; other existing Heavy-process pages may remain heavier.
- Preserve Home Grid layout, placement, scroll position, widgets, folder interactions, edit state and all existing Sidebar pages.
- Preserve Reader book/chapter/scroll state, selection, bookmarks, TOC, search, auto-scroll and TTS behavior.
- Do not change Floating Notes in this branch.
- Do not refactor unrelated features or merge to `main` without approval.

## Numbering

This is branch number `009`. New branches created from this point onward receive the next sequential number (`010`, `011`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Purpose

Fix Shield Ad Filter screen toolbar initialization and include Force Stop Apps whitelist preferences in Sidebar element backup/restore. The Force Stop Apps launch/app-drawer issue is explicitly out of scope.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth for this implementation branch.

## License

GNU General Public License v3.0. See `LICENSE`. The upstream projects are also GPL-3.0 licensed.
