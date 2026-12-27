# RECEIPTS_140 — Branch 039 Log Keeper Process & Component Diagnostics

**Date:** 28 December 2026  
**Branch:** `feature/039-logkeeper-process-component-diagnostics-20261228`  
**Base commit:** `497a1729f32ef7509f16b5213b36e2d86a01ed8c`

## User-approved scope

Only improve Log Keeper's collection of process-level and component-level diagnostics so later stabilization/resource analysis can use the exported logs. No optimization or behaviour change in this branch.

## Implementation

- Add per-process periodic samples (20-second initial delay, then every 60 seconds) on a low-priority daemon sampler.
- Capture process CPU percentage, PSS, Java/native heap, GC metrics, approximate thread count, process importance, app-process count and system memory pressure.
- Capture Android 11+ historical exit reasons for the current process (LMK, ANR, crash, excessive resource use, etc.) using metadata only; do not read system traces.
- Aggregate frequent component work in memory and flush once per sampling interval.
- Instrument HandleService/overlays, speed monitor, connectivity and WireGuard monitors, call sensor, Sidebar home grid, Firewall diagnostics, Reader TTS, floating host, notification listener, accessibility service, screen recording and blue-light filter.
- Preserve existing activity lifecycle and memory-trim events.
- Redact phone numbers, network addresses and identifiers, URLs/domains, emails, coordinates and device/subscriber identifiers from all persisted Log Keeper text and crash traces.
- Firewall Logcat bridge no longer prints raw messages or throwable stack traces.
- Add privacy regression tests.

## Privacy and data minimization

No call number/state content, network packet content, IP address, MAC/BSSID/SSID, host/domain/URL, email, location coordinate, notification title/text, Reader content, note text, PWA content, device serial, IMEI/IMSI/ICCID or Android ID is intentionally collected by this diagnostics scope.

No network upload, no new permission, no new service/process, no UI redesign, and no new persistent diagnostic database.

## Files

- `app/src/main/java/com/example/core/LogKeeper.kt`
- `app/src/main/java/com/example/core/NetSpeedManager.kt`
- `app/src/main/java/com/example/core/HandleService.kt`
- `app/src/main/java/com/example/core/CallRecorderManager.kt`
- `app/src/main/java/com/example/feature/reader/ReaderTtsPlaybackService.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarWindowCoordinator.kt`
- `app/src/main/java/com/example/feature/floating/HeavyFloatingHostService.kt`
- `app/src/main/java/com/example/feature/system_hub/BlueLightFilterManager.kt`
- `app/src/main/java/com/example/feature/system_hub/VianSideAccessibilityService.kt`
- `app/src/main/java/com/example/service/AppNotificationListener.kt`
- `app/src/main/java/com/example/service/ScreenRecordService.kt`
- `app/src/main/java/com/example/App.kt`
- `external/tracker-control-android/app/src/main/java/eu/faircode/netguard/ShieldDiagnostics.java`
- `app/src/test/java/com/example/core/LogKeeperPrivacyTest.kt`
- Branch README, implementation plan and this receipt.

## Verification

Pending GitHub Actions. No local Gradle build or physical-device test has been performed by this workflow. CI success must be confirmed before APK use.

## Device collection checklist

1. Install the Branch 039 APK after CI passes.
2. Keep normal use for at least 10–15 minutes so periodic samples flush.
3. Exercise Sidebar grid/launcher, Reader, Notes, PWA/link windows and Force Stop as usual.
4. Keep Firewall and speed monitor enabled; include a locked-phone interval.
5. Export Diagnostic and Crash logs from Log Keeper.
6. Confirm process samples appear for whichever processes actually started (Main, `:home`, `:heavy`); do not expect dormant processes to produce samples.
7. Review privacy markers and confirm no prohibited identifiers appear before sharing.

Do not merge until CI passes and exported logs have been inspected for privacy and completeness.
