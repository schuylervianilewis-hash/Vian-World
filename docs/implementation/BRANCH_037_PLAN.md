# Branch 037 — Internet Pause toggle IPC performance

Branch: `feature/037-internet-pause-toggle-ipc-performance-20261227`  
Branch number: `037`  
Base: Branch 036, `4aee6e793e57028e044b534aa8a87cfbe9dd413f`

## Goal

Reduce the apparent UI freeze during Internet Pause activation/deactivation by removing synchronous provider IPC from `InternetPauseToggleActivity`'s main thread and avoiding duplicate state-provider round-trips during each readiness poll.

## Scope

1. Add one manager snapshot method that returns the existing active/applied/VPN-established state from one provider call.
2. Add pure, fail-closed snapshot predicates for VPN readiness and successful application.
3. Run all Activity provider calls on one serialized worker executor; return results to the main thread for lifecycle and UI updates.
4. Keep at most one readiness poll in flight. Preserve the existing 350 ms polling interval and 45-second deadline.
5. Serialize cancellation behind in-flight requests so Back/cancellation cannot race a pause request that the provider has accepted but whose UI callback has not yet executed.
6. Add unit tests for missing, incomplete, denied-permission and fully applied state snapshots.

## Explicitly preserved

- VPN consent flow.
- Preparation and previous-firewall-state restoration.
- Existing service-side full VPN reload and native enforcement.
- Temporary UID overlay and permanent blocklist separation.
- Direct/VPN/Blocked/Bypass TrackerControl semantics.
- Protected identity and shared-UID exemptions.
- 350 ms poll interval, 45-second timeout and cancellation.
- UI appearance, toast messages, and existing Activity entry point.

## Out of scope

- No change to packet decision path, VPN app allow/disallow builder, Rule inventory, permission reconciliation, tracker aggregation, FirewallFragment, filters, sorting or Firewall UI.
- No overlay-only shortcut and no removal of VPN reload.
- No upstream TrackerControl import.
- No broad refactor or new pause mode.

## Validation gates

- Compile Kotlin and Java sources.
- Run TrackerControl unit tests, especially `InternetPauseManagerTest` and `InternetBlocklistTest`.
- Run app unit tests and debug APK assembly through GitHub Actions.
- Inspect changed files and ensure no enforcement files outside the manager's state-query API and toggle Activity were changed.
- Confirm workflow artifact is available before claiming APK build success.
- Physical-device QA on the Redmi A5: pause ON/OFF, repeated rapid taps, Back during preparation, activity recreation, VPN consent, prior firewall disabled/enabled, bypass apps, permanent blocked apps, Direct/VPN apps, and recovery after timeout. Verify actual connectivity; Log Keeper may establish timing but cannot alone prove traffic blocking.

## Implementation status

- [x] Dedicated serialized worker for provider IPC in the toggle Activity.
- [x] One state snapshot per readiness poll instead of separate readiness/applied queries.
- [x] Fail-closed snapshot predicates and regression tests.
- [ ] GitHub Actions tests/build and APK artifact.
- [ ] Physical-device network-enforcement and responsiveness QA.

Do not merge or describe Branch 037 as complete until validation gates pass.
