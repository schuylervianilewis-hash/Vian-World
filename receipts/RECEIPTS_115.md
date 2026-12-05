# Receipt 115 — Hybrid Grid, Add Element, RF Radar and Knitting Camera Corrections

**Date:** 5 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/rf-radar-camera-grid-fixes-20261205` (**002**)  
**Parent:** `feature/speed-brightness-reader-settings-backup-20261205` (**001**)  
**Base commit:** `3ec56c04356967da235e972848b1312d79c6ee52`  
**Final source commit tested:** `a3f5294e8656e17f60ad055da3401275d1238078`

## Scope implemented

### Hybrid Grid placement
- Reused the same isolated/alternate/legacy column-preference key migration and default width as `HybridGridPageView.getGridColsPrefKey()`. The previous fast-add lookup skipped the alternate handle key and could fall back to four columns while the renderer used three.
- Bounded placement to the resolved grid width; placements wrap to later rows and return failure rather than silently overlapping or falling outside the grid.
- Reflowed previously persisted out-of-bounds or overlapping items when Hybrid Grid loads. Existing IDs and item order are preserved.
- Added a visible failure message in Add Element when placement fails; the UI no longer displays an "Added" success toast for an unsuccessful write.

### Add Element flow
- Android-action picker selections now return their selected ID to `AddElementActivity`.
- `AddElementActivity` owns the placement transaction and stays open for multi-add, matching the existing Privacy & Security result path used by RF Radar.
- RF Radar and Knitting Camera use the same Add Element coordinator instead of different placement ownership paths.

### RF Radar
- Rebuilt the display as a native Compose Canvas UI, not a bitmap/image: black background, glowing green rings/grid, animated sweep, selectable scan results and compact controls/status.
- Preserved actual foreground Wi-Fi and Bluetooth LE scanning.
- Device dots remain illustrative RSSI-based positions only. They do not indicate real bearing, distance or triangulation; Android is not being represented as a general-purpose full-spectrum RF analyser.

### Knitting Camera
- Removed redundant explanatory text and padding.
- Made Capture, Focus, Auto Capture and Torch dedicated visible controls in two compact rows.
- Deferred preview binding until the PreviewView has been posted into the view hierarchy and guarded against duplicate/in-flight CameraX binding.
- Kept focus failure non-blocking for manual capture.
- Added Activity pause/destruction diagnostics to distinguish user navigation, configuration changes and unexpected closure in a future device log.
- Preserved the existing whole-piece confirmation, condition-driven Auto Capture gate and Save/Discard review flow.

## Validation

<badge color="success">CI passed</badge>

- GitHub Actions run #969: https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47449990445
- Run ID: `47449990445`
- Tested commit: `a3f5294e8656e17f60ad055da3401275d1238078`
- Workflow: `Build Vian World Android`
- Unit-test step: passed for launcher, Firewall and app tasks.
- Uploaded XML report totals: **612 tests, 0 failures, 0 errors, 0 skipped** across 84 app suites and 1 launcher suite. The Firewall test task also completed successfully; its XML reports were not present in the uploaded report ZIP.
- Debug APK assembly: passed.
- APK artifact: `vian-world-debug`, artifact ID `15902423475`.
- Unit-test report artifact: `vian-world-unit-test-reports`, artifact ID `15902616674`.
- Extracted APK: 59,939,178 bytes; SHA-256 `0fdf711c13631fd0a24d420a6e301e4a2cc1a6a4e7a7b6e593edc8c0eec81d00`.
- APK ZIP integrity check: passed (`unzip -t` reported no errors).

## Not yet verified on a physical device

- Three-column Hybrid Grid: add several items and confirm all remain in bounds, with old fourth-column entries reflowed and no duplicates.
- Multi-add: add multiple Android actions including Knitting Camera; confirm Add Element remains open and each item is persisted once.
- RF Radar: confirm the native sweep animation, Wi-Fi/BLE scan results, permission-denied and scan-throttled states on the target handset.
- Knitting Camera: verify preview actually streams, manual JPEG capture/review works, Focus and Torch respond, Auto Capture respects the framing and condition gates, and the Activity does not unexpectedly close.
- CI cannot verify camera hardware, autofocus, preview rendering or real scan availability.

## Repository and project hygiene
- Branch **002** created from branch **001**. Branch README records its number and purpose.
- Main README branch directory lists **000 main**, **001 parent development branch**, and **002 current corrective branch**. Older branches were not renumbered or modified.
- No PR or merge was created. Main app source was not merged into `main`; only the main README branch directory was updated.
- No task list was edited.
- Blueprint updated with implementation and validation status.
