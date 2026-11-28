# Receipt 115 — App Tracker Force-Stop Discovery Replacement

**Date:** 29 November 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/track-a-runtime-repairs-20261129  
**Base commit:** 6aba3a7d0be5a20812ecc29d52cd25d411b1b8d7

## Scope

Replace recent-usage-based candidate discovery with the agreed installed-app stopped-state scan. Preserve both existing entry points, container-specific exclusions, and the user-driven Android App Info sequence.

## Changes

- Enumerate installed applications once through PackageManager.
- Exclude Vian World and the container's force-stop whitelist before evaluating app flags and loading labels.
- Include installed user apps, system apps and launchers when FLAG_STOPPED is not set.
- Exclude packages already marked FLAG_STOPPED and sort candidates by app label and package name.
- Remove the 24-hour UsageEvents window and 28-app cap.
- Remove Usage Access as a prerequisite for candidate discovery and the manual force-stop sequence.
- Update the whitelist editor to enumerate installed apps, including stopped, system and launcher packages.
- Preserve the manual App Info → user taps Force stop → Back → next candidate workflow. The opener per-app stopped-state recheck remains unchanged.
- Add unit tests for stopped-state inclusion, self/whitelist exclusions, system/launcher eligibility and blank package rejection.

## Files changed

- app/src/main/java/com/example/utils/AppTrackerHelper.kt
- app/src/main/java/com/example/feature/sidebar/AppTrackerPageView.kt
- app/src/main/java/com/example/AppTrackerSettingsActivity.kt
- app/src/test/java/com/example/utils/AppTrackerHelperCandidateTest.kt
- blueprint/BLUEPRINT.md

## Verification

- Source replacement checks: no UsageEvents, queryEvents, queryUsageStats or 28-candidate cap remains in the force-stop discovery path.
- Unit tests added; execution and CI build status are pending this commit.
- Device QA remains required for OEM-specific PackageManager visibility and the full sequential Settings handoff.

## Boundaries

- FLAG_STOPPED is a force-stop-state indicator, not proof of a live process or service.
- Usage Access is no longer required for this feature scan; the manifest permission remains because other existing app features may use it.
- No UI redesign, background polling/service, root, Shizuku, shell command, auto-click or automatic Force Stop was added.
- No changes to Firewall, Map, standalone Google AI Studio projects, or unrelated modules.
