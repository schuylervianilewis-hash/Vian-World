# Vian World — Branch 046

**Branch number:** `046`  
**Branch:** `feature/046-low-memory-main-heavy-runtime-split-20270101`  
**Base:** Branch 045, `990bda6c489dc89b004c825dd1b7dad0d97f2e69`  
**Default branch:** `main` (`000`)

## Scope

Planning and source-audit baseline for low-memory Main/Heavy runtime separation targeting 2 GB Android devices. The plan keeps Main limited to resident handles, one Sidebar Home Grid, Firewall, Internet Speed Monitor, Call Sensor, Reader and floating mini-app shells/folded buttons; non-Reader mini-app content and other heavy UI are to be hosted on-demand in disposable Heavy.

It also covers compact Home Grid element runtime projections, lazy widgets, folder child launch dismissal, folder icon stability, image-free Reader content, and safe lifecycle/trim behaviour.

## Boundaries

This is a documentation-only planning branch. No application source, tests, blueprint, APK or runtime behaviour is changed here. Implementation requires separate user approval. Preserve all existing UI, features, durable layout/configuration data, element-specific tap/toggle semantics, Firewall/VPN, HandleService, Call Sensor, Reader progress and active TTS.

## Validation

The plan requires automated Main/Heavy routing and lifecycle tests plus on-device QA on the Redmi A5 3 GB Android 15 Go, with a 2 GB engineering stress floor. No physical-device performance or memory improvement is claimed by this branch.
