# Vian World — Branch 027

**Branch number:** `027`  
**Branch role:** Make Internet Pause block apps routed directly or through the remote VPN while respecting explicit Bypass TrackerControl selections  
**Based on:** `feature/026-log-keeper-net-speed-noise-20261220` (`026`)  
**Base commit:** `83ad3746b34acaee70a5b6cdb541069e00c2754e`  
**Implementation receipt:** `receipts/RECEIPTS_132.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Internet Pause should temporarily block all apps that remain inside TrackerControl, regardless of whether their traffic is routed directly through the device network or through the remote VPN. Apps explicitly set to **Bypass TrackerControl** must remain outside the pause VPN and retain internet access.

## Scope

1. Preserve each app's persisted TrackerControl inclusion preference when Internet Pause builds its temporary rule overlay.
2. Treat `rule.apply == false` as an explicit **Bypass TrackerControl** selection and do not force that app into the TUN.
3. Exempt the entire UID of a bypassed app because the temporary Internet Pause blocklist is UID-based; this also protects any package sharing that UID.
4. Continue temporarily including eligible package-backed user and system apps that have not been bypassed.
5. Keep protected Android identities and synthetic daemon rows outside the pause overlay.
6. Keep temporary blocking before Direct/WireGuard forwarding so both in-TUN routes are blocked consistently.
7. Add regression tests for bypass eligibility and shared-UID exemption.

## Boundaries

- Do not change permanent per-app TrackerControl preferences.
- Do not change Direct/remote VPN routing preferences.
- Do not change tracker-protection settings or permanent Internet Blocklist entries.
- Do not change the packet-forwarding implementation or the InternetBlocklist overlay.
- Disabling Internet Pause must continue clearing only the temporary blocked-UID overlay.
- Do not merge to `main` without approval.
- No credentials, signing keys, or keystores are to be added.

## Verification gates

- Verify the persisted `apply` preference is loaded into each Rule before the Internet Pause overlay.
- Verify bypassed apps and all packages sharing their UID are not added to temporary blocked UIDs.
- Verify ordinary Direct and remote-routed apps remain eligible for temporary blocking.
- Run the targeted InternetPauseManager tests and the repository CI build/test workflow.
- Inspect the APK artifact if CI produces one.
- On device, confirm Direct and remote-routed apps lose internet during Pause, bypassed apps retain internet, and all return to their original state after Pause is disabled.
- Physical-device behaviour is not proven by CI.
