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


# Receipt 117 — Direct Handle-Element Gesture Execution Repair

**Date:** 29 November 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/handle-direct-element-actions-20261129  
**Base commit:** b25d10f1da23870584236f719c3ea5fa779d8ed7

## Scope

Repair the direct-element handle gesture path and scope the Add Element picker exclusions to that flow only.

## Changes

- The Handle Settings direct-element picker now passes `IS_HANDLE_GESTURE_SELECTION=true`, a dedicated context separate from Floating Trigger association. It excludes Folder, Popup Widget and Android Widget only in this flow, without hiding the Floating Trigger option or changing normal Sidebar page editing.
- The selection result is now persisted by the Handle Settings result callback only. The picker no longer also configures the gesture internally, avoiding duplicate writes and reloads.
- HandleService now sends the trigger action as a package-scoped broadcast, using the shared action and extra constants expected by ElementActionRegistry.
- ElementActionRegistry now logs actual receiver delivery, rejected payloads and dispatch outcomes. A submitted broadcast is no longer the only evidence available.
- Registry prefix recognition now includes `pwa:` and `quick_call:`, which already have parser and dispatcher support.
- Folder and Popup Widget actions without UI callbacks now report unhandled instead of returning success for a no-op.

## Tests

- Added a unit test asserting that PWA and Quick Call prefixes are recognised by the registry and unknown prefixes are rejected.
- Automated tests and device verification are pending; no success is claimed until CI and device checks complete.

## Files changed

- `app/src/main/java/com/example/core/HandleService.kt`
- `app/src/main/java/com/example/feature/element/ElementActionRegistry.kt`
- `app/src/main/java/com/example/feature/element/ElementActionDispatcher.kt`
- `app/src/main/java/com/example/feature/settings/handle/HandleSettingsScreen.kt`
- `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
- `app/src/test/java/com/example/feature/element/ElementIdParserTest.kt`
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_103.md`

## Boundaries

- No changes to Sidebar page container dispatch, launcher gestures, Firewall, Map, Track B imports, translation/ML Kit or standalone Google AI Studio projects.
- No PR or merge to `main`.
- Physical-device testing remains required.


## CI follow-up — picker eligibility assertion correction

GitHub Actions run #698 failed at `FloatingTriggerTest.testAddElementActivityFullPickerFallbackAppliesSameEligibilityRules` (553 tests completed, one failure). The failure was a source-text assertion still requiring the pre-existing condition `if (!isFloatingTrigger)` directly around the Widget entry. The implementation now correctly uses the combined condition `!isFloatingTrigger && !isHandleGestureSelection` so the three exclusions apply to both direct-selection contexts while ordinary Sidebar editing remains unaffected.

The test is updated to assert the intended eligibility contract explicitly:
- Android Widget and Popup Widget are within the restricted picker block.
- Folder uses the same restricted context.
- Floating Trigger association still uses its separate flag and remains visible in handle-gesture selection.
- The Floating Trigger fallback picker retains its existing non-hybrid mode and no eager activation.

This is a test expectation update, not a change to runtime picker behaviour. CI must be rerun before APK assembly or test success is claimed.


## CI follow-up — run #699 test isolation and assertion diagnosis

GitHub Actions run #699 (commit `ab87bbfc101e5702c48c30013395feb42dec2b01`) completed with 553 tests and two failures:
- `FloatingTriggerTest.testAddElementActivityFullPickerFallbackAppliesSameEligibilityRules` failed because the assertion searched `AddElementActivity.kt` for an extra that is actually passed by `HandleSettingsScreen.kt`. The test now reads the correct source file; runtime behaviour is unchanged.
- `ReaderArchitectureAndBackupTest.testPreventFalseNextProgressShortChapterCompletionAndResumeSeparation` failed even though its test file and reader implementation are unchanged from the successful base commit run #696. Inspection found the new registry-prefix test initialised the process-wide `ElementActionRegistry` singleton using a mock Context. The test now exercises a pure prefix predicate without constructing the singleton. This removes the new test's global Context side effect; the next full CI run must confirm whether that was the cause of the reader failure.

The branch comparison shows no Reader source or Reader test files changed in this repair. Run #696 at base commit `b25d10f1da23870584236f719c3ea5fa779d8ed7` passed. Run #699 did not produce an APK because unit tests failed. No runtime Reader changes were made.


# Receipt 118 — Sidebar Folder Popup Parent-Grid Scale Correction

**Date:** 30 November 2026  
**Repository:** schuylervian-hash/Vian-World  
**Branch:** feature/sidebar-folder-popup-grid-scale-20261130  
**Base commit:** ac01cd1d6f4b9438694d3396d81e6ca1ad7154a6

## Scope

Correct the Hybrid Grid Sidebar folder popup because its 65dp cells and 49dp icon cap made its items smaller than regular Hybrid Grid elements.

## Changes

- Folder popup cell width and height now come from the tapped folder tile's measured dimensions, which are the same square cell dimensions used by regular Hybrid Grid elements.
- If the anchor has not been measured, the fallback cell width is derived from the Hybrid Grid page width and configured column count.
- Popup icons now use the same expanded sizing as regular Hybrid Grid elements: no 49dp maximum, with the icon taking the available image area.
- The shared `item_sidebar_app` layout's 8dp inner padding remains in effect on every side.
- Existing configured column behaviour, valid-item filtering, content-driven rows, screen-size caps and scrolling remain.
- Existing PopupWindow focus/touch/IME flags, edge clamping, theme styling, click actions, long-press menus, outside dismissal and dim callbacks remain unchanged.
- No new LogKeeper event was added: this is a visual sizing correction, not a new runtime action or state transition. Existing Hybrid Grid action diagnostics remain unchanged and no user content or PII is logged.

## Files changed

- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_103.md`

## Verification

- Source changes are based on the latest direct-handle-gesture branch, which includes the previously passing CI run #703.
- Static source review confirms the folder popup now uses its actual parent cell dimensions and matches normal Hybrid Grid icon sizing and padding.
- No local Gradle build was available in this session.
- GitHub Actions verification for this new commit is pending.
- Physical-device QA is not performed and remains required.

## Device QA

1. Open a Hybrid Grid folder and compare its popup items with ordinary elements on the same page.
2. Check one-item, partial-row and multi-row folders.
3. Confirm icon size and 8dp padding match the parent grid's regular items.
4. Confirm the popup remains touchable without stealing keyboard focus or hiding an already-open keyboard.
5. Test placement near screen edges, vertical overflow/scrolling, outside dismissal, app launch, other item actions and long-press menus.

## Boundaries

- Only the Hybrid Grid Sidebar folder popup and its blueprint/receipt records were changed.
- The launcher home-screen folder popup, AppsPageView folder popup, Popup Widget implementation, Firewall, Map and standalone Google AI Studio projects were not changed.
- No PR or merge to `main` was created.
