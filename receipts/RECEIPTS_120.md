# Receipt 120 — Sidebar Grid Artwork, Floating Notes and Native Ringer Slider

**Date:** 2026-12-10  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/sidebar-notes-grid-volume-refinements-20261210` (013)  
**Base:** Branch 012, `feature/reader-sidebar-notification-stability-20261210`, source commit `c2f14bc7ba36416e50539092da75679c9095107e`

## Approved scope

Implement the user's selected Sidebar backlog items in order: Task 17 (reduce grid icon artwork by 1dp), Task 11 (make the Floating Notes Edit popup usable at very small sizes), Task 9 (Media mute plus a Ringer slider, subject to Android platform behaviour), and Task 12 (distinct persistent accent colors for simultaneous Notes).

## Implementation

- `app/src/main/res/layout/item_sidebar_app.xml`: changed only ImageView `scaleX/scaleY` from `0.98` to `0.9596`. The measured 49dp max bounds, 8dp parent padding, grid cell and touch target remain unchanged. This produces approximately 1dp smaller visible artwork.
- `FloatingMiniAppWindow.kt`: kept the Edit popup header/close control pinned; moved controls into a vertical ScrollView; wrapped compact horizontal control rows in HorizontalScrollViews. The custom hex/RGB controls remain within the scrollable content. Added a test accessor for the scroll container.
- `NoteAccentColorAllocator.kt`: added stable six-color allocation ordered by the existing snapshot timestamp and instance ID on first migration; subsequent assignments are persisted and do not depend on later timestamps. Already-assigned and non-default/custom colors are reserved and preserved; legacy shared-default values receive the next unused palette color; the palette repeats after exhaustion.
- `FloatingMiniAppBridge.kt`: migrate legacy Note snapshots before opening/restoring Notes, persist color plus assignment marker, and update any already-live Note window if migration changes its accent. The migration does not alter note text, formatting, bounds, or history.
- `NotePersistenceCoordinator.kt`: persist `accent_color_assigned=true` with the existing payload; no Room/database schema or backup format migration.
- `SidebarItem.kt` and `MediaVolumeHandler.kt`: add a separate `Ringer Slider` action using `ADJUST_SAME` and `FLAG_SHOW_UI`. Existing Media mute/unmute behaviour is unchanged.

## Android volume limitation and fallback

The public `AudioManager.adjustStreamVolume` call targets one stream per invocation. Android documents `ADJUST_SAME` as a way to show current stream volume without changing it. There is no documented public app API here to force Media and Ringer sliders to remain visible simultaneously. The reliable fallback is the existing Media mute action plus a separate Ringer Slider action; do not claim simultaneous native sliders without target-device verification.

## Tests added/updated

- `NoteAccentColorAllocatorTest.kt`: six distinct palette colors, repeat after exhaustion, custom/assigned-color preservation, non-Note exclusion and stable persisted assignments.
- `NoteRefinementAndLifecycleTest.kt`: verify scroll container creation, distinct/persisted colors for new Notes, explicit custom-color preservation, and one-time migration of legacy Notes.
- `MediaVolumeHandlerTest.kt`: verify the Ringer Slider is available and maps to `ADJUST_SAME + FLAG_SHOW_UI`.

## Verification

- GitHub Actions run: pending.
- Unit-test totals: pending.
- Debug APK artifact URL, size and SHA-256: pending.
- Physical-device QA: pending. CI cannot prove WindowManager scroll reachability, exact visual grid/touch behaviour, or OEM SystemUI volume-panel presentation.

## Boundaries

- No changes to Firewall packet filtering, DNS policy, VPN/WireGuard enforcement, Reader, notification ownership, or launcher behavior.
- Media mute/unmute does not alter Ringer volume or mute state.
- Ringer Slider only requests the native current-volume UI; it does not adjust the Ringer stream.
- No hidden/SystemUI API is used.
- Branch 013 remains unmerged. Do not merge into `main` without approval.
