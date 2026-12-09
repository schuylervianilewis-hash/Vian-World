# Vian World

**Branch number:** `011`  
**Branch role:** Numbered development branch  
**Based on:** `feature/shield-adfilter-force-stop-backup-20261209` (`010`) at `ba45e10b35f4f0765a7a9e71c24fe55bed8d955b`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

This branch delivers two focused notification corrections on top of Branch 010:

1. Refresh the Internet Speed Monitor's displayed daily data total after Settings saves or resets a manual correction, including the cross-process handoff from Settings (`:heavy`) to the resident HandleService process.
2. Give the Firewall VPN foreground service its own notification identity so it cannot overwrite the Sidebar's dynamic speed notification. Keep the WireGuard fail-closed warning and recovery behavior intact.

## Implementation notes

- Settings sends a package-scoped refresh broadcast containing the exact saved daily-correction snapshot. The resident process applies that snapshot through its own SharedPreferences instance before querying usage, avoiding reliance on stale per-process preference caches.
- Daily NetworkStats queries remain asynchronous and retain the existing 30-second/day-rollover refresh cadence. Query completion posts an update using the latest speed sample and connectivity state; a refresh arriving during an active query is queued for one follow-up query.
- Sidebar HandleService retains notification ID `1001`; Firewall VPN foreground states use ID `1002`.
- VPN foreground notifications use Shield-owned content instead of borrowing the Sidebar's dynamic icon/title/body. WireGuard failure detail is consolidated into the VPN-owned ID `1002`; the old standalone warning ID `12` is canceled for upgrade cleanup rather than reposted. The WireGuard-unavailable presentation remains fail-closed and truthful.
- Sidebar speed and VPN notifications use distinct explicit notification group keys as well as unique IDs, discouraging automatic grouping across those two records. Android/OEM notification UI may still visually group or collapse notifications; permanent separation cannot be guaranteed.

## Boundaries

- No changes to packet filtering, DNS policy, VPN establishment, WireGuard recovery policy, or fail-closed enforcement.
- Do not change the Sidebar speed icon generation, speed sampling cadence, or upload/download calculations.
- Do not claim Android/OEM notification entries will always remain visually separate.
- Do not merge this branch into `main` without approval.

## Numbering

Branch `000` is reserved for `main`. Branch `011` follows branch `010`; future numbered branches receive the next sequential number. Older branches created before the numbering scheme remain untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
