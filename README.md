# Vian World

**Branch number:** `002`  
**Branch role:** Numbered development line  
**Based on:** `feature/speed-brightness-reader-settings-backup-20261205`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using Google AI Studio, GitHub and ChatGPT, with a little Claude along the way.

## Purpose

Branch `002` is the current numbered development line. It continues branch `001` and focuses on correcting the RF Radar, Knitting Camera and Hybrid Grid Add Element experience, including:

- Hybrid Grid placement now uses the exact persisted column-key migration and three-column fallback used by the grid renderer; it wraps safely, reflows old out-of-bounds/overlapping items on load, and reports failed placement instead of false success.
- Unified Android-action picker results through the Add Element multi-add coordinator.
- RF Radar drawn as a black, animated neon-green Canvas interface over real foreground Wi-Fi and Bluetooth LE scan results.
- Compact Knitting Camera controls, guarded CameraX binding and additional lifecycle diagnostics.
- Focused placement regression tests and implementation receipt.

The exact implementation and verification state must be checked against the branch commits and CI/device QA; this README is a branch guide, not proof that every item has passed testing.

## Numbering

This is branch number `002`. New branches created from this point onward receive the next number (`003`, `004`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is used mainly to build the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
