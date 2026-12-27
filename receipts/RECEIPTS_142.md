# RECEIPTS_142 — Branch 041 Integrated APK Pipeline Repair

**Date:** 28 December 2026  
**Branch:** `feature/041-integrated-apk-pipeline-repair-20261228`  
**Base:** Branch 040, `6f626742d3042a46cce8892b1cb1c583df1904f6`

## User-approved work

Correct the wrong/small APK issue and restore a reliable build of the integrated Vian World application, with minimal changes.

## Source of truth and diagnosis

Inspected GitHub Branch 040 and recent Actions runs.

- Integrated Gradle settings include `:app`, `:launcher`, and `:firewall`.
- Integrated app ID is `shura.el.viabhronicat`.
- The 13–14 MB artifact came from the separate `main` build, not the integrated app branch.
- Branch 040 workflow run `52172894318` had passing Launcher and Firewall unit tests, but Reader compilation failed. APK assembly then failed too, so there was no integrated APK artifact.
- Compiler diagnostics named missing `LogKeeper` imports in `BlueLightFilterManager.kt` and undeclared `startedAt` in `ScreenRecordService.kt`.

## Changes made

1. Added the existing `com.example.core.LogKeeper` import in `BlueLightFilterManager.kt`.
2. Added elapsed-realtime start capture at the beginning of `ScreenRecordService.startRecording()` to satisfy the existing failure-duration logging.
3. Added an APK identity verification step to the integrated workflow. It checks manifest application ID equals `shura.el.viabhronicat`; only then is the APK uploaded as `vian-world-debug`. It also prints file size and SHA-256.

## Files changed

- `app/src/main/java/com/example/feature/system_hub/BlueLightFilterManager.kt`
- `app/src/main/java/com/example/service/ScreenRecordService.kt`
- `.github/workflows/build-debug-apk.yml`
- `README.md`
- `docs/implementation/BRANCH_041_PLAN.md`
- `receipts/RECEIPTS_142.md`

## Validation status

Source corrections and workflow guard are committed; GitHub Actions result pending. No APK size, build success or runtime behavior is claimed until CI completes. Device QA remains required.

## Scope guard

No edits to main's separate project, Gradle module structure, application identity, dependency versions, signing, UI or feature behavior.


## Branch 042 follow-up

The Branch 041 run `52178354971` showed all Launcher, Firewall and Reader unit tests passing and APK assembly passing. Only the newly introduced `apkanalyzer` identity-verification step failed with `org.xml.sax.SAXParseException` about an entity reference. Branch 042 replaces that command with `aapt dump badging` from Android Build Tools; it leaves source and APK assembly unchanged. This follow-up's CI result is pending.
