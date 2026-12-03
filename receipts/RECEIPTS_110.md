# Receipt 110 — Knitting Photo Recorder Initial Implementation

**Date:** 2026-12-04  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/knitting-photo-recorder-20261204  
**Base:** de772889aa471053da54356c15a23e445c24c020 (RF Radar feature branch)  
**Implementation code commit:** 2905ec0e85b0d23cc8a18b3fa40e14c325ca06ac  
**Blueprint update commit:** 87fde13acb1d6b3c383607b9af11207a13d000e8

## Approved scope

- Implement a dedicated knitting photo capture tool in Vian World.
- Keep Camera Measure, Ghost Camera and audio Recordings separate and unchanged.
- Provide manual focus, tap-to-focus, preview advice, a whole-piece framing guide and handheld condition-driven Auto Capture.
- Keep photos temporary inside the active session; before exit, offer Save to device or Discard.
- No permanent in-app Photo Records library and no inclusion in Vian World ZIP backup.

## Repository audit and placement

- Rechecked the GitHub repository and the current RF Radar branch before editing.
- Existing CameraX dependencies are 1.3.4; the repository already has camera permission declarations and Preview/ImageCapture examples.
- Added the feature launch at **Add Element → Special items → Knitting Camera**. This launches the tool; it does not add a persistent Sidebar element.
- Registered the dedicated Activity in the manifest. No changes were made to CameraMeasureActivity, GhostCameraActivity or RecordingsActivity.

## Implementation

- Added KnittingCameraActivity.kt with rear-camera CameraX Preview and quality-oriented JPEG ImageCapture.
- Added a low-resolution 640×480 ImageAnalysis stream with STRATEGY_KEEP_ONLY_LATEST. If Preview + ImageCapture + ImageAnalysis cannot bind together, the Activity falls back to Preview + ImageCapture and keeps manual capture available.
- Added centre autofocus and tap-to-focus using CameraX FocusMeteringAction. Focus status reflects the asynchronous CameraX result; a failed/uncertain result never blocks manual capture.
- Added advisory preview checks based on sampled Y-plane luminance/clipped-pixel fraction and Laplacian-variance detail estimate. These are heuristics, not proof of sharpness or glare-free detail.
- Added gyroscope / linear-acceleration stability estimates where the device exposes those sensors. Gravity-only sensor data is not presented as a reliable motion measurement.
- Added a minimalist grey preview UI and a circular composition guide. The guide is not a calibrated 20-inch physical scale or an automatic workpiece boundary detector. The user explicitly confirms that the full piece and decorative border are visible.
- Added a 4.5-second condition-driven Auto Capture session. It does not use fixed intervals or continuous burst. It checks user framing confirmation, recent successful focus, preview detail, exposure and motion stability; it captures at most three successful photos and rearms only after conditions leave and return to the acceptable state. Manual Focus and Capture remain available during Auto Capture.
- Captures are held in a temporary app cache session. On exit with photos, the user can Save to device, Discard, or Keep working. Selected original JPEGs are copied to Pictures/Knitting Camera using MediaStore on Android 10+ or the public Pictures directory with runtime write permission on Android 8/9. After successful save or discard, the temporary session is deleted. No persistent photo library or app backup entry is created.
- Session paths and selected photos survive Activity recreation; Auto Capture stops when the camera leaves the foreground. Abandoned cache sessions older than 12 hours are cleaned on a later camera launch.
- Added privacy-safe Log Keeper events without image content or image paths.

## Files changed

- app/src/main/java/com/example/feature/system_hub/KnittingCameraActivity.kt (new)
- app/src/main/java/com/example/feature/settings/AddElementActivity.kt
- app/src/main/AndroidManifest.xml
- app/src/test/java/com/example/feature/system_hub/KnittingAutoCaptureGateTest.kt (new)
- blueprint/BLUEPRINT.md

## Tests and validation

- Added unit tests for one-shot condition gating, rearming only after an unacceptable-to-acceptable transition, three-success maximum, and failed-capture quota handling.
- GitHub Actions run #845 was pending at the time this receipt was first written. Build/test success is not claimed until the final branch-head run completes.
- No local Gradle build was available in this environment.
- No physical Redmi A5 test or Camera2 capability audit was performed. Exact AF capability, focus distance, output sizes and three-use-case support remain unverified on the handset.

## Explicit limitations / deferred work

- Automatic knitted-outline segmentation, directional edge-clipping detection and border-shape classification are not implemented. The user confirms full-piece framing manually.
- Rough physical width/height/diameter measurement is not implemented. The circular guide must not be used as a calibrated scale.
- Sharpness, exposure and motion thresholds are initial heuristics and require real-device tuning.
- Auto Capture cannot guarantee that a photo is sharp, correctly exposed, glare-free or fully framed. Manual capture remains available.
- Unsaved temporary photos can be lost if Android kills the process or the app crashes before the user saves them; this is an accepted consequence of the no-persistent-library decision.

## On-device QA required

1. Launch from Add Element → Special items → Knitting Camera and verify Back returns correctly.
2. Deny camera permission, regrant it, and verify preview starts.
3. Check preview + capture + analysis on Redmi A5; confirm fallback behaviour if the three-use-case combination fails.
4. Focus centre and tap different stitch/detail regions; compare focus status with actual full-resolution sharpness.
5. Check fine yarn, lace holes, raised stitches and contrasting borders in daylight and indoor lighting.
6. Verify torch behaviour and glare advice.
7. Verify sensor stability status; confirm Auto Capture waits while moving and captures only at qualifying moments.
8. Confirm Auto Capture never exceeds three successful automatic captures and does not repeat while conditions remain continuously ready.
9. Confirm manual Focus and Capture remain usable during Auto Capture.
10. Exit with photos and test Save to device, Discard and Keep working. Verify saved originals appear in Pictures/Knitting Camera and that temporary files are removed after save/discard.
11. Rotate/recreate the Activity and verify the active session review remains available.
12. Leave the Activity during Auto Capture and verify the automatic session stops.

**No merge to main.** Physical-device QA and final CI verification remain gates.
