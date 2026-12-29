# Branch 044 — Log Keeper Runtime Diagnostics

## Goal

Add only diagnostic evidence that can be gathered cheaply and safely using the existing Log Keeper engine. Do not redesign the UI/catcher split or add a permanent diagnostic service.

## Existing foundation retained

- LogKeeper initializes in each app process from Application.onCreate.
- Existing process sample cadence remains 20 seconds after startup, then every 60 seconds.
- Existing bounded 500-entry queue and background writer remain unchanged.
- Existing process CPU, PSS, Java/native heap, GC, process importance, device memory, trim callbacks, crash capture and historical process-exit metadata remain unchanged.
- LogCatcher remains a compatibility facade; LogKeeperActivity remains on-demand in :heavy.

## Changes in Branch 044

1. Each existing process sample records whether the device display is interactive. This is a coarse screen-on/screen-off indicator, not a guarantee that the user is actively interacting.
2. Each sample queries only services belonging to this application and records at most eight service metadata entries: short service class name, app process suffix, foreground/started flags and elapsed start time. No other apps' services are queried.
3. Existing memory-trim cleanup calls are timed independently for HeavyPageHost, HeavyFloatingHost, SidebarWindowCoordinator and FloatingWindowManager. Aggregates use the existing bounded in-memory accumulator and 60-second flush.
4. Unit tests cover empty and populated own-service summary formatting.

## Explicit exclusions

- No new permission or foreground service.
- No continuous wake-lock/alarm/job polling.
- No private app content, phone numbers, IP addresses, URLs, device identifiers or location.
- No claim of per-component CPU/RAM attribution; Android does not expose reliable component-level process memory/CPU attribution to ordinary apps.
- No changes to process survival policy, component lifecycle or memory cleanup behaviour.

## QA

- Verify screenInteractive changes across screen lock/unlock in logs.
- Check ownServices count/state while Firewall and other app services are active/inactive.
- Trigger memory pressure and verify trim-level snapshots plus MemoryTrim WorkAggregate durations.
- Confirm diagnostics remain bounded and are still emitted at the existing sample cadence.
