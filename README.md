# Vian World — Branch 026

**Branch number:** `026`  
**Branch role:** Remove routine Internet Speed Monitor telemetry from Log Keeper while retaining genuine failures and unrelated service diagnostics  
**Based on:** `feature/025-sidebar-reader-shield-fixes` (`025`)  
**Base commit:** `9fdd102a824a85ba1b52f5a97ec921873dce6b7f`  
**Implementation receipt:** `receipts/RECEIPTS_131.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Keep Log Keeper useful for diagnosing app and service failures without filling it with routine Internet Speed Monitor state, sample, and notification-update telemetry.

## Scope

1. Remove routine Internet Speed Monitor lifecycle records, connectivity-state records, first-sample diagnostics, and live icon-update diagnostics from Log Keeper.
2. Do not log the normal notification-permission-unavailable stop condition as a HandleService diagnostic.
3. Keep genuine notification-update failures, unsafe notification-icon errors, and other actual service exceptions in Log Keeper.
4. Preserve unrelated HandleService lifecycle, handle, gesture, CallSensor, and service-start diagnostics. Remove only the incidental NetSpeed wording from the general screen on/off lifecycle descriptions.
5. Preserve the service start timestamp used to calculate the notification's elapsed-time display. No sampling, notification, status-icon, or connectivity behaviour is changed.

## Boundaries

- Do not filter or hide all `HandleService` records.
- Do not change Log Keeper's file format, retention, export, or crash logging.
- Do not delete historical Internet Speed Monitor entries already written to existing log files; this change prevents new routine entries.
- Do not change the separate bounded in-memory `SpeedIconDiagnostics` report.
- Do not merge to `main` without approval.
- No credentials, signing keys, or keystores are to be added.

## Verification gates

- Confirm no routine Internet Speed Monitor Log Keeper call sites remain in `HandleService`.
- Confirm actual notification failures still call `LogKeeper.logError`.
- Run the repository's full test/build workflow and inspect the resulting APK artifact.
- On device, enable/disable Internet Speed Monitor and exercise screen on/off and connectivity changes; confirm routine activity no longer adds Log Keeper entries.
- Induce or safely simulate a notification update failure and confirm the error path remains logged.
- Confirm general HandleService lifecycle, handle, gesture, and CallSensor entries remain available.
- Physical-device behaviour is not proven by CI.
