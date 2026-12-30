# Vian World — Branch 045

**Branch number:** `045`  
**Branch:** `feature/045-sidebar-launch-dismissal-and-open-performance-20261231`  
**Base:** Branch 044, `1a9d4ac42fe7f361c79971d0cfab3b08e0bd09e2`  
**Default branch:** `main` (`000`)

## Scope

Unify action-aware launch dismissal across direct grid, folder children and locked launches; reduce repeated Sidebar opening work with bounded cache reuse, deferred folder previews and end-to-end open-phase diagnostics.

## Boundaries

No new service, permission, polling loop, third-party telemetry, permanent Sidebar view retention or Firewall/VPN/HandleService lifecycle changes. Keep only a bounded process-local icon cache; do not retain Views, WebViews, AppWidgetHostViews, page trees or Heavy-process connections.

## Validation

Run app, Launcher and Firewall unit tests plus integrated APK build/identity checks. Device QA must verify direct/folder/locked launch dismissal, keep-open toggles, repeated cold/warm Sidebar opens, icon readiness and low-memory cache eviction. No physical-device latency improvement is claimed until measured.
