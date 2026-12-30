# Branch 045 — Sidebar Launch Dismissal & Open Performance

**Branch number:** `045`  
**Branch:** `feature/045-sidebar-launch-dismissal-and-open-performance-20261231`  
**Base:** Branch 044, `1a9d4ac42fe7f361c79971d0cfab3b08e0bd09e2`  
**Default branch:** `main` (`000`)

## Goal

Make every Sidebar element launch behave consistently across Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer folder/widget popups and locked/authenticated routes. Reduce repeat-open work without retaining the full Sidebar view tree or heavyweight UI.

## Launch disposition

Use one action-aware policy, `SidebarLaunchDisposition`, from Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer, folder-child and locked/authenticated launch surfaces:

- External/full-screen destinations close Sidebar after successful execution: installed apps, Links, PWAs, Intent actions, Settings shortcuts, QuickCall and full-screen SystemAction destinations.
- In-Sidebar interactions and controls remain open: folders, popup widgets, Android widgets, spacers, Quick Tiles, volume/media/display controls, floating mini-app/page-window toggles and floating triggers.
- SystemAction is classified by action semantics. Firewall/VPN/Internet Pause, Auto Scroll, Cursor, dictionary/translation/reader/notes/Pomodoro mini-apps and audio-record toggles keep Sidebar open. Global navigation, Settings, screenshots/scanners, Log Keeper, Force Stop, Recordings, RF Radar, camera utilities and other one-shot/full-screen actions close it; unknown SystemActions default to close.
- Folder popup dismissal is independent of main Sidebar dismissal.
- Failed/unhandled actions do not close Sidebar.

Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer, folder-child and locked/authenticated launches all use the same disposition and ElementActionDispatcher result. Diagnostics record route, handled result, close decision and close request.

## Opening performance

- Keep the Sidebar view hierarchy disposable on close.
- Retain only the existing bounded icon LRU (1 MB maximum) at process scope across Sidebar manager/view recreation. Do not retain Activity, View, WebView, AppWidgetHostView, page or Heavy-process connection objects.
- Parent-grid folder previews are cache-only. Missing child icons are loaded when the folder opens, not while the parent grid is rendering.
- Measure container resolution, main-thread queue wait, Sidebar view construction, overlay attachment, grid render readiness and the posted first-layout proxy. The existing `GRID_FIRST_FRAME` event is explicitly labelled as a posted layout proxy, not a hardware presentation timestamp.

## Explicit exclusions

- No permanent Sidebar view, WebView, widget or Heavy process retention.
- No new service, permission, polling loop or telemetry backend.
- No changes to Firewall/VPN/HandleService survival policy.
- Internet Speed Monitor screen-off timer scheduling and broader memory-trim resource ownership are follow-up resource-hardening work, not part of this branch.
- No claim of improved physical-device latency until repeat cold/warm device measurements are collected.

## Validation

- Unit tests for external destinations, toggles/mini-apps, controls, full-screen SystemActions and unknown SystemActions.
- GitHub Actions must run app, Launcher and Firewall unit suites, assemble the integrated debug APK and verify APK identity.
- Device QA must test App/Link/PWA/Intent/Settings, global navigation and one-shot tool actions from Hybrid Grid, Apps Page, Widgets Grid and ElementViewRenderer folder popups, locked and unlocked; verify toggles keep Sidebar open; compare repeated cold/warm opens and icon readiness; verify low-memory trim evicts the shared cache without breaking reopening.
