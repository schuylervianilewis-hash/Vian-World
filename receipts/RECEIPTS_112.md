# Receipt 112 — KSP Plugin Marker Resolution

**Date:** 2026-12-04  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/knitting-photo-recorder-20261204  
**Base:** 0127b04182e5c237a7d58adefcf68c9e7960ef91  
**Configuration commit:** 8324c9cafcbabbee1341efa1c4f3750eb5116ac2

## Diagnosis

- CI run #890 (ID 47386826369) failed during Gradle configuration, before any unit tests started.
- Gradle could not resolve the KSP plugin marker `com.google.devtools.ksp:com.google.devtools.ksp.gradle.plugin:2.3.12` from Google, Maven Central, or the Gradle Plugin Portal.
- This was not a Reader test failure. No test results were produced, and APK assembly/upload were skipped.
- The root build already declared KSP's implementation artifact on the buildscript classpath, but the version-catalog plugin alias still requested the separate plugin marker. That classpath declaration did not redirect plugin DSL resolution.

## Correction

- Added a narrow `pluginManagement.resolutionStrategy.eachPlugin` rule in `settings.gradle.kts`.
- Requests for plugin ID `com.google.devtools.ksp` now resolve directly to `com.google.devtools.ksp:symbol-processing-gradle-plugin:<requested version>`.
- Kept the existing KSP version (2.3.12), repository list, app/launcher plugin declarations, and all application code unchanged.
- No dependency version bump, refactor, or feature change.

## Files changed

- `settings.gradle.kts`

## Validation

- Re-fetched `settings.gradle.kts` from the branch and verified the exact resolution strategy.
- Branch head verified at configuration commit `8324c9cafcbabbee1341efa1c4f3750eb5116ac2`.
- CI for this commit is the required next verification. The change has not yet been proven by a successful Gradle configuration or build.
- Reader persistence test correction from Receipt 111 remains unverified until the unit-test task actually runs.
- No local Gradle execution or physical-device QA performed.

## Remaining verification

- Confirm KSP implementation artifact resolves through Maven Central.
- Confirm all launcher, Firewall, and app unit tests execute and pass.
- Confirm debug APK assembly and artifact upload.
- If resolution still fails, inspect Gradle `--info` output and repository response details before changing versions or repositories.
