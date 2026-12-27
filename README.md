# Vian World — Branch 042

**Branch number:** `042`  
**Branch role:** Replace the failing APK manifest parser in Branch 041's identity gate with Android Build Tools `aapt dump badging`.  
**Based on:** Branch 041, `e23f351a12a4fb28dc4dd9bb2fcc2aae4c0e8bff`  
**Default branch:** `main` (`000`)

See [Branch 041 plan](docs/implementation/BRANCH_041_PLAN.md) and [Receipt 142](receipts/RECEIPTS_142.md).

## Scope

- Keep the successful test and APK assembly sequence unchanged.
- Keep the expected application ID check: `shura.el.viabhronicat`.
- Use `aapt dump badging` against the compiled APK binary manifest.
- Upload only when identity verification passes.

## Boundaries

No application source, Gradle modules, dependencies, signing, UI, feature behavior or APK contents changed. This branch only changes CI verification tooling and documentation.

## Validation

GitHub Actions must pass all tests, APK assembly, identity verification and artifact upload. Device QA remains required.
