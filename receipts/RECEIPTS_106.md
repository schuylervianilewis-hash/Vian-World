# Receipt 121 — Universal Edit Return Navigation

**Date:** 3 December 2026  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/floating-reader-icon-standalone-20261203  
**Baseline:** 1b25186ae434c3b24d03e671c88039937f2ee661

## Scope

Implement the approved universal Edit → Back repair only. Back from an editor must return to the exact screen/task that launched it, for both original Activity entry points and Sidebar overlay entry points.

## Implementation

- Added shared `EditNavigation` routing. If an Activity caller exists, the editor launches directly in that Activity's task after task-steering flags are removed.
- For non-Activity overlay/service callers, launch a transparent `EditReturnActivity` in a dedicated, excluded-from-recents task. It starts the target editor inside that task without `NEW_TASK`, waits for the editor to return, then finishes so Android resumes the previously foreground task.
- Routed Sidebar page editing and App/Hybrid Grid long-press Edit actions through the shared navigator, including Apps Grid, Hybrid Grid, Widgets Grid, App Tracker, PWA, Link and app-icon editors.
- Kept editor save/cancel implementation and floating mini-app window behaviour unchanged.
- Added zero-PII LogKeeper diagnostics for caller-task versus isolated-return-task routing and return completion.
- Added unit tests for task-flag normalization.

## Verification

- Initial CI run #812 on implementation commit `52beccb` failed at `ElementSystemTest.testSidebarEditNavigatorRoutesCorrectly`. The downloaded XML report identified a null-base `ContextWrapper` unwrapping NPE in `EditNavigation.findActivity`. Follow-up commits `eec07de` and `a96bb94` made diagnostics context-independent and added a null-base guard.
- Final CI run #814 passed on source commit `a96bb943d0270f4ae393475bafb6eb518487aa46`: [GitHub Actions run #814](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47061372753).
- Unit-test reports: **582 tests, 0 failures, 0 errors, 0 skipped**. The report artifact includes passing `ElementSystemTest` (4 tests) and `EditNavigationTest` (2 tests).
- Android debug APK assembly and artifact upload both succeeded. Artifact: [vian-world-debug](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47061372753/artifacts/15696284802), 52,670,694 bytes. Test reports: [vian-world-unit-test-reports](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47061372753/artifacts/15696159179).
- Physical-device Back-stack verification: not performed in this session; required before declaring the behaviour fully verified.

## Device QA

1. From an ordinary original-app Activity screen, open each applicable editor and press system Back. Confirm the exact caller screen returns.
2. From Sidebar over a third-party app, open Apps Grid Edit and press system Back. Confirm the third-party app returns, not the launcher.
3. Repeat from Sidebar Hybrid Grid and Widgets Grid.
4. Repeat Edit from App Tracker, PWA, Link and app-icon context menus, including folder-contained elements.
5. Verify Save and Cancel retain their existing semantics.
6. Verify repeated editor launches do not leave an extra blank task or a visible recents entry.
7. Confirm floating mini-app windows remain unchanged.

## Scope boundaries

- No changes to Link favicon behaviour, Apps Grid persistence, Add Element multi-add behaviour, Heavy-process warm reuse or cold-load performance; these remain for the combined device check.
- No changes to Firewall or separate Google AI Studio projects.
- No PR or merge to `main`.
