# RECEIPTS_141 — Branch 040 Fossify Fork Warning Fix

**Date:** 28 December 2026  
**Branch:** `feature/040-fossify-fork-warning-fix-20261228`  
**Base:** Branch 039, `e54a3f2e516685f7468397362ae5692078d6871b`

## User-approved scope

Fix the recurring Fossify Commons modded-app warning that appears in Vian World launcher activities and opens Fossify Launcher's Google Play listing when OK is tapped. Keep the change minimal and preserve the app's actual package identity.

## Root cause evidence

- Vian World's launcher `SimpleActivity` extends `org.fossify.commons.activities.BaseSimpleActivity`.
- Launcher dependency is pinned to Fossify Commons 6.1.6.
- In that exact tagged source, `BaseSimpleActivity.onCreate()` checks `packageName.startsWith("org.fossify.", true)`.
- When the check fails and its random/app-run-count condition matches, it calls `showModdedAppWarning()`.
- The warning's OK action opens `DEVELOPER_PLAY_STORE_URL`.
- Fossify Launcher's upstream build configuration sets `APP_ID=org.fossify.home`.

## Change

In the existing Vian World `SimpleActivity`:
- Temporarily return the verified upstream launcher package ID only during the `BaseSimpleActivity.onCreate()` call.
- Restore normal package-name delegation in a `finally` block.
- Do not change Vian World's installed package identity or patch the shared dependency.

## Files changed

- `launcher/src/main/kotlin/shura/home/activities/SimpleActivity.kt`
- `README.md`
- `docs/implementation/BRANCH_040_PLAN.md`
- `receipts/RECEIPTS_141.md`

## Validation status

- Source and dependency root cause: verified by repository inspection.
- Compile, unit tests and APK assembly: pending GitHub Actions.
- Runtime warning suppression and package-identity regression QA: pending installation/device test.
- No claim of successful runtime verification until device QA is complete.

## Scope guard

No manifest, Gradle dependency, applicationId, package namespace, signing, component alias, UI or other launcher behavior changes.
