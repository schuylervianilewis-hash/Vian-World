# Receipt 122 — Landscape Trigger Handle Navigation-Bar Clearance

**Date:** 3 December 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/floating-reader-icon-standalone-20261203  
**Starting head:** 668648e50bc746e3ae679306cb671bd29ef22370

## Scope

Keep the floating trigger handles clear of Android's navigation bar when landscape rotation places the navigation bar along the left or right edge. No changes to Sidebar windows, floating mini-app windows, Firewall, or the separate Google AI Studio projects.

## Implementation

- Updated `TriggerHandleView` to read the overlay view's stable navigation-bar insets.
- Android 11+ uses `WindowInsets.Type.navigationBars()` with `getInsetsIgnoringVisibility`, so transiently hidden gesture navigation does not cause the handle to drift back under the reserved bar area.
- Android 8–10 uses the stable system insets as the compatibility path.
- Left and right edge handles are offset inward by the inset on their respective edge. The existing handle dimensions, along-edge position percentage, gravity, gesture detection and drag logic are retained.
- Insets and layout are refreshed when WindowInsets or view configuration changes, including rotation.
- Added a focused unit test for selecting the matching left/right inset and ensuring top/bottom edges are unaffected.
- Updated `blueprint/BLUEPRINT.md` and `blueprint/MASTER_PLAN.md`.

## Verification

- Source and test changes pushed to the feature branch. GitHub Actions result is pending at the time this receipt was written.
- Unit tests cover the pure edge-to-inset selection logic. They do not emulate Android's real overlay WindowInsets dispatch.
- Physical-device verification is still required in landscape with both three-button and gesture navigation, and in portrait to confirm unchanged placement.
- Verify handle taps/swipes still work and that the handle remains reachable on either side after rotation.

## Scope boundaries

- No fixed landscape offset was introduced.
- No handle settings, saved position percentages, Sidebar behaviour, floating mini-app windows or Firewall code was changed.
- No merge to `main`.
