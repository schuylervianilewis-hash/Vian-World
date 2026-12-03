# Receipt 109 — RF Radar and Privacy & Security Add Element Sub-page

**Date:** 2026-12-03  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/rf-radar-privacy-subpage-20261203`  
**Baseline:** `e1bf92e15a75d2b5a96275d441e2fd36fff510a4`

## Approved scope

- Add a Privacy & Security child page under Add Element.
- Preserve the existing Privacy Mode shortcut and its element ID.
- Add a separate RF Radar Scanner screen.
- Add Bluetooth scan permission to World Settings → Permissions.
- Keep Wi-Fi and BLE scanning user-initiated, foreground-only, and bounded.
- Do not implement Knitting Camera or alter Firewall/overlay policy.

## Implementation

- Replaced the direct Privacy Mode Add Element row with a Privacy & Security child-page entry.
- Added the child picker with the original Privacy Mode shortcut and a separate RF Radar launch option.
- Added RF Radar UI with separate Wi-Fi and Bluetooth/BLE scan controls, RSSI radar visualization, device detail dialog, result freshness messaging, and Android permission/error states.
- Wi-Fi scanning uses Android WifiManager scan APIs. It requires ACCESS_FINE_LOCATION, Wi-Fi state/change permissions, and Location Services on Android 9+; the runtime request asks for fine and coarse together to support Android 12's precise/approximate permission flow. Scan throttling and cached results are surfaced.
- BLE scanning uses BLUETOOTH_SCAN on Android 12+ with neverForLocation, and Location Access on earlier Android versions. It does not request connect or advertise permissions.
- BLE scans are stopped after 10 seconds and when the activity leaves the foreground. Wi-Fi scans are one-shot and never polled.
- Added the Nearby Devices (Bluetooth Scan) entry to World Settings → Permissions; the legacy entry reflects Location permission on Android 11 and earlier.
- Added manifest declarations for Wi-Fi scan access, BLE scan access, legacy Bluetooth permissions, and both radio hardware features as optional.
- Added unit tests for RSSI radius ordering and bounded deterministic radar dot positions.

## Files changed

- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
- `app/src/main/java/com/example/feature/settings/PermissionManagerScreen.kt`
- `app/src/main/java/com/example/feature/settings/PrivacySecurityPickerActivity.kt` (new)
- `app/src/main/java/com/example/feature/settings/RfRadarActivity.kt` (new)
- `app/src/main/java/com/example/feature/settings/RfRadarScreen.kt` (new)
- `app/src/main/java/com/example/feature/settings/RfRadarModels.kt` (new)
- `app/src/test/java/com/example/feature/settings/RfRadarMathTest.kt` (new)
- `blueprint/BLUEPRINT.md`

## Validation

- Source was reviewed against Android's current Wi-Fi scan and Bluetooth permission documentation.
- Local Gradle execution was unavailable in this environment; Android SDK/Gradle installation was not present.
- GitHub Actions build and unit tests are required before claiming compilation or test success.
- Physical-device QA remains outstanding.

## Explicit non-changes

- No changes to Privacy Mode's OverlayAccessPolicy, Accessibility service, or foreground app detection.
- No changes to Firewall/VPN behaviour.
- UI explicitly states this is not a reliable hidden-camera detector: Wi-Fi scan results show access points, not router clients, so cameras connected to an existing router may not be identifiable as cameras; wired, offline, non-broadcasting, SD-card, and otherwise undiscoverable cameras may not appear. BLE scanning is BLE advertisement discovery only, not classic Bluetooth discovery or connection. No continuous or background scanning, cloud upload, or full-spectrum RF claims.
- No Knitting Camera implementation.
- No merge to main.

## On-device QA

1. Open Add Element → Privacy & Security and verify both entries appear.
2. Select Privacy Mode and verify it still adds the existing `settings_shortcut:vian_privacy_mode` element.
3. Open RF Radar and verify Back returns to Privacy & Security, then Back returns to Add Element.
4. Grant Nearby Devices permission and run a BLE scan; verify results, RSSI, device details, and automatic stop after 10 seconds.
5. Deny and later grant Nearby Devices permission; verify the UI reports the state accurately.
6. Run Wi-Fi scan with Location permission and Location Services enabled; verify SSID/BSSID/RSSI details.
7. Disable Location Services or Wi-Fi and verify the explanatory state appears.
8. Repeat Wi-Fi scans quickly and verify throttled/cached results are labelled as such.
9. Leave RF Radar during BLE scan and verify scanning stops.
10. Confirm existing Privacy Mode overlay exclusions and Firewall protection remain unchanged.
