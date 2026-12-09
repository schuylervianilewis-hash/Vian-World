# Receipt 119 — Landscape Sidebar Trigger Handle Navigation-Bar Placement

**Date:** 2026-12-09  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/shield-adfilter-force-stop-backup-20261209` (010)  
**Base:** Branch 010, previously verified head `1444198ac25f8f4eed613272865c5373c1f319be`

## Approved scope

Refine the existing left/right Sidebar trigger handle in landscape:
- Align the handle to the physical screen edge, allowing it to occupy the Android navigation-bar strip whether the bar is visible or temporarily hidden.
- Reduce the configured handle height to 60% in landscape.
- Preserve portrait inset behaviour, saved preferences, position percentage, gestures, drag behaviour, and top/bottom handle dimensions.

## Implementation

- `TriggerHandleView.kt`: landscape-aware inset selection returns zero for side handles; portrait continues to use the corresponding stable navigation-bar inset. Landscape side-handle height is calculated from the persisted configured height at 60%. Configuration and inset refresh paths remain in place.
- `HandleBehaviorFixesTest.kt`: added coverage for landscape zero-inset placement and height reduction, including portrait and top/bottom non-regression cases.
- Updated `blueprint/MASTER_PLAN.md`, `blueprint/BLUEPRINT.md`, and this branch's `README.md` to reflect the approved behaviour.
- No production gesture recognition, Sidebar window, Firewall, reader, or preference-schema changes.

## Commits

- Source: `e67df191fe5db7271d954c386b2ae52d1c929263`
- Tests: `9ad0f2b7f9163aefd7fb007f480355b2915fb23a`
- Master plan: `4c21175ca0962e98c9adbdeb913f7419cfe95ef8`
- Blueprint: `a6293ebd1227c39852b409dadaaf134ef9c129a6`
- Branch README: `f7553f56b3c9286ac4ef842e1c4ae9ec52d1ae8d`

## Verification

- Automated tests and APK build: pending GitHub Actions for the final receipt commit.
- Physical-device verification: pending. Specifically test landscape with three-button and gesture navigation, bar on either side, bar shown/hidden, touch activation over the bar, rotation, portrait restoration, and configured gesture dispatch.

## Boundaries

- Branch 010 remains unmerged.
- No changes to `main`, other branches, Firewall enforcement, Sidebar window placement, or handle preferences.
- Do not claim actual visual/touch overlap with Android's system navigation bar is verified until tested on the target device. System UI may retain priority over application overlays on some Android/OEM versions; if it obscures or intercepts the handle, the implementation will need a separate platform-specific design rather than assuming the overlay can sit above it.
