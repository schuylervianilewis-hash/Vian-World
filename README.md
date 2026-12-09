# Vian World

**Branch number:** `012`  
**Branch role:** Numbered development branch  
**Based on:** `feature/daily-usage-notification-refresh-wireguard-separation-20261210` (`011`)  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

This branch applies a bounded stability and Reader usability pass on top of Branch 011:

1. Restore the Reader chapter-list action to the toolbar icon row, add a separate Book Info popup, and compact the two-line chapter/total/percentage readout immediately above the full-book seek track.
2. Avoid reapplying unchanged Reader preferences on warm unfold while preserving preference-listener updates.
3. Repair cached Sidebar overlay ordering so a recreated outside-touch shield cannot sit above the retained Sidebar panel.
4. Prevent the Shield Settings screen from crashing when the support ActionBar is unavailable by wiring navigation directly to the MaterialToolbar.

Notification consolidation and the Lite Reader Compose backup-import lifecycle issue are intentionally not changed in this branch: the former needs a foreground-service ownership redesign, and the latter's failing Compose callback source is outside the Vian-World GitHub repository currently connected for this work.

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

## Implementation boundaries

- The Reader warm-unfold optimization skips only an unchanged preference refresh; it does not claim a measured frame-time improvement without device profiling.
- Sidebar z-order repair is performed only when the cached path recreates its detached touch shield. It re-adds the retained Sidebar overlay to place it above that shield.
- The Shield Settings toolbar keeps the existing MaterialToolbar and uses its own Back click handler; it no longer dereferences a nullable support ActionBar.
- VPN foreground notification ownership and WireGuard fail-closed behavior remain unchanged. Do not hide or cancel the VPN foreground-service notification while its service is running.
- Lite Reader backup import callbacks must be fixed in the actual GitHub source containing the Compose UI; do not infer a safe fix from the older uploaded ZIP alone.

## Numbering

Branch `000` is reserved for `main`. Branch `012` follows branch `011`; future numbered branches receive the next sequential number. Older branches created before the numbering scheme remain untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
