* 2026-12-29
* Branch 043 — handle long-press fallback, Dictionary PROCESS_TEXT label, Force Stop whitelist backup/restore, and Sidebar dismissal diagnostics.
* Touched: `TriggerHandleView.kt`, `AndroidManifest.xml`, `BackupHelper.kt`, `BackupHelperValidationTest.kt`, `SidebarElementLaunchActivity.kt`, `HybridGridPageView.kt`, `SidebarWindowCoordinator.kt`, Branch 043 README and implementation plan.
* Force Stop backup: added export/import of only global and per-handle Force Stop whitelist keys; validation rejects unknown keys and malformed package names. Restore is optional for backward compatibility and syncs restored keys through OverlaySyncManager.
* Handle: added a main-thread delayed fallback using Android long-press timeout; movement beyond touch slop, ACTION_UP and ACTION_CANCEL cancel it. Existing GestureDetector and gestureHandled guard remain.
* Dictionary: renamed existing PROCESS_TEXT action from Meaning to Dictionary; compact popup remains MeaningSelectionActivity.
* Sidebar: close exceptions aligned between launch activity and HybridGrid. Added launch route/result, close requested, broadcast sent/skipped and window detached logs.
* Verification: source-level readback performed; CI not yet checked. Device QA not performed.
* Risks/notes: PROCESS_TEXT discovery is host-app dependent; APK build cannot guarantee menu exposure. Handler fallback must be checked for accidental dispatch under real touch cancellation and gesture timing.
* Next: inspect CI results, correct compile/test issues, then device QA.
