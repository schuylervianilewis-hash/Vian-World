# Branch 035 — Log Keeper diagnostic capture and viewer

Branch: `feature/035-log-keeper-diagnostics-20261226`
Branch number: `035`
Base: Branch 034, `6764f0afb5cd1d6b181f8a3b5caade9dda1aea41`

## Goal

Make Log Keeper useful for on-device diagnostics on a low-memory Unisoc-based Android phone without requiring ADB. This branch delivers the logging foundation and viewer before any memory-shedding or Sidebar/Reader optimization work.

## Scope

1. Replace synchronous ordinary log writes with a bounded in-process queue and a short-lived background writer. Keep crash reporting on a synchronous best-effort path.
2. Remove per-entry Downloads mirroring. Keep explicit user-triggered export through the viewer.
3. Preserve cross-process file coordination and bounded diagnostic/crash file sizes.
4. Record privacy-safe process lifecycle, Activity lifecycle, app memory/heap snapshots, Android memory-trim callbacks, and process restart observations.
5. Clearly label restart causes as unknown unless Android provides direct evidence. Do not claim that an LMK kill can be identified with certainty.
6. Keep diagnostics low overhead: no continuous high-frequency polling, no user content, no network payloads, no credentials, and no sensitive identifiers.
7. Update Log Keeper UI to compact, high-contrast log cards with time-range pills (6h/12h/24h/All), horizontally scrollable subsystem filters, and preserved Back/title/collection switch/Copy/Export actions.
8. Preserve Diagnostic, Crash Reports, and Running collections and their existing behaviour.
9. Add focused tests for queue bounds, parsing/filtering/time ranges, memory snapshot formatting, and restart classification where testable.

## Out of scope

- No memory-pressure shedding policy.
- No Sidebar or Reader performance changes.
- No Firewall feature or VPN behaviour changes.
- No claim of device-level RAM savings or confirmed LMK cause.
- No merge to main.

## Validation gates

- Unit tests for queue bounds, file-size bounds, parsing and filters.
- Confirm ordinary writes do not perform file I/O on the caller thread.
- Confirm crash fallback writes synchronously and does not wait indefinitely for the ordinary writer.
- Confirm multi-process file writes remain coordinated.
- Confirm no automatic Downloads mirroring remains.
- Run app, Launcher and Firewall test suites and debug APK assembly through GitHub Actions.
- Verify the branch README, plan and receipt against actual commit and workflow results.
- On-device QA is still required to confirm actual diagnostics on the Redmi A5/Unisoc device.

## Implementation status

- [x] Branch 035 created from verified Branch 034.
- [x] Bounded asynchronous logger and crash fallback.
- [x] Process/memory/restart diagnostics.
- [x] Compact filtered Log Keeper viewer.
- [ ] Tests, CI and APK artifact (focused tests added; CI run pending).
- [ ] Device QA and completion receipt.

Do not merge or describe Branch 035 as complete until the applicable validation gates pass.
