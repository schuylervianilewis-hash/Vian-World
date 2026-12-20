# RECEIPTS_131 — Branch 026 Log Keeper Internet Speed Monitor Noise Reduction

**Date:** 20 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/026-log-keeper-net-speed-noise-20261220`  
**Base branch:** `feature/025-sidebar-reader-shield-fixes`  
**Base commit:** `9fdd102a824a85ba1b52f5a97ec921873dce6b7f`

## Scope implemented

### Routine Internet Speed Monitor logging removed

Removed the following routine Log Keeper records from `HandleService`:

- NetSpeedManager STARTED and STOPPED lifecycle entries.
- Connectivity-state transition telemetry.
- First live speed callback/startup diagnostics.
- Live speed icon/notification update diagnostics.
- The expected stop message when notification permission is unavailable.

The normal one-second sampling loop was not changed. The source previously wrote selected notification update records, not every sample; those selected routine records are now omitted as well.

### Genuine failures retained

- `LogKeeper.logError(..., "HandleService", "Failed to update notification", e)` remains in the notification update catch path.
- Unsafe/unusable notification icon candidates continue to be logged as errors.
- Other service-start, lifecycle, handle, gesture, and CallSensor diagnostics remain.

The general SCREEN_ON and SCREEN_OFF lifecycle records remain, with their incidental NetSpeed wording removed so the entries describe the remaining HandleService work.

### Runtime behaviour preserved

- The `serviceStartTime` clock remains because the foreground notification uses it to render elapsed time.
- No changes were made to sampling cadence, notification content, dynamic status-bar icon selection, connectivity policy, or service lifecycle.
- The separate bounded in-memory `SpeedIconDiagnostics` forensic report is unchanged.

## Code commits

- `183dbcbd6b33988bacfae3a681b7c05a07f4f9db` — remove routine monitor telemetry call sites.
- `be4ca0656607c451e86e84b3accf76f9166255b5` — retain the service clock and remove obsolete diagnostic-only state.
- `081842cbe2b75f6830ebb313bb60103d5a9a89a0` — remove speed-monitor wording from general screen lifecycle descriptions.
- `5e86a91b55d5fd852da6edf605b876d07c8aebc0` — make the fallback foreground-start lifecycle wording feature-neutral.

## Verification status

- Source inspection confirmed the routine NetSpeedManager, IconDiagnostics, StartupDiagnostics and connectivity telemetry calls are absent from the edited HandleService source.
- Source inspection confirmed the notification update failure path still uses `LogKeeper.logError`.
- The service elapsed-time clock remains referenced by its property, initialization, and elapsed-time formatter.
- Full automated tests, APK assembly, and artifact upload: pending GitHub Actions for the latest code commit.
- Physical-device QA: pending.

## Required device QA

1. Enable Internet Speed Monitor and leave it running; confirm routine sample/notification changes do not add Log Keeper records.
2. Trigger a connectivity transition (Wi-Fi/mobile disconnect and reconnect, plus Internet Pause/WireGuard state changes where available); confirm no routine speed-monitor telemetry is added.
3. Turn the screen off and on; confirm the general HandleService SCREEN_OFF/SCREEN_ON lifecycle records remain without speed-monitor-specific wording.
4. Confirm unrelated HandleService, handle/gesture, and CallSensor diagnostics still appear.
5. Confirm the notification's elapsed-time display still advances normally.
6. Confirm an actual notification update failure is still recorded as an error. Do not deliberately destabilize the device just to force this path; use a safe test seam or controlled test if available.

## Boundaries

- No historical log files were cleared or rewritten; already-recorded entries remain until normal Log Keeper retention or user clearing.
- No global HandleService filter was introduced.
- No change to the separate SpeedIconDiagnostics in-memory report.
- No merge to `main`.
- No blueprint or Master Plan changes.
- No credentials, signing keys, or keystores were added.
