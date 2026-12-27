# Vian World — Branch 037

**Branch number:** `037`  
**Branch role:** Internet Pause toggle responsiveness through serialized background provider IPC.  
**Based on:** Branch 036, `4aee6e793e57028e044b534aa8a87cfbe9dd413f`  
**Default branch:** `main` (`000`)

See [Branch 037 plan](docs/implementation/BRANCH_037_PLAN.md) for scope, safety boundaries and validation gates.

## Scope

- Move Internet Pause toggle provider IPC off the Activity main thread.
- Read active/applied/VPN-established state in one provider round-trip per readiness poll.
- Serialize preparation, enable, disable and cancellation calls to prevent overlapping cross-process operations.
- Preserve the existing VPN reload, temporary UID block overlay, permanent policies, bypass/shared-UID exemptions, appearance, 350 ms poll cadence, 45-second deadline and truthful applied confirmation.
- Add regression tests for fail-closed state snapshot interpretation.

## Boundaries

No packet filtering, VPN capture policy, firewall rule, routing, blocklist, TrackerControl inventory, Firewall list UI or visual changes. No upstream import. No credentials or signing material.

## Status

Implementation pushed for CI validation. GitHub Actions and APK artifact status must be checked before calling the branch complete. Physical-device QA is still required; CI cannot establish real per-app traffic enforcement.
