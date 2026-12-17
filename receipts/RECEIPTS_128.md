# Receipt 128 — Branch 025 Sidebar Edit Menus, Mini-App Editor & Three-Column Hybrid Grid Calibration

**Date:** 18 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/025-sidebar-reader-shield-fixes`  
**Branch number:** `025`  
**Code validation head:** `d5ef6bcff3898da033202a63f9b5e7eb381a2c69`  
**Branch README update:** `68aef447d76bb4a9be80527f25b66746fbacd843`  
**Main README directory update:** `c19691c535c1f4e7c7b1f88af074d51436594703`

## Scope

Continue the approved Branch 025 work from CHAT-0178:
- Normal Apps Grid and Hybrid Grid parent/folder-popup long-press menus for Folders and floating mini-app elements.
- Floating mini-app Edit must be a real edit screen, with icon change/reset inside it.
- Match the supplied three-column Hybrid Grid reference more closely while preserving the extra Sidebar header controls and existing custom width preferences.
- Correct and re-verify the Reader top-bar Edit visibility test after the previous CI failure.

Task 29 (full PWA backup/restore), Log Keeper split, general hardening, Reader APK minification, and unrelated backlog items were not included.

## Source inspection and diagnosis

- GitHub is the source of truth. A local shallow clone was attempted but the execution environment could not resolve `github.com`; no local build was available.
- GitHub file-level reads and writes were used; GitHub Actions is the build/test environment.
- Workflow #1678 attempt 1 (run ID `50153260409`) assembled/uploaded the APK but Reader test dependency resolution hit Maven Central HTTP 429 for a Robolectric artifact.
- The rerun attempt (job ID `154663934452`) did execute the Reader suite: 716 tests completed, 1 failed at `ReaderMiniAppTest.kt:1091`, in `testReaderStickerHidingAndTopBarPencilVsNoteEditButton`.
- The test asserted `View.visibility` directly. Android return-default-values JVM stubs do not reliably expose that property mutation. The source already sets the button to GONE initially and updates visibility from the active-book state; the test now observes an explicit presentation-state value mirrored by the same setter. This does not change the intended visible/hidden UI behaviour. Device verification is still required.

## Changes committed

| Area | Change | Commit |
|---|---|---|
| Floating Reader window | Added explicit Reader top-bar Edit presentation state; one setter updates both the state and actual View visibility. | `97610a9a0851629d8e01a99ea9cf81544c8aa8f7` |
| Reader test | Assert the explicit presentation state instead of reading the Android stub's unreliable `View.visibility`. | `cd3d9f9d26038522140e8c8ce4d9ba800dcbfc6c` |
| Sidebar action helper | Added canonical floating mini-app ID classification; optional suffixes no longer break catalogue matching. | `ae37687d6a6f52d32a54a740439350af5d6be3b9` |
| Hybrid Grid | Applied shared classification to parent grid and folder popup; floating mini-app Edit opens the dedicated editor; Folder/mini-app icon reset is kept inside Edit. | `a8c6a36d9cd252a9496be4be6264b07b5f086737` |
| Apps Grid | Applied shared classification; floating mini-app Edit opens the dedicated editor; separate Reset Icon is suppressed for Folder/mini-app entries. | `d7d13ce001b0ed8f96ecbb064c00b231eead41aa` |
| Sidebar sizing | Changed the default three-column Hybrid Grid width from 219 dp to 210 dp in initial and page-layout calculations. Existing saved width overrides and other column-count defaults are preserved. | `745c3c0734770d62d7edf71d54feb1bfb8cf7b62` |
| Manifest | Registered the dedicated editor in the existing `:heavy` process. | `c826a28c4643c69d1c24900716a44c65e2f0e281` |
| Mini-app editor | Added `FloatingMiniAppEditActivity`: current action label/icon preview, Change Icon action that opens the existing icon picker for result, and Done. Reset remains available inside the picker. | `806fe116576b17b526e8b6839b1103a00a2e1713` |
| Regression tests | Added coverage for every `ALL_FLOATING_WINDOWS` action ID, with and without a suffix, and negative classification cases. | `703b7848e1579b0e3d56c4fcb4bdf70aa8c39437` |
| Hybrid folder popup follow-up | Suppressed the remaining standalone Reset Icon entry in the Hybrid Grid folder popup for Folder/mini-app elements. | `d5ef6bcff3898da033202a63f9b5e7eb381a2c69` |

## Visual calibration rationale

The supplied 720 × 1640 screenshots were estimated at approximately 438 px and 420 px wide. At the observed 2× density, these correspond to 219 dp and 210 dp. The three-column Hybrid Grid default now uses 210 dp, giving 70 dp square cells instead of 73 dp. Existing 8 dp inner padding and current icon scaling remain; icon size follows the narrower cell. Explicit saved width overrides remain authoritative.

This change does not force-reset a saved width preference. If the device has an explicit saved 219 dp width, that preference is intentionally retained.

## README maintenance

- Branch 025 README now records the dedicated mini-app editor and three-column calibration, and points to this receipt.
- Main README Branch 025 directory purpose was updated.
- Both README writes were read back and verified.
- No branch was created or renumbered; Branch 026 remains the next new branch.

## CI status at receipt creation

- Workflow #1680 (run ID `50167751933`) was cancelled after later source pushes superseded it.
- Workflow #1687 (run ID `50168517196`) was cancelled after the Hybrid Grid folder-popup reset suppression follow-up.
- Workflow #1688 (run ID `50168725843`) was running against code head `d5ef6bcff3898da033202a63f9b5e7eb381a2c69`. At receipt creation, setup had completed and Launcher unit tests were in progress. No final test result or APK artifact is claimed here. Update this receipt after the workflow completes.

## Verification boundaries and device QA

- GitHub file read-back verified the shared classifier, both Hybrid Grid handlers, Apps Grid handler, dedicated editor registration, test coverage, and both 210 dp width branches.
- No local Gradle build was possible.
- No physical-device QA has been performed.
- After CI completes, verify on device:
  1. Apps Grid: long-press Folder and each floating mini-app; menu must be exactly Edit and Remove.
  2. Hybrid Grid parent and folder popup: repeat, including nested Folder; menu must be exactly Edit and Remove.
  3. Open floating mini-app Edit; Change Icon opens the picker, selection returns to the editor, Reset is inside the picker, and Done returns to the Sidebar.
  4. Save/cancel/back Folder edits; confirm names, icons, children, nested folders, positions and dimensions persist or roll back correctly.
  5. Compare the three-column Hybrid Grid panel/cells/icons/padding against the reference. Confirm saved custom widths and other column counts are unchanged.
  6. Verify Reader Edit remains hidden with no active book and appears for an active EPUB; confirm it still opens Book Tracker.
  7. Repeat the Branch 025 Reader, floating-window gesture and Shield Settings regression checks from CHAT-0177.

No merge to `main` was performed. No Google AI Studio project files, credentials or keystores were changed.
