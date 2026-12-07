# Work Plan — Internet Speed Monitor Connectivity Indicator

**Branch:** `feature/net-speed-connectivity-indicator-20261208` (008)  
**Base:** branch 007, commit `645c7932cd2cf12d84bc865a98a7aa152c990985`  
**Implementation build:** CI run #1165, commit `7f98152627b909a145da57b5c4e3dc60feaf8457`  
**Status:** Implementation and CI build complete; physical-device QA pending.

## Agreed behavior

- Connected and validated: show the existing combined upload + download speed number, including zero while idle.
- Checking or disconnected: show the same monochrome stop symbol.
- Do not show stop merely because Wi-Fi disconnects if mobile data takes over successfully.
- Include a short handover grace period to reduce false stop flashes.
- Internet Pause overrides the number while pause is requested.
- WireGuard fail-closed errors override the number until decrypted return traffic confirms recovery.
- Keep the notification's separate download/upload values, combined-rate calculation and sample cadence unchanged.

## Implementation

- Added `DefaultNetworkConnectivityMonitor` using Android's default-network callback and validated Internet capabilities.
- Added a 750 ms transition grace period for default-network handovers and a state policy separating CHECKING, DISCONNECTED and CONNECTED.
- Added one monochrome octagonal stop icon and exposed it through `SpeedIconProvider`.
- Connected `HandleService` to default-network changes, Internet Pause state changes and WireGuard state listeners.
- Added a fail-closed connectivity state to `WgEgress`. It is asserted on monitor/start/keepalive/handshake failure and remains asserted across tunnel restarts until decrypted RX advances; explicit WireGuard disable/stop clears it.
- Reset cached displayed throughput on connectivity-state transitions so a stale pre-disconnect rate is not shown after reconnection.
- Added five policy unit tests covering idle-connected zero, stop behavior for checking/disconnected, Internet Pause override, WireGuard override and recovery to connected.

## Changed files

- `app/src/main/java/com/example/core/NetworkConnectivityMonitor.kt` (new)
- `app/src/main/java/com/example/core/HandleService.kt`
- `app/src/main/java/com/example/core/SpeedIconProvider.kt`
- `app/src/main/res/drawable/ic_stat_speed_stopped.xml` (new)
- `app/src/test/java/com/example/core/NetworkIndicatorStatePolicyTest.kt` (new)
- `external/tracker-control-android/app/src/main/java/net/kollnig/missioncontrol/wg/WgEgress.kt`
- `blueprint/BLUEPRINT.md`
- `README.md` (branch 008)
- `receipts/RECEIPTS_118.md`

## Automated verification

- CI run #1165: successful.
- Launcher unit-test task: passed.
- Firewall unit-test task: passed.
- Vian World host/app unit-test task: passed, including the five new policy tests.
- Debug APK assembly: passed.
- Debug APK artifact: `vian-world-debug`, artifact ID `16101070116`, ZIP size 52,867,200 bytes.
- Artifact ZIP SHA-256: `bfbcb765e8eff724b04c86a1f31123a7d979c2054900171e7ea866e459afa996`.
- Extracted APK size: 60,010,758 bytes.
- Extracted APK SHA-256: `36db09ce79781808e7d9c8ec9613913bec0cc7f994537cd3566e93f3fde99981`.
- Build workflow: https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47907326204

## Physical-device QA — pending

1. With validated Wi-Fi and no traffic, confirm the status bar shows numeric zero.
2. Turn Wi-Fi off while mobile data is available; confirm the number remains or returns after the handover, without a persistent stop.
3. Disable all internet paths; confirm the stop symbol appears after the short checking grace period.
4. Enable airplane mode with Wi-Fi off; confirm stop. If Wi-Fi is manually re-enabled and validated, confirm the number returns.
5. Enable Internet Pause; confirm immediate stop. Disable it and confirm the number returns only after the connection is restored.
6. With WireGuard fail-closed enforcement active, simulate a tunnel/data-path failure; confirm stop remains through tunnel restart and clears only after return traffic is observed.
7. Repeat with screen off/on and confirm there is no stale pre-disconnect rate after reconnection.
8. Confirm notification body upload/download figures and normal speed sampling remain unchanged.

Do not mark device behavior verified until these checks are performed on the target phone.
