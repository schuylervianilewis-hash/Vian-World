# Vian World — Branch 040

**Branch number:** `040`  
**Branch role:** Minimal fix for Fossify Commons' false-positive fork warning in Vian World launcher activities.  
**Based on:** Branch 039, `e54a3f2e516685f7468397362ae5692078d6871b`  
**Default branch:** `main` (`000`)

See [Branch 040 plan](docs/implementation/BRANCH_040_PLAN.md) and [Receipt 141](receipts/RECEIPTS_141.md).

## Scope

- Suppress the upstream Fossify Commons modded-app warning for this intentional fork.
- Temporarily present the verified upstream package ID only during the superclass initialization check.
- Restore Vian World's real package identity immediately after superclass initialization.

## Boundaries

No applicationId, manifest, signing, package authority, dependency, UI, launcher behavior or attribution changes. No unrelated Branch 039 CI repair.

## Validation

GitHub Actions compile/unit-test/APK result and on-device package identity/dialog QA are required before merge.
