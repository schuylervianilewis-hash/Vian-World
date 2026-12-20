# Vian World — Branch 025

**Branch number:** `025`  
**Branch role:** Sidebar normal-grid Edit/Remove repairs, dedicated floating mini-app editor, three-column Hybrid Grid visual calibration, Reader toolbar/navigation and fold responsiveness, shared floating mini-app drag timing, and Shield Settings return/crash repair  
**Based on:** `feature/024-shield-return-to-caller` (`024`)  
**Base commit:** `f503e43047ea491c2d3c044f81c3815cc4b9f697`  
**Implementation receipt:** `receipts/RECEIPTS_130.md`  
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


## Scope extension — 19 December 2026

Branch 025 now also carries the following focused reliability and UI work:

10. Reader fold/unfold is presentation-only across Library, Folder Browser, and Reading. The retained Reader instance and screen state stay alive; folded TTS playback remains independent and continues.
11. Reader's eight bottom actions use a compact equal-weight row without horizontal scrolling. Icon glyph sizing is fixed and independent of window expansion.
12. Launcher no longer evicts its catalogue and drawable cache for ordinary `TRIM_MEMORY_UI_HIDDEN` app switches. Actual memory-pressure callbacks can evict drawable references without discarding app metadata. Existing package-state refresh filtering remains in place.
13. Launcher and Sidebar share the full Launcher-style icon choice dialog (image, installed app, symbol, reset). Launcher and Sidebar keep their separate persistence stores and cache invalidation.
14. The Recordings element is listed under Add Element → Privacy & Security instead of Record. Existing `system:recordings` IDs remain parseable and continue opening the same recordings viewer.
15. The Privacy & Security picker has a distinct request code from the new-Folder editor, preventing its valid element result from being misrouted to folder-save validation.
16. Sidebar folder and mini-app icon writes are guarded while asynchronous persistence is in progress so Save/Cancel/Back cannot race an unfinished icon write.
17. Shared icon picker and its installed-app/symbol subdialogs now use compatible dialog contexts so Sidebar's platform Activity themes do not trigger AppCompat theme enforcement.
18. Reader fold no longer performs a progress checkpoint; it keeps the retained view and reading state, while normal debounced progress saves and durable sleep/shutdown saves remain responsible for persistence.
19. Landscape side handles reserve the stable navigation-bar inset on the corresponding physical edge instead of intentionally occupying that strip.
20. Call Recorder defaults to MIC when no source preference exists, while preserving an explicitly saved source choice.
21. The default app-private recordings folder is now narrowly exposed through FileProvider for sharing; custom SAF recording folders continue to share their content URIs.
22. Privacy & Security picker options are placed in a vertically scrollable content region beneath the fixed toolbar.

The work is scoped to the explicitly reactivated Branch 025 items. No unrelated backlog items were reactivated, no blueprint was changed, and no merge to main was made.
