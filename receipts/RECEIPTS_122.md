# Receipt 122 — Branch 017 Floating Notes compact Edit popup

**Date:** 11 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/notes-edit-popover-scroll-20261211` (`017`)  
**Base:** Branch 016, `15c1879178ae39f48b60d56df27866025652ba9e`  
**Reference only:** Branch 015, `feature/sidebar-splitter-pomodoro-notification-consolidation-20261210`

## Approved scope

Recreate only the Floating Notes compact Edit popup scrolling improvement. Branch 015 is a behavioural reference; no whole-file copy, merge, or unrelated feature import is performed.

## Implementation

- Kept the Editor Options header and close affordance as direct popover children, outside the vertical scroll viewport.
- Added one vertical `ScrollView` for all editor controls.
- Added independent horizontal scrolling for Font Size, Style, Wrap/Spacing, Actions, and Accent rows.
- Kept the custom Hex/RGB panel inside the vertical scrolling content.
- Changed row labels to wrap-content widths so horizontal scrolling is meaningful and labels do not consume weighted width.
- Added a test accessor for the vertical scroll view and clear its reference during window teardown.
- Added focused unit coverage for the fixed header hierarchy, five horizontal rows, custom panel placement, and scroll range in a compact measured viewport.

## Files changed

- `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
- `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
- `README.md`
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_122.md`

## Explicit non-changes

- No Note accent allocator or migration logic.
- No Pomodoro changes.
- No Reader changes.
- No Sidebar cache, lifecycle, activation retry, z-order, or touch-shield changes.
- No notification, backup, Firewall, or landscape-handle changes.
- No app dependencies or manifest changes.
- Branch 016 and Branch 015 source branches remain unchanged.
- No merge to main.

## Validation status

- Implementation and focused test added.
- GitHub Actions CI: pending at receipt creation; record exact run and outcome after completion.
- Physical-device QA: not performed.

## Device QA required

1. Open Notes in a normal-size window and confirm all controls retain their existing behaviour.
2. Shrink the window to a very small height; scroll vertically and confirm the header/close affordance remains fixed.
3. Swipe each control row horizontally and verify every button and swatch remains reachable.
4. Expand Custom; vertically reach Hex input and all RGB sliders.
5. Tap Hex input and confirm the keyboard appears and the floating Note window remains usable.
6. Verify scrolling gestures do not unexpectedly drag the floating window; verify intentional window dragging still works from its existing drag region.
7. Confirm formatting, undo/redo, copy, clear, accent selection, and Note persistence are unchanged.
8. Open non-Note mini-apps and verify their shared floating window behaviour is unchanged.

CI passing will not replace this device QA.
