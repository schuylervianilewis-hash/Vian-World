# Receipt 127 — Branch 025 Sidebar, Reader and Shield corrections

- **Branch:** `feature/025-sidebar-reader-shield-fixes`
- **Branch number:** `025`
- **Base:** Branch 024, `f503e43047ea491c2d3c044f81c3815cc4b9f697`
- **Implementation head:** `3597e60996332dfb22a84e02019f51140b6ac3f4`
- **CI:** pending at the time of this receipt update; see workflow #1674, run ID `50150302888`.
- **APK artifact:** pending.
- **Device QA:** not performed.

## Implemented source scope

- Hybrid Grid normal parent and folder-popup long-press menus include Folder Edit and floating mini-app Edit.
- Hybrid Grid Folder direct-save updates the Hybrid Grid JSON storage and preserves cell geometry instead of writing to the Apps Grid storage key.
- Apps Grid floating mini-app Edit classification follows all IDs in `ALL_FLOATING_WINDOWS`.
- Reader Book Info is moved into the bottom action row. The eight-action row uses fixed 40dp controls in a horizontal scroll container so narrow floating windows do not shrink the touch targets.
- Reader top-bar Edit routes to Book Tracker for the active EPUB; it is hidden when no book is open. Reader Settings remains in the bottom toolbar.
- Reader fold presentation uses the non-blocking SharedPreferences checkpoint path; durable sleep/save paths remain synchronous. Checkpoint enqueue, fold/unfold bounds and callback stages, and total fold/unfold duration are logged for on-device comparison.
- Shared mini-app drag hold is set to 300 ms and the regression test asserts the new value.
- Shield ActivitySettings receives `${applicationId}.shield` affinity, a direct finish-on-toolbar-Back action and a null-safe Support ActionBar guard; tests cover affinity and finish behaviour.

## Verification

No test or APK result is claimed until workflow #1674 completes for the implementation head. Physical-device checks remain required for UI behaviour, Back navigation, gesture feel, and measured fold/unfold responsiveness.
