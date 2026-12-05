# Receipt 116 — RF Radar Animation-Scale Compatibility and Knitting Camera Foldable Controls

**Date:** 5 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/rf-radar-camera-minimal-ui-20261205` (**003**)  
**Parent:** `feature/rf-radar-camera-grid-fixes-20261205` (**002**)  
**Base commit:** `af069ad3823f1729487713d967cadd651d00c39b`  
**Final source commit:** `e463c6149be0fed64ca6c73c19e6e6a4b72ec164`

## Scope implemented

### RF Radar
- Replaced the Compose infinite-transition animation with a `LaunchedEffect` loop driven by `withFrameNanos`.
- The sweep angle is derived from monotonic frame-time deltas. It does not use Compose's animation-duration scaling APIs, so Android's Window animation scale, Transition animation scale and Animator duration scale do not suppress the radar sweep.
- The frame loop is scoped to the composable; it is cancelled when the radar plot leaves composition.
- Removed the separate detected-device list, device count, standby label and Wi-Fi/Bluetooth status dashboard.
- Retained the title/back affordance, Wi-Fi and Bluetooth checkboxes, single Start Scan button, radar dots and dot-tap details.
- Kept existing foreground scan behavior, permissions, throttling/cached-result handling and the honest illustrative-only dot positioning unchanged.

### Knitting Camera
- Kept Capture visible and accessible while controls are collapsed.
- Added one expandable Controls section containing Focus, Auto Capture, Torch and the whole-piece/complete-border confirmation checkbox.
- Kept Auto Capture disabled until analysis is available, whole-piece confirmation is checked and manual capture is not in progress. Stop Auto remains available while Auto Capture is active.
- Removed the separate status-pill dashboard. Existing advisor/Auto Capture messages are only visible when Controls is expanded.
- Did not change CameraX binding, capture, focus, torch, analysis, Auto Capture condition logic, temporary session files or Save/Discard/Keep working behavior.

### Regression coverage
- Added `RfRadarSweepMathTest` for zero angle, half-turn, full-cycle wrap and negative elapsed time clamping.

## Validation

- GitHub Actions run #975: https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47502282219
- Run ID: `47502282219`; tested source commit: `e463c6149be0fed64ca6c73c19e6e6a4b72ec164`.
- Workflow passed launcher, Firewall and app unit-test tasks, debug APK assembly and both artifact uploads.
- Uploaded JUnit reports: **616 tests, 0 failures, 0 errors, 0 skipped** across 86 XML report files.
- Unit-test report artifact ID: `15925118203`.
- Debug APK artifact ID: `15925755843`; extracted APK size: **59,931,522 bytes**.
- APK SHA-256: `8b4e0bb311016aea08582bda5b536f4c826ad8244aa39dc5f28d54fcb70c5ef8`.
- APK ZIP integrity check passed; verified `AndroidManifest.xml`, 34 DEX files and 20 native libraries. APK signature was not independently checked.
- Physical-device QA: pending. In particular, the sweep must be checked with all three Android Developer Options animation scales set to Animation off.
- No claim is made that real camera hardware or radio scanning has been verified by unit tests.

## Scope boundaries

- No changes to global Android animation settings.
- No changes to Wi-Fi/Bluetooth scan services, permissions or lifecycle.
- No changes to CameraX capture engine or Auto Capture decision thresholds.
- No changes to Hybrid Grid, Add Element, Sidebar, Firewall or launcher behavior.
- No task-list edits and no merge to `main`.
