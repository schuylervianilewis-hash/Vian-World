# Vian World

**Branch number:** `004`  
**Branch role:** Numbered Add Element implementation  
**Based on:** `feature/rf-radar-camera-minimal-ui-20261205`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using Google AI Studio, GitHub and ChatGPT, with a little Claude along the way.

## Purpose

Branch `004` is a focused follow-up to branch `003`. It implements the unified Add Element and Folder editing flow:

- One destination capability policy filters full-size Android widgets, Popup Widgets, Folders, Floating Trigger and Quick Calls according to the target grid or Folder context.
- Ordinary Apps Grid and Hybrid Grid child pickers return selections to the Add Element coordinator, which owns placement and reopens the same child subpage after successful selection.
- Apps Grid omits both Android Widget and Popup Widget choices by destination policy; Folder only offers element types its popup can render and execute.
- Folder editor changes remain provisional while adding, removing or reordering children. Only the Folder editor's explicit Save returns an updated Folder; Cancel and Back discard the pending edit.
- Original Folder JSON metadata is retained when committing child changes.
- Launcher Home Screen retains its native folder/widget routes and existing Popup Widget option; Widget Grid and Floating Trigger retain their existing exception flows.
- Focused destination-policy and Folder transaction regression tests.

The exact implementation and verification state must be checked against the branch commits and CI/device QA; this README is a branch guide, not proof that every item has passed testing.

## Numbering

This is branch number `004`. New branches created from this point onward receive the next number (`005`, `006`, and so on). Branch `000` is reserved for `main`. Older branches created before this numbering scheme are intentionally left unnumbered and untouched.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — built with Google AI Studio, Claude and ChatGPT.

GitHub is used mainly to build the APK.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
