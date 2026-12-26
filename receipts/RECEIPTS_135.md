# RECEIPTS_135 — Branch 035 Log Keeper Diagnostic Capture

**Date:** 26 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/035-log-keeper-diagnostics-20261226`  
**Base:** Branch 034, `6764f0afb5cd1d6b181f8a3b5caade9dda1aea41`  
**Implementation head at receipt:** `b85ba2c4e0fdd321102bfd4ba8508cd27bd2efd1`

## User goal

Make Log Keeper useful for diagnosing memory pressure and process restarts on the Redmi A5/Unisoc device without requiring ADB. Log Keeper is deliberately being completed before any memory-shedding implementation.

## Changes

- Ordinary diagnostic events now enter a bounded 500-entry in-process FIFO and are written by a short-lived background-priority worker.
- Oldest entries are dropped if the queue reaches capacity; the writer records the number dropped.
- Crash reports use a synchronous best-effort write path and are size-bounded.
- File appends remain coordinated across processes using file locks; same-process writes are serialized.
- Removed automatic per-entry Downloads mirroring. Added explicit user-triggered export to Downloads.
- Added process-start and per-process session marker observations. A later start can report that a prior session marker exists, with the cause explicitly recorded as unknown.
- Added current-process PSS, Java heap, device available/total memory, low-memory flag and app process-count snapshots. PSS collection runs on the logger worker, not on UI/lifecycle callers.
- Added Activity lifecycle snapshots, Android `onTrimMemory` and `onLowMemory` observations, plus Sidebar open/close and Reader runtime create/release snapshots.
- Updated the viewer with compact high-contrast log cards, 6h/12h/24h/All time filters, horizontally scrollable subsystem filters, Copy and explicit Export actions. Diagnostic, Crash Reports and Running collections remain.
- Added unit tests for queue overflow/clearing and structured/multiline log parsing.

## Important diagnostic limits

- Android may kill a process without a final callback. The session marker can identify a subsequent process start after a prior marker, but cannot prove LMK, force-stop, crash or user action as the cause.
- `onTrimMemory` and `onLowMemory` are recorded when delivered; their absence does not prove that no memory pressure occurred.
- PSS is a point-in-time estimate for the process taking the snapshot. Device-wide available memory is a separate value. These logs are not a substitute for a full system memory trace.
- No continuous high-frequency polling was added.

## Validation

- Focused tests added: `BoundedLogQueueTest` and `LogKeeperEntriesContentTest`.
- GitHub Actions runs were repeatedly superseded by later pushes while implementation and documentation were being committed. The final branch-head run is pending at receipt preparation; no job results are available yet.
- Unit-test results, APK assembly and artifact upload are therefore **not verified**.
- No on-device test has been performed. User does not have ADB access; after a successful APK build, validation will be through the Log Keeper UI and exported diagnostic file.

## Scope boundaries

- No memory-shedding policy, Sidebar redesign, Reader performance change, Firewall/VPN behaviour change, or R8/minification change.
- No merge to `main`.
- Branch 034 remains a separate in-progress line and was not modified.
