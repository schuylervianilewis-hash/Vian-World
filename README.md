# Vian World — Branch 035

**Branch number:** `035`
**Branch role:** Log Keeper diagnostic capture and compact viewer.
**Based on:** Branch 034, `6764f0afb5cd1d6b181f8a3b5caade9dda1aea41`
**Default branch:** `main` (`000`)

See [Branch 035 plan](docs/implementation/BRANCH_035_PLAN.md) for scope, decisions, validation gates and receipts.

## Scope

- Bounded asynchronous diagnostic logging with a synchronous best-effort crash path.
- Process lifecycle, memory-pressure, heap/PSS and restart-observation diagnostics.
- Explicit log export rather than per-entry external-storage mirroring.
- Compact high-contrast Log Keeper cards, time-range filters and subsystem filters.
- Preserve Diagnostic, Crash Reports and Running collections.

## Status

Implementation pushed. GitHub Actions run `51947660517` is pending; APK assembly, unit-test results and device QA are not yet verified. This branch does not implement memory shedding or alter Sidebar, Reader or Firewall behaviour. Android may terminate a process without a final callback; restart observations must not be presented as confirmed LMK kills.
