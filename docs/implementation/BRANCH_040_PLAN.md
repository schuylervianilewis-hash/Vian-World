# Branch 040 — Fossify Fork Warning Fix

**Branch number:** `040`  
**Branch:** `feature/040-fossify-fork-warning-fix-20261228`  
**Based on:** Branch 039, `e54a3f2e516685f7468397362ae5692078d6871b`  
**Scope:** Remove Fossify Commons' false-positive modded-app warning from Vian World Launcher activities.

## Confirmed root cause

The launcher module inherits `org.fossify.commons.activities.BaseSimpleActivity` through `shura.home.activities.SimpleActivity`. The pinned dependency is Fossify Commons `6.1.6`.

In `BaseSimpleActivity.onCreate()`, after normal Activity initialization, Commons checks:

```kotlin
if (!packageName.startsWith("org.fossify.", true)) {
    if ((0..50).random() == 10 || baseConfig.appRunCount % 100 == 0) {
        showModdedAppWarning()
    }
}
```

The warning's OK action opens the Fossify developer Play Store listing. Vian World's real host package is intentionally not in the Fossify namespace, so the upstream check misidentifies this legitimate fork.

The upstream Fossify Launcher package ID was verified from its current build configuration: `APP_ID=org.fossify.home`.

## Minimal implementation

Override `getPackageName()` in the existing `SimpleActivity`, but return `org.fossify.home` only while calling `BaseSimpleActivity.onCreate()`. A `try/finally` resets the temporary flag even if superclass initialization throws.

Outside that narrow superclass initialization call, `getPackageName()` delegates to Android and returns Vian World's actual package ID.

## Explicit non-changes

- Do not change Vian World's applicationId, namespace, manifest package identity, signing, authorities or exported components.
- Do not patch, fork or replace Fossify Commons.
- Do not remove Fossify attribution, repository links or About-page notices.
- Do not alter app-run counters or suppress unrelated dialogs.
- No launcher UI, settings, icon, backup, lifecycle or process changes.

## Validation gates

1. GitHub Actions must compile all modules and pass existing unit suites.
2. Inspect merged manifest/APK metadata to confirm Vian World's real package ID remains unchanged.
3. Install and launch Vian World; repeatedly open launcher activities and cross the app-run-count boundary if practical. The random/milestone warning must not appear.
4. Confirm package-sensitive behavior still uses Vian World's real identity: app lock, icon aliases, package manager lookups, launcher shortcuts, app info and update/install flows.
5. Confirm no unrelated Fossify warning/action behavior was modified.
6. Device QA is required; CI alone cannot prove runtime dialog absence.

## Known inherited CI issue at branch start

Branch 039's workflow run `52163829985` failed because a Reader test compilation reported an unresolved `LogKeeper` reference. Launcher and Firewall unit suites succeeded. This is outside Branch 040's narrow scope and is not silently folded into this fix; CI result must be interpreted with that known baseline failure.
