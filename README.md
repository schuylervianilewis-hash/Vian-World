# Vian World

**Branch number:** `000`  
**Branch role:** Default branch  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `com.aistudio.applet.aehugr`

Made on a low-end phone using GitHub and ChatGPT, with a little Claude along the way.

## Branch directory

| Number | Branch | Purpose |
|---|---|---|
| `000` | `main` | GitHub default branch; retained as the default/reference entry point |
| `001` | `feature/speed-brightness-reader-settings-backup-20261205` | Parent development line containing the preceding integrated Vian World work |
| `002` | `feature/rf-radar-camera-grid-fixes-20261205` | Hybrid Grid placement, Add Element picker consistency, RF Radar UI and Knitting Camera repairs |
| `003` | `feature/rf-radar-camera-minimal-ui-20261205` | RF Radar sweep independent of Android animation scales; minimal radar screen and expandable Knitting Camera controls |
| `004` | `feature/sidebar-add-element-unified-flow-20261206` | Unified Add Element multi-add flow, destination capability filtering and Folder Save/Cancel transaction |
| `005` | `feature/floating-reader-pomodoro-20261206` | Floating Reader refinements and lightweight on-demand Pomodoro mini-app |
| `006` | `feature/rf-radar-knitting-camera-reader-20261206` | RF Scanner session history, Knitting Camera refinements and Reader icon/floating-window corrections |
| `007` | `feature/sidebar-reader-interaction-and-integration-repairs-20261207` | Reader selection/chapter gesture/lifecycle and settings+Book Tracker backup; Sidebar activity return routing, Pomodoro catalogue, new Folder editor flow and notification/toolbar repairs |
| `008` | `feature/net-speed-connectivity-indicator-20261208` | Connectivity-aware Internet Speed Monitor status-bar indicator; preserves the branch 007 Reader and Sidebar integration work |
| `009` | `feature/sidebar-reader-performance-20261209` | Faster Main-process Sidebar Home Grid reopen/close and Reader fold/unfold; on-demand Reader screens/TTS; original adaptive Lite Reader icon |
| `010` | `feature/shield-adfilter-force-stop-backup-20261209` | Shield Ad Filter toolbar crash fix and Force Stop Apps whitelist backup/restore |
| `011` | `feature/daily-usage-notification-refresh-wireguard-separation-20261210` | Cross-process daily data correction refresh and independent Sidebar/VPN foreground notification identities |
| `012` | `feature/reader-sidebar-notification-stability-20261210` | Reader toolbar and progress layout, warm-unfold preference refresh, cached Sidebar touch-shield z-order and Shield Settings toolbar crash repair |
| `013` | `feature/sidebar-notes-grid-volume-refinements-20261210` | 1dp Sidebar grid artwork reduction, compact Floating Notes Edit scrolling, persistent per-note accent colors and a non-mutating native Ringer Slider action |
| `014` | `feature/sidebar-touch-shield-pomodoro-compact-20261210` | Compact 240dp square Pomodoro floating window and stronger physical Sidebar-above-touch-shield ordering on cached reopen |
| `015` | `feature/sidebar-splitter-pomodoro-notification-consolidation-20261210` | Cached Sidebar grid reactivation, streaming Text File Splitter, Privacy & Security Internet Pause placement, explicit Pomodoro rest flow, unified Firewall/speed notification, and display-only Media + Ringer sliders |

New branches created from this point onward receive the next sequential number (`015`, `016`, and so on). Existing older branches are intentionally left unnumbered and untouched; they are not being classified by this scheme.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth for Vian World. ChatGPT edits this repository directly; GitHub Actions builds and tests the APK.

> `main` is branch `000` and remains the repository's default branch. It is an earlier project snapshot; branch `015` is the latest numbered development line, based on branch `014`. It contains the cached Sidebar grid reactivation correction, streaming Text File Splitter, Privacy & Security Internet Pause placement, explicit Pomodoro focus/rest acknowledgement, consolidated Firewall/speed notification, and display-only Media + Ringer slider action. Branch `014` contains the compact square Pomodoro window and stronger Sidebar touch-shield ordering; branch `013` contains smaller Sidebar grid artwork, compact Floating Notes controls, stable per-note accent colors and the separate non-mutating Ringer Slider action. Branch `012` contains Reader toolbar usability, warm-unfold preference work, cached Sidebar touch-shield ordering and Shield Settings crash prevention. Branch `011` contains the daily data usage notification refresh and independent Sidebar/VPN notification identities; branch `010` contains the Shield Ad Filter toolbar crash fix and Force Stop Apps whitelist backup/restore; branch `009` contains the Sidebar Home Grid and Reader responsiveness work on top of branch `008`'s connectivity-aware Internet Speed Monitor. Branches `008` through `004` retain the preceding Reader/Sidebar integration, Floating Reader/Pomodoro and Add Element/Folder transaction work. Do not assume `main` contains the latest app changes.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
