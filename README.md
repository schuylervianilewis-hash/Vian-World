# Vian World — Branch 025

**Branch number:** `025`  
**Branch role:** Sidebar normal-grid long-press repairs, Reader toolbar/navigation and fold responsiveness, shared floating mini-app drag timing, and Shield Settings return/crash repair  
**Based on:** `feature/024-shield-return-to-caller` (`024`)  
**Base commit:** `f503e43047ea491c2d3c044f81c3815cc4b9f697`  
**Implementation receipt:** `receipts/RECEIPTS_127.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Carry the agreed immediate corrections forward from Branch 024 without modifying the completed Shield ActivityMain task-affinity change or the earlier Branch 023 Folder transaction work.

## Scope

1. Normal Sidebar Hybrid Grid parent and folder-popup long-press menus expose Folder **Edit** and floating mini-app **Edit**. Floating mini-app Edit opens the existing icon editor; icon change remains inside Edit, with no separate Change Icon menu entry.
2. Folder Edit from Hybrid Grid commits back to the Hybrid Grid's actual persisted JSON while preserving cell span/position, including nested Folder replacement.
3. Apps Grid recognises every current `ALL_FLOATING_WINDOWS` catalogue ID, not only the original five IDs.
4. Reader Book Info moves into the bottom action row.
5. Reader top-bar **Edit** opens Book Tracker for the currently open EPUB; it stays hidden when no book is open. Reader Settings remains in the bottom toolbar.
6. Reader fold checkpoint writes no longer synchronously commit SharedPreferences on the visual fold path. Existing durable sleep/save paths retain their synchronous checkpoint path. Fold/unfold duration logs are added for measurement.
7. Shared floating mini-app top-bar/folded-trigger hold-before-drag timing matches LiteReader at 300 ms; early movement still cancels the drag.
8. Shield Settings gets the dedicated `${applicationId}.shield` task affinity, caller-preserving toolbar Back, and a null-safe Support ActionBar guard.

## Boundaries

- Do not merge to `main` without approval.
- Do not change floating mini-app IDs, launch configuration, placement or runtime state.
- Do not change Reader's independent Settings action in the bottom toolbar.
- Do not weaken durable save ordering for sleep/shutdown.
- PWA full-state backup, Log Keeper split, general hardening and Reader APK/resource reduction remain separate roadmap work.

## Verification gates

- GitHub Actions full tests and APK assembly/upload.
- Confirm Reader toolbar order and Book Tracker routing.
- Confirm fold/unfold timing logs on-device against LiteReader; CI is not a performance benchmark.
- Confirm Sidebar Edit/Remove menus in Apps Grid, Hybrid Grid parent grid and nested folder popup.
- Confirm Hybrid Grid Folder name/icon/children persist on Save and roll back on Cancel/Back.
- Confirm Shield Settings opened from Shield and Android system Settings returns to the actual caller; verify no crash.
- Physical-device QA remains separate from CI.
