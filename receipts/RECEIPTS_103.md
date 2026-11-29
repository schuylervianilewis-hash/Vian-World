# Receipt 116 — Sidebar Folder Popup Compact Mini-Sidebar Layout

**Date:** 29 November 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/track-a-runtime-repairs-20261129  
**Starting commit:** fb015f39cdc1a583351ef9c77d50a4464dff8c3a

## Scope

Reduce the Sidebar folder popup's oversized cells, icons and unused space while preserving its existing keyboard/IME behaviour and interaction paths.

## Changes

- Replaced the popup's full Sidebar-width sizing with compact 65dp grid cells.
- Reused the existing `item_sidebar_app` layout without overriding its icon dimensions. Its 49dp maximum icon and 8dp padding on each side now determine the same visual rhythm as the normal Sidebar grid.
- Limited the number of columns to the available screen width without shrinking the icon scale.
- Calculated popup height from the actual number of valid folder items. The persisted `popupRows` value no longer reserves empty rows or clips content when the folder changes.
- Filtered unparseable/stale item IDs so they do not occupy blank cells.
- Preserved the non-focusable, touchable PopupWindow, `INPUT_METHOD_NOT_NEEDED`, and `SOFT_INPUT_ADJUST_NOTHING` behaviour so the popup does not steal focus from an open keyboard.
- Preserved existing item click actions, long-press menus, theme styling, dim callbacks and outside dismissal.

## Files changed

- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `blueprint/BLUEPRINT.md`

## Verification

- Source-level inspection confirms the folder popup no longer expands the icon beyond the standard item layout's 49dp maximum.
- Source-level inspection confirms compact 65dp cells and content-driven row sizing.
- Source-level inspection confirms the non-focusable/touchable PopupWindow and existing IME soft-input flags remain present.
- No local workspace was available for a Gradle build.
- GitHub Actions build and automated tests are pending for this commit.
- Physical-device QA remains required for actual spacing, keyboard persistence, edge positioning and item interactions.

## Boundaries

- Only the Hybrid Grid Sidebar folder popup was changed; the launcher home-screen folder popup and normal AppsPageView folder popup were not changed.
- No keyboard, focus, app-launch, long-press action or folder editing redesign was included.
- No unrelated modules, standalone Google AI Studio projects, Firewall or Map code were changed.
- No PR or merge to `main` was created.
