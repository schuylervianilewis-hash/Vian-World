# Vian World — Branch 045

**Branch number:** `045`  
**Branch:** `feature/045-sidebar-launch-dismissal-and-open-performance-20261231`  
**Base:** Branch 044, `1a9d4ac42fe7f361c79971d0cfab3b08e0bd09e2`  
**Default branch:** `main` (`000`)

## Scope

Unify action-aware dismissal across Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer, folder children and locked/authenticated launches; reduce repeat-open work with a bounded process-local icon cache, cache-only folder previews and end-to-end open-phase diagnostics.

## Boundaries

No new service, permission, polling loop, third-party telemetry, permanent Sidebar view retention or Firewall/VPN/HandleService lifecycle changes. Keep only a bounded process-local icon cache; do not retain Views, WebViews, AppWidgetHostViews, page trees or Heavy-process connections.

## Validation

Run app, Launcher and Firewall unit tests plus integrated APK build/identity checks. Device QA must verify external App/Link/PWA/Intent/Settings launches from Hybrid Grid, Apps Page, Widgets Grid and folder popups, locked and unlocked; confirm toggles/mini-apps keep Sidebar open; compare repeated cold/warm opens, icon readiness and low-memory cache eviction. No physical-device latency improvement is claimed until measured.


## Full App Backup validator follow-up (2026-12-31)

Corrected the current Force Stop whitelist package-name validator and added positive/negative regression tests. This prevents valid Android package names from incorrectly failing Sidebar module export. The fix does not change restore semantics or the separate PWA backup warnings. CI run #2032 is pending; device backup verification is still required before calling this issue closed.
