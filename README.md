# Vian World — Branch 043

**Branch number:** `043`  
**Branch:** `feature/043-handle-dictionary-backup-dismissal-fixes-20261229`  
**Base:** Branch 042, `6991d768f3ea538b17630c13c005ec1d60f54800`  
**Default branch:** `main` (`000`)

## Scope

- Add a touch-slop-aware long-press fallback for configured edge-handle actions, cancelled on movement, touch-up, or touch-cancel.
- Label the existing Android PROCESS_TEXT compact meaning popup as **Dictionary**; retain its existing PROCESS_TEXT intent filter and compact popup activity.
- Include global and per-handle Force Stop whitelist sets in Launcher backup/restore, validate keys/package names, and preserve legacy backups that omit the new field.
- Align close exceptions between the element launch activity and Hybrid Grid, and add route/request/broadcast/window-detach diagnostics.

## Boundaries

No replacement gesture framework, no Android navigation-bar takeover, no dictionary floating-window substitution, no change to Force Stop execution policy, and no broad Sidebar refactor.

## Validation

CI runs Launcher, Firewall and app unit tests plus integrated APK assembly and identity verification. On-device QA is required for actual Android PROCESS_TEXT menu discovery, handle long-press timing, Force Stop backup round-trip, and all Sidebar launch routes.
