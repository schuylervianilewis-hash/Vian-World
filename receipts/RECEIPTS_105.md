# Receipt 120 — Vian World Sidebar Back, Folder Popup, Outside Touch & Link Favicon Repair

**Date:** 2 December 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/sidebar-interaction-repairs-20261202  
**Baseline:** feature/pwa-links-force-stop-gate-20261130 @ 6a8d1dd1bea49f91ea73fadac3d9aa064676bfa4  
**Implementation head:** 8de154cf1ecba8cb532cf1f1972e80b9a4c22a0f

## Scope

Implement the approved CHAT-0068 Sidebar regression repair scope only: Link favicon loading/recovery, same-folder popup toggling in App and Hybrid Grids, popup-first Back handling in Main and Heavy processes, popup cleanup, consumed outside touches, and a subtle underlying-screen dim.

## Changes

- Unified the direct Sidebar Back-key path with `SidebarView.dispatchBack()`. The active page gets first refusal, then the existing keyboard dismissal path, then Sidebar close.
- Added `DISPATCH_PAGE_BACK` to the Heavy IPC command set. `HeavyPagePlaceholderView` requests Back handling from the active Heavy page; `HeavyPageHostManager` dispatches on the Heavy main thread and returns a bounded result. The wait is capped at 500ms; a timeout falls through to normal Sidebar Back handling rather than trapping the user.
- Made popup dim callbacks from Heavy-owned App/Hybrid pages asynchronous. This avoids a reverse Binder callback waiting on Main's UI thread while Main is synchronously awaiting the Heavy Back result.
- Added `FolderPopupToggleState`, shared by App Grid and Hybrid Grid, so same-folder taps close and a different folder can switch without a stale dismiss callback clearing the newly selected folder.
- Added `FolderPopupDismissTapGuard` for Hybrid Grid. The popup remains non-focusable and keeps its existing IME flags. When an outside tap dismisses it and the same tap passes through to the underlying folder tile, the immediate same-folder reopen is suppressed for 180ms; a different-folder tap is not suppressed.
- App Grid now tracks folder/widget popup identity, handles Back, switches/closes folders deterministically, and dismisses tracked popups on page unselection and detach. Hybrid Grid also dismisses its folder popup on Back, unselection and detach.
- Sidebar's own overlay no longer uses `FLAG_NOT_TOUCH_MODAL`. It retains `FLAG_WATCH_OUTSIDE_TOUCH`, so the first outside tap closes Sidebar and is consumed instead of reaching the underlying app or an IME key.
- Added `FLAG_DIM_BEHIND` with a 0.07 dim amount and copied that amount into the actual SidebarWindow params. The dim is attached to the Sidebar window and disappears with it.
- Link icon lookup now validates Link-specific paths before generic cache lookup. Legacy/missing Link paths evict stale Link memory entries and cannot fall through to generic metadata icon decoding, allowing the existing favicon recovery path to run.
- Custom Link icon intent is preserved. A missing/corrupt custom icon is not silently replaced by a site favicon, and a custom icon chosen while a favicon fetch is in flight is not overwritten.
- Replaced the AppsPageView folder log containing the user-defined folder label with a generic LogKeeper event. New diagnostics contain page IDs/status only, not Link URLs or user labels.

## Files changed

- `app/src/main/java/com/example/feature/sidebar/SidebarView.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarWindow.kt`
- `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
- `app/src/main/java/com/example/feature/sidebar/AppsPageView.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarAppsManager.kt`
- `app/src/main/java/com/example/feature/sidebar/FolderPopupToggleState.kt`
- `app/src/main/java/com/example/feature/sidebar/FolderPopupDismissTapGuard.kt`
- `app/src/main/java/com/example/feature/sidebar/IconMetadataFallbackPolicy.kt`
- `app/src/main/java/com/example/core/IconCacheManager.kt`
- `app/src/main/java/com/example/core/ipc/IpcModels.kt`
- `app/src/main/java/com/example/core/ipc/HeavyProcessHost.kt`
- `app/src/main/java/com/example/feature/heavy/page/HeavyPageHostManager.kt`
- `app/src/main/java/com/example/feature/sidebar/HeavyPagePlaceholderView.kt`
- `app/src/test/java/com/example/feature/sidebar/FolderPopupToggleStateTest.kt`
- `app/src/test/java/com/example/feature/sidebar/FolderPopupDismissTapGuardTest.kt`
- `app/src/test/java/com/example/feature/sidebar/IconMetadataFallbackPolicyTest.kt`
- `app/src/test/java/com/example/core/ipc/SidebarBackCommandTest.kt`

## Commit sequence

- `19f3e9b06dfa56c72eeffe34d2cf9632ba4ca46b` — Main implementation: touch/dim, Heavy Back IPC, App/Hybrid popup state/lifecycle, Link favicon cache and fallback repair.
- `2703231045c3e6c2b1871ea720466b815b153c4b` — Add Hybrid same-folder pass-through suppression without making the popup focusable.
- `8de154cf1ecba8cb532cf1f1972e80b9a4c22a0f` — Record only outside-touch dismissals for the Hybrid pass-through guard.

## Verification status

- Focused unit tests added but not yet run in this session.
- GitHub Actions build/test workflow: pending; the workflow is configured for `feature/**` branches and this branch commit will trigger it.
- No local Gradle build or physical-device run has been performed.
- No PR or merge to `main` has been created.
- CI cannot prove touch routing, IME behaviour, window dimming, popup timing or real favicon recovery on a physical device.

## Device QA

1. Main resident Hybrid Grid: open a folder; tap the same folder to close; tap again to reopen; tap a different folder and confirm it switches in one tap.
2. Heavy App Grid and secondary Hybrid Grid: repeat same-folder and different-folder taps. Confirm first Back dismisses the popup and the next Back closes Sidebar when no keyboard is active.
3. Widget Grid: navigate, open/close Sidebar and use Back; confirm no regression.
4. With the keyboard visible from the underlying app, tap a keyboard key outside Sidebar. Confirm Sidebar closes and the character is not typed. Separately verify Sidebar-owned text entry still works.
5. Tap outside Sidebar over another app. Confirm the app beneath does not receive the same tap. Reopen Sidebar and confirm the 7% dim appears; close and confirm it disappears.
6. Open and dismiss folders by Back, outside tap, page navigation and Sidebar close. Repeat to detect stale PopupWindow references or dim state.
7. Open Links with missing/legacy generic icon paths. Confirm site favicon recovery in App Grid, Hybrid Grid and folder items. Confirm custom icons are not replaced and App/PWA icons remain unchanged.
8. Verify floating mini-app windows behave exactly as before.

## Scope boundaries

- No changes to floating mini-app windows, Widget Grid source, Firewall behaviour, RF Radar implementation or standalone Google AI Studio projects.
- RF Radar remains a deferred Sidebar To-Do item until Sidebar is stable.
- No PR or merge to `main`.
