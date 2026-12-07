# Receipt 118 — Internet Speed Monitor Connectivity-Aware Status Icon

**Date:** 2026-12-08  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/net-speed-connectivity-indicator-20261208` (008)  
**Base branch:** 007, commit `645c7932cd2cf12d84bc865a98a7aa152c990985`  
**Code commit built by CI:** `7f98152627b909a145da57b5c4e3dc60feaf8457`  
**CI:** [Run #1165 — success](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/47907326204)

## Scope delivered

- Connected/validated: retain the existing combined upload + download speed number, including zero while idle.
- Checking/disconnected: replace the dynamic number with one monochrome stop symbol.
- Follow Android's validated default network rather than treating Wi-Fi presence or zero TrafficStats as proof of connectivity.
- Use a 750 ms grace period for network handovers.
- Force stop while the app's Internet Pause is requested.
- Force stop when WireGuard reports a fail-closed data-path failure; hold the state across tunnel restarts until decrypted return traffic confirms recovery.
- Preserve existing speed arithmetic, separate upload/download notification figures, sampling cadence and foreground-service behavior.

## Implementation files

- Added `DefaultNetworkConnectivityMonitor` and `NetworkIndicatorStatePolicy`.
- Added `ic_stat_speed_stopped.xml` and `SpeedIconProvider.stopped()`.
- Updated `HandleService` to observe default-network, Internet Pause and WireGuard state changes and to select the correct status-bar icon.
- Updated `WgEgress` to publish and clear fail-closed connectivity state.
- Added five `NetworkIndicatorStatePolicyTest` cases.
- Updated the branch README and main README branch directory.
- Updated `blueprint/BLUEPRINT.md` and added the work-in-progress implementation/QA plan.

## Verification evidence

- Launcher unit tests: passed.
- Firewall unit tests: passed.
- Vian World host/app unit tests: passed, including all five new policy tests.
- Debug APK assembly: passed.
- Debug APK upload: passed.
- CI run #1165 completed successfully.
- Debug APK artifact: `vian-world-debug`, artifact ID `16101070116`.
- Artifact ZIP: 52,867,200 bytes; SHA-256 `bfbcb765e8eff724b04c86a1f31123a7d979c2054900171e7ea866e459afa996`.
- Extracted APK: 60,010,758 bytes; SHA-256 `36db09ce79781808e7d9c8ec9613913bec0cc7f994537cd3566e93f3fde99981`.

The APK was built from code commit `7f98152627b909a145da57b5c4e3dc60feaf8457`. The subsequent branch changes are documentation-only; no source code changed after the successful build.

## Not verified

- No physical-device QA has been performed.
- Actual status-bar rendering, Wi-Fi/mobile handover timing, Internet Pause transitions and WireGuard fail-closed recovery still require on-device verification.
- The branch has not been merged to `main`.

## Branch bookkeeping

- Branch number 008 and its purpose are recorded in the branch README.
- The branch directory in `main/README.md` now includes 008 and reserves 009 for the next branch.
- Branch 007 and older branches were not renumbered or modified.
