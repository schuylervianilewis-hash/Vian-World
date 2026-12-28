# Branch 041 — Integrated APK Pipeline Repair

**Branch:** `feature/041-integrated-apk-pipeline-repair-20261228`  
**Branch number:** `041`  
**Base:** Branch 040, `6f626742d3042a46cce8892b1cb1c583df1904f6`

## Problem

A 13–14 MB APK was downloaded instead of the normal integrated Vian World APK (previous known-good artifacts were approximately 46.8 MB). Inspection established that the small artifact came from a different `main` workflow/project configuration, while the integrated branch's build failed during Kotlin compilation and therefore uploaded no APK.

The 041 branch continues the integrated Vian World project from Branch 040. It does not replace or rewrite the separate project content on `main`.

## Confirmed integrated build identity

- Gradle root project: `Vian World`
- Modules: `:app`, `:launcher`, `:firewall`
- Application ID: `shura.el.viabhronicat`
- APK task: `:app:assembleDebug`
- Artifact: `vian-world-debug`

## Build failure diagnosed from Branch 040 CI

GitHub Actions run `52172894318`:
- Launcher unit tests: passed.
- Firewall unit tests: passed.
- Reader app unit tests: failed at Kotlin compilation.
- APK assembly: failed at the same Kotlin compilation.
- No APK artifact was uploaded.

Exact compiler errors:
1. `BlueLightFilterManager.kt`: missing import for `com.example.core.LogKeeper` at two calls.
2. `ScreenRecordService.kt`: `startedAt` was referenced in the failure timing log but never declared.

## Minimal source fixes

1. Add the missing LogKeeper import to `BlueLightFilterManager.kt`.
2. Capture `SystemClock.elapsedRealtime()` at the start of `startRecording()`, so the existing failure duration log has a valid start timestamp.

No behavior/UI changes intended.

## Pipeline safeguard

After APK assembly, use Android's `apkanalyzer` to inspect the APK manifest and require application ID `shura.el.viabhronicat`. Upload the APK artifact only if that identity check passes. Print file size and SHA-256 in CI logs.

This avoids labelling a different Android project as the integrated Vian World APK. It deliberately does not enforce an arbitrary 44 MB minimum: APK size can legitimately change with dependencies, ABI packaging and optimization.

## Scope exclusions

- Do not change `main` project files or its separate app identity.
- Do not change applicationId, namespace, signing, versioning, dependencies, features, UI, Firewall or Reader behavior.
- Do not alter the three module architecture.
- Do not merge this branch until CI and device QA pass.

## Validation

Pending GitHub Actions:
- Launcher unit tests.
- Firewall unit tests.
- Reader app unit tests.
- APK assembly.
- APK application ID verification.
- Artifact size and SHA-256 capture.

Device QA is still needed after artifact creation.


## Branch 042 follow-up — identity verifier correction

Branch 041's new `apkanalyzer manifest application-id` step failed after APK assembly with an XML SAXParseException (invalid entity reference while parsing manifest text). The build and all three test suites had passed. Branch 042 replaces only this verifier with Android Build Tools `aapt dump badging`, which reads the APK's compiled binary manifest. The successful Branch 038 build/test/assemble/upload sequence is otherwise preserved. CI validation is pending.


## Branch 043 — Handle, Dictionary, Force Stop backup and Sidebar dismissal

Branch 043 adds a Handler-backed long-press fallback to TriggerHandleView, with ViewConfiguration timeout and touch-slop cancellation. GestureDetector remains in place and the shared handled guard prevents duplicate dispatch. The existing PROCESS_TEXT activity is retained and its menu label is changed from "Meaning" to "Dictionary"; its compact popup implementation is unchanged. Launcher BackupHelper now exports and restores only `force_stop_whitelist_current` and `handle_*_force_stop_whitelist` sets from FloatingReaderPrefs, validates keys/package names, syncs restored sets across processes, and leaves current state untouched when older archives omit the field. SidebarElementLaunchActivity now records launch result and close broadcast diagnostics, and only broadcasts close after a handled launch. Its close exceptions are aligned with HybridGrid's existing Folder/PopupWidget/Volume/Display/QuickTile/Internet Pause exceptions. HybridGrid records route and close request; SidebarWindowCoordinator records confirmed detach.

**Important limitation:** the PROCESS_TEXT intent filter was already present and exported in Branch 042. The label change makes the option identifiable as Dictionary but cannot force every third-party app/keyboard to expose PROCESS_TEXT. Device testing is required. Likewise, the long-press fallback is a defensive recognition path, not proof the user's specific touch cancellation is fixed until device QA.

CI and on-device validation are pending.
