# Branch 039 — Log Keeper Process & Component Diagnostics

**Branch number:** `039`  
**Branch:** `feature/039-logkeeper-process-component-diagnostics-20261228`  
**Base:** Branch 038, `497a1729f32ef7509f16b5213b36e2d86a01ed8c`  
**Purpose:** Improve diagnostic collection only. This branch does not optimize or alter app behaviour.

## Scope

Build a useful, privacy-bounded diagnostic record for later stability and resource analysis across Vian World's Android processes.

### Process-level samples

- One initial process-start memory snapshot, plus periodic samples after a short startup delay and every 60 seconds.
- Per-process CPU percentage derived from process CPU time over elapsed wall time.
- PSS, Java heap used/allocated/max, native heap allocated/size/free, approximate active thread count, ART GC count/time.
- Process importance and importance reason, app process count, device available/threshold/total RAM, low-memory flag, low-RAM device flag and Android memory-class values.
- Process uptime and process name. Do not collect PIDs in periodic samples.
- On Android 11+, read recent historical process exit metadata for the current process: reason (including LMK, ANR, crash and excessive resource use), status, importance, PSS/RSS and timestamp. Never read or save system trace contents.

### Component-level telemetry

- HandleService and overlay attachment/detachment state and duration.
- Internet Speed Monitor visible tick duration/count and screen-off scheduled tick count, without traffic totals or network identity.
- Connectivity and WireGuard state-monitor registration and callback counts, without network identifiers.
- Call Sensor registration state and callback count only; no phone number or call content.
- Sidebar home grid open/close state, page count and attach duration.
- Firewall diagnostic event/error counts and command category; no raw packet, address, host or endpoint details.
- Reader TTS service and play/pause/stop state; no book/chapter titles or text.
- Heavy floating host, notification listener, accessibility service, screen recording and blue-light filter lifecycle/state.
- Existing activity lifecycle events cover Launcher, Notes, PWA/link windows, Reader UI, Force Stop and other activities across Main, `:home` and `:heavy`.

Frequent work is aggregated in memory and written once per sampling interval rather than writing each callback.

## Privacy boundary

Never persist:
- Phone numbers, subscriber identifiers, IMEI/IMSI/ICCID or device serial/Android IDs.
- IPv4/IPv6 addresses, MAC/Bluetooth addresses, Wi-Fi SSID/BSSID, hostnames, domains, DNS/gateway/peer/endpoints or URLs.
- Email addresses, precise coordinates/location, notification content, notes, Reader text, PWA content or packet contents.

All Log Keeper message, error and crash-stack paths pass through a central redactor. Firewall's Logcat bridge emits only a generic event or exception type; the Log Keeper file receives only command category and sanitized error diagnostics. Notification listener telemetry records counts only; notification history remains separate from Log Keeper.

No log upload or network transmission is introduced. Existing explicit local export remains the only sharing path. The diagnostic and crash files remain bounded by the existing size limit.

## Performance boundaries

- No foreground service or new process is created for diagnostics.
- Sampling runs on a daemon background thread, not the UI thread.
- Periodic interval is 60 seconds after a 20-second initial delay.
- High-frequency callbacks update in-memory counters only.
- Existing bounded queue, background writer, cross-process file lock and crash best-effort path remain.
- No cache trimming, lifecycle changes, process moves, Firewall policy changes or app behaviour changes.

## Validation

- Unit tests cover redaction of phone numbers, IPv4/IPv6, MAC, email, URL and coordinates, plus preservation of diagnostic dates/times and ordinary measurements.
- Run all existing unit tests, lint and APK build through GitHub Actions.
- Review exported Log Keeper files from Main, `:home` and `:heavy` after device use.
- Verify samples appear once per active process, periodic work aggregates flush, process exit reason metadata is present when supported, and disabled logging does not persist telemetry.
- Inspect exported files for prohibited identifiers before sharing them.

## Out of scope

No stabilization fixes, memory trimming, service sleep policy, process consolidation, Firewall changes, handle gesture changes, Reader behaviour changes, UI redesign or unrelated refactoring.
