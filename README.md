# Vian World

**Branch number:** `010`  
**Branch role:** Numbered development branch  
**Based on:** `feature/sidebar-reader-performance-20261209` (`009`) at `9ba1d30bcb46430c06caa72a4dad4dafa95d7567`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Purpose

This branch contains three approved fixes:

1. Repair the Shield Ad Filter screen's missing/unsafe ActionBar setup while retaining a visible title and working Up navigation.
2. Include Force Stop Apps whitelist preferences in Sidebar backup/restore, retaining container-specific lists and compatibility with existing legacy App Tracker whitelist values.
3. Refine landscape Sidebar trigger handles: align left/right handles with the navigation-bar edge and reduce their height without changing portrait or top/bottom handle sizing.

The Force Stop Apps launch/app-drawer behavior is explicitly out of scope and is not changed here.

## Implementation notes

- Ad Filter now owns an explicit Material toolbar and uses a NoActionBar activity theme so AppCompat does not depend on a missing decor ActionBar.
- Sidebar backup keeps the existing global App Tracker whitelist field for compatibility and adds a validated per-container Force Stop whitelist map.
- Restore writes the container-specific Force Stop and App Tracker preference keys through the existing bulk preference synchronization path. Normal restore merges entries; exact rollback restores the saved set.
- Older backups without the new field remain valid.

## Boundaries

- Do not change Firewall enforcement, DNS filtering, VPN behavior, or unrelated Shield screens.
- Do not change Force Stop candidate selection, app sequence launch, confirmation behavior, or app-drawer routing.
- Do not merge this branch into `main` without approval.

## Numbering

Branch `000` is reserved for `main`. Branch `010` follows branch `009`; future numbered branches receive the next sequential number. Older branches created before the numbering scheme remain untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth. GitHub Actions builds and tests the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
