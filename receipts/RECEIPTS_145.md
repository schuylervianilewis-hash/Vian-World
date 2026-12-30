* 2026-12-31
* Branch 045 — Unified action-aware Sidebar launch dismissal and repeat-open performance work.
* Base: Branch 044, `1a9d4ac42fe7f361c79971d0cfab3b08e0bd09e2`.
* Changed: `SidebarLaunchDisposition.kt`, `SidebarLaunchDispositionTest.kt`, `ElementActionDispatcher.kt`, `HybridGridPageView.kt`, `AppsPageView.kt`, `WidgetsGridPageView.kt`, `ElementViewRenderer.kt`, `SidebarElementLaunchActivity.kt`, `SidebarAppsManager.kt`, `SidebarManager.kt`, `SidebarWindowCoordinator.kt`, and `SidebarWindow.kt`.
* Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer, folder-child and locked/authenticated routes now share one action-aware close policy and ElementActionDispatcher success result. SystemAction keeps open only for explicit toggles/mini-app controls; navigation, one-shot tools and unknown actions default to close. Accessibility Settings fallbacks now report successful launches correctly. Folder popup dismissal is independent from main Sidebar closure.
* Parent-grid folder previews are cache-only; missing child icons load on folder open. A bounded 1 MB process-local icon LRU survives Sidebar view teardown; per-view lists, listeners, views and Heavy connections remain disposable. Memory trim and icon-update invalidation still evict the cache.
* Added open-phase diagnostics for container resolution, main-thread queue wait, Sidebar view construction, window attachment, grid render and the posted first-layout proxy.
* Validation pending CI and physical-device QA. No local Android build or device profiling was available during implementation.
* No new services, permissions, polling loops, permanent UI retention or Firewall/VPN/HandleService lifecycle changes.
* Follow-up: stop the Internet Speed Monitor's one-second screen-off repost and audit ElementRuntimeResolver memory-trim ownership separately.
