# Vian World — Branch 025

**Branch number:** `025`  
**Branch role:** Sidebar normal-grid Edit/Remove repairs, dedicated floating mini-app editor, three-column Hybrid Grid visual calibration, Reader toolbar/navigation and fold responsiveness, shared floating mini-app drag timing, and Shield Settings return/crash repair  
**Based on:** `feature/024-shield-return-to-caller` (`024`)  
**Base commit:** `f503e43047ea491c2d3c044f81c3815cc4b9f697`  
**Implementation receipt:** `receipts/RECEIPTS_128.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Carry the agreed immediate corrections forward from Branch 024 without modifying the completed Shield ActivityMain task-affinity change or the earlier Branch 023 Folder transaction work.

## Scope

1. Normal Sidebar Apps Grid and Hybrid Grid parent/folder-popup long-press menus expose Folder **Edit**/**Remove** and floating mini-app **Edit**/**Remove**. Floating mini-app Edit opens a dedicated editor with icon change/reset inside it; no separate Change Icon or Reset Icon menu entries.
2. Folder Edit from Hybrid Grid commits back to the Hybrid Grid's actual persisted JSON while preserving cell span/position, including nested Folder replacement.
3. Apps Grid and Hybrid Grid recognise every current `ALL_FLOATING_WINDOWS` catalogue ID, including IDs with suffix variants, through one shared canonical-action classifier.
4. Reader Book Info moves into the bottom action row.
5. Reader top-bar **Edit** opens Book Tracker for the currently open EPUB; it stays hidden when no book is open. Reader Settings remains in the bottom toolbar.
6. Reader fold checkpoint writes no longer synchronously commit SharedPreferences on the visual fold path. Existing durable sleep/save paths retain their synchronous checkpoint path. Fold/unfold duration logs are added for measurement.
7. Shared floating mini-app top-bar/folded-trigger hold-before-drag timing matches LiteReader at 300 ms; early movement still cancels the drag.
8. Shield Settings gets the dedicated `${applicationId}.shield` task affinity, caller-preserving toolbar Back, and a null-safe Support ActionBar guard.
9. Three-column Hybrid Grid default width is calibrated to 210 dp. Existing saved width overrides and other column-count defaults remain unchanged; cell sizing scales with the grid width and the shared 8 dp inner padding is retained.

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
- Confirm Folder and floating mini-app Edit/Remove menus in Apps Grid, Hybrid Grid parent grid and nested folder popup; confirm icon selection/reset stays inside floating mini-app Edit.
- Confirm Hybrid Grid Folder name/icon/children persist on Save and roll back on Cancel/Back.
- Confirm Shield Settings opened from Shield and Android system Settings returns to the actual caller; verify no crash.
- Verify the 210 dp three-column default only applies when no saved width override exists; other column counts remain unchanged.
- Physical-device QA remains separate from CI.
