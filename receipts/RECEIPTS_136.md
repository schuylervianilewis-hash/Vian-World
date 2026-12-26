# RECEIPTS_136 — Branch 036 Sidebar fast grid diagnostics

**Date:** 27 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/036-sidebar-fast-grid-diagnostics-20261227`  
**Base:** Branch 035, `c405ece8a3ee2defeedf10419c6a2cd7e1571f48`

## User goal

Improve the Sidebar Home Grid opening experience on the Redmi A5 / 3 GB RAM / Unisoc device and extend Log Keeper so the user can provide useful phone-side diagnostics without ADB. The normal grid is icons-only. Folders also contain icons. User explicitly prohibited collection of passwords, personal details and phone numbers.

## Changes pushed

- Added privacy-safe SidebarPerf events for grid view creation/attach, render start/ready, first frame, page unselection, widget-host acquire/release, folder popup request/show/dismiss and memory-trim callback.
- Added asynchronous Log Keeper memory snapshots around grid attach, render-ready and page unselection.
- Events contain elapsed durations, aggregate counts and state only; no element identifiers, package names, labels, folder names, widget provider labels, phone numbers, credentials, typed content, contacts, messages, notifications or network payloads.
- Folder preview now consults only the existing in-memory Sidebar icon cache. It no longer triggers disk icon lookup or background loading for missing child icons while the parent grid opens.
- Folder popup retains the existing icon binding path; child icons load when the folder is opened.
- Existing selected-page widget-host acquire/release behaviour is retained and instrumented. No claim is made that stopping the host stops provider-owned background work.

## Scope preserved

- No labels added to the normal grid.
- No folder editing, layout, click, long-press or icon artwork changes intended.
- No memory-shedding policy, VPN/Firewall changes, Reader changes or unrelated refactor.
- No forced icon quality reduction.

## Validation status

- GitHub Actions unit tests: pending.
- Debug APK assembly/artifact: pending.
- Device QA on Redmi A5: pending.
- No local Gradle build was possible in the current execution environment because GitHub network access from the local container was unavailable. CI is the validation path.
- No claim of measured speed or RAM improvement is made yet.

## Risks / follow-up

- The first-frame event is a posted view/layout proxy, not a hardware presentation timestamp.
- Folder tile miniature previews may show fewer child icons until those icons have already entered the memory cache. Opening the folder loads its child icons through the existing path.
- Android and widget providers control provider-owned background activity; the app only controls its own AppWidgetHost listening and rendered views.
