# Vian World — Branch 034

**Branch number:** `034`  
**Branch role:** Permanent Sidebar element lock and persistent Launcher system-icon cache (in progress)  
**Based on:** Branch 033, `3f52594ce621e296c5245ee2832c8c1637fba651`  
**Default branch:** `main` (`000`)

See [Branch 034 plan](docs/implementation/BRANCH_034_PLAN.md) for scope, decisions, validation gates and receipts.

## Scope

- Permanent, per-element Sidebar lock/unlock integrated with the existing Launcher lock database.
- Fresh authentication on every locked-element launch and explicit Unlock.
- Lock enforcement across execution, gestures, folders, cross-process surfaces and all editor mutation paths.
- Persistent, bounded disk cache for raw Launcher system icons, shared by app drawer and home-screen grid.
- Custom icon overrides remain separate and take precedence; lock/archive badges are applied at render time.

## Confirmed behaviour

Individual Sidebar element locks remain enforced even if the global App Lock switch is disabled. A locked element's long-press menu exposes only Unlock.

## Status

Branch created from Branch 033. Implementation and validation are pending. Do not merge as complete until the Branch 034 plan's gates pass. Book Tracker and unrelated Reader work are excluded.
