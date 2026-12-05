# Vian World

**Branch number:** `003`  
**Branch role:** Numbered corrective UI refinement  
**Based on:** `feature/rf-radar-camera-grid-fixes-20261205`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using Google AI Studio, GitHub and ChatGPT, with a little Claude along the way.

## Purpose

Branch `003` is a focused follow-up to branch `002`. It refines the RF Radar and Knitting Camera presentation and consolidates the Add Element organisation:

- RF Radar uses a frame-clock-driven sweep that remains animated when Android Window, Transition and Animator duration scales are all set to Animation off.
- RF Radar keeps only its radar display, Wi-Fi/Bluetooth checkboxes and one Start Scan button; the separate detected-device list and status dashboard are removed.
- Knitting Camera keeps Capture immediately accessible and folds Focus, condition-driven Auto Capture, Torch and whole-piece confirmation into one expandable Controls section.
- Existing Wi-Fi/Bluetooth scanning, camera capture pipeline, framing safeguards and Save/Discard workflow remain unchanged.
- Add Element organisation: Folder, Floating Trigger, Quick Calls, Utilities and Floating Window Mini-Apps are grouped under Special items; the mini-app child picker contains Dictionary, Translation, eBook Reader and Note. Existing Utilities and placement flows are reused.
- Focused sweep-math regression tests and implementation receipts.

The exact implementation and verification state must be checked against the branch commits and CI/device QA; this README is a branch guide, not proof that every item has passed testing.

## Numbering

This is branch number `003`. New branches created from this point onward receive the next number (`004`, `005`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is used mainly to build the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
