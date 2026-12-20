# RECEIPTS_132 — Internet Pause Respects Bypass TrackerControl

**Date:** 20 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/027-internet-pause-respects-trackercontrol-bypass-20261220`  
**Base branch:** `feature/026-log-keeper-net-speed-noise-20261220`  
**Base commit:** `83ad3746b34acaee70a5b6cdb541069e00c2754e`

## Scope implemented

### Explicit TrackerControl bypass preserved

- Internet Pause now treats a package rule with `rule.apply == false` as an explicit **Bypass TrackerControl** selection.
- Such apps are not force-included in the VPN TUN and are not added to the temporary blocked-UID overlay.
- The permanent `apply` preference is loaded by `Rule.getRules()` before the pause overlay; the overlay now respects that value rather than overriding it.

### Shared UID safety

- The first pass marks UIDs belonging to bypassed apps as exempt.
- The second pass excludes every package sharing an exempt UID, because InternetBlocklist enforces temporary blocks at UID granularity.
- Existing exemptions for protected Android identities and synthetic daemon rows remain.
- Ordinary package-backed user and system apps remain eligible when not bypassed.

### Direct and remote routing

- No route-specific exception was introduced.
- Both Direct and remote-routed apps that remain inside TrackerControl continue to pass through the same temporary block enforcement before forwarding.
- Permanent routing preferences, tracker protection, and permanent blocklist entries are unchanged.

## Files changed

- `external/tracker-control-android/app/src/main/java/net/kolln/missioncontrol/data/InternetPauseManager.java`
- `external/tracker-control-android/app/src/test/java/net/kolln/missioncontrol/data/InternetPauseManagerTest.java`

## Code commits

- `c94a91ef06a3f5729711c4295e74614bba4f1265` — respect TrackerControl bypass during Internet Pause.
- `a0ded282a15a46148864c3e2a0d092069064782b` — test Internet Pause bypass and shared-UID exemptions.

## Verification status

- Source inspection confirmed `Rule.getRules()` loads the persisted per-package `apply` preference before `InternetPauseManager.applyToRules()` is called.
- Source inspection confirmed the VPN service applies the temporary overlay during both initial VPN build and reload, before constructing the allowed-rule set and native forwarding policy.
- Regression tests added for explicit bypass, non-bypassed package eligibility, protected identities, and shared-UID exemption.
- Automated test/build workflow: pending.
- APK artifact inspection: pending.
- Physical-device QA: pending; CI cannot prove actual per-app network behaviour.

## Required device QA

1. Set one app to **Bypass TrackerControl** and verify it retains internet while Internet Pause is active.
2. Set a normal app to Direct routing and verify its internet is blocked during Pause.
3. Set another normal app to remote VPN routing and verify its internet is blocked during Pause.
4. If available, test a bypassed package sharing a UID with another package; verify the shared UID is not blocked.
5. Disable Internet Pause and verify all apps return to their pre-pause behaviour.
6. Reopen Firewall settings and verify the permanent Bypass TrackerControl and routing selections were not rewritten.

## Boundaries

- No permanent TrackerControl preference was changed by the implementation.
- No permanent Internet Blocklist entries were added or removed.
- No packet-forwarding or InternetBlocklist implementation was changed.
- No merge to `main`.
- No blueprint or Master Plan changes.
- No credentials, signing keys, or keystores were added.
