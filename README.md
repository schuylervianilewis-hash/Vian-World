# Vian World — Branch 036

**Branch number:** `036`  
**Branch role:** Sidebar fast-grid rendering and privacy-safe device diagnostics.  
**Based on:** Branch 035, `c405ece8a3ee2defeedf10419c6a2cd7e1571f48`  
**Default branch:** `main` (`000`)

See [Branch 036 plan](docs/implementation/BRANCH_036_PLAN.md) for scope, privacy boundaries, validation gates and receipts.

## Scope

- Measure Sidebar grid attach, render-ready and first-frame timings without recording element names, package names, folder names or provider labels.
- Capture memory snapshots around grid attach, render-ready and page unselection using the existing asynchronous Log Keeper writer.
- Record widget-host acquire/release events and memory-trim callbacks.
- Defer folder-child icon decoding while the parent grid is being displayed; use only already memory-cached icons for folder previews.
- Load folder child icons through the existing binding path when the folder popup is opened.
- Preserve the icons-only grid and existing folder popup interaction.
- Do not change widget provider scheduling or promise to stop provider-owned background work.

## Privacy

Diagnostics record event names, elapsed durations, aggregate counts and memory measurements only. They do not record passwords, PINs, phone numbers, contact data, typed text, message contents, notification contents, package names, folder names or widget-provider labels.

## Status

Implementation pushed. GitHub Actions validation and APK artifact are pending. Device QA is required on the Redmi A5 (3 GB RAM / Unisoc). No memory-shedding policy or unrelated feature changes are included.
