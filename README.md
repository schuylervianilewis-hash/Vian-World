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
| `008` | `feature/net-speed-connectivity-indicator-20261208` | Pre-009 baseline: connectivity-aware Internet Speed Monitor status-bar indicator and inherited Reader/Sidebar integration work |
| `009` | `feature/sidebar-reader-performance-20261209` | Faster Main-process Sidebar Home Grid reopen/close and Reader fold/unfold; on-demand Reader screens/TTS; original adaptive Lite Reader icon |
| `010` | `feature/shield-adfilter-force-stop-backup-20261209` | Shield Ad Filter toolbar crash fix and Force Stop Apps whitelist backup/restore |
| `011` | `feature/daily-usage-notification-refresh-wireguard-separation-20261210` | Cross-process daily data correction refresh and independent Sidebar/VPN foreground notification identities |
| `012` | `feature/reader-sidebar-notification-stability-20261210` | Reader toolbar and progress layout, warm-unfold preference refresh, cached Sidebar touch-shield z-order and Shield Settings toolbar crash repair |
| `013` | `feature/sidebar-notes-grid-volume-refinements-20261210` | 1dp Sidebar grid artwork reduction, compact Floating Notes Edit scrolling, persistent per-note accent colors and a non-mutating native Ringer Slider action |
| `014` | `feature/sidebar-touch-shield-pomodoro-compact-20261210` | Compact 240dp square Pomodoro floating window and stronger physical Sidebar-above-touch-shield ordering on cached reopen |
| `015` | `feature/sidebar-splitter-pomodoro-notification-consolidation-20261210` | Cached Sidebar grid reactivation, streaming Text File Splitter, Privacy & Security Internet Pause placement, explicit Pomodoro rest flow, unified Firewall/speed notification, and display-only Media + Ringer sliders |
| `016` | `feature/sidebar-recovery-from-008-20261211` | Recovery branch from Branch 008; later independent features will be reviewed and restored in user-approved batches |
| `017` | `feature/notes-edit-popover-scroll-20261211` | Selective recreation from Branch 016: Notes Edit popup, Pomodoro, Note accents, landscape handles, App Tracker backup, and Shield Ad Filter toolbar |
| `018` | `feature/firewall-settings-appbar-repair-20261212` | Targeted Firewall Settings AppBar null-lookup crash repair and regression tests |
| `019` | `feature/reader-performance-selection-navigation-20261213` | Reader performance/lazy initialization, selection popup, chapter-edge navigation, TTS highlighting and Book Tracker backup hardening |
| `020` | `feature/reader-background-tts-20261213` | Reader TTS starts at visible scroll position and continues as foreground audio while folded, with playback-state reconnection on unfold |
| `021` | `feature/reader-lightweight-rebuild-20261213` | Lightweight Reader: three-chapter working set, active in-place folding, lazy UI, Lite Reader-style selection, and unified TTS notification |
| `022` | `feature/reader-apk-corrections-20261216` | Corrective Reader rebuild: TTS IPC/stop lifecycle, word highlighting, selection timing, hide/show folding, toolbar/top-bar progress, and shared one-second hold-before-drag for mini-app top bars/folded triggers |
| `023` | `feature/sidebar-folder-element-editing` | Transaction-safe Folder editing (name, icon and children), launcher-equivalent icon selection for Sidebar elements, and Edit/Change Icon for floating-window mini-app elements |
| `024` | `feature/024-shield-return-to-caller` | Dedicated Shield task affinity so returning from Shield reveals the calling app instead of Vian World's launcher app drawer; manifest/task-affinity regression coverage |
| `025` | `feature/025-sidebar-reader-shield-fixes` | Sidebar edit menus and Folder persistence; Reader fold/unfold and compact toolbar; Launcher icon-cache retention; shared Launcher-style icon picker for Launcher/Sidebar; Recordings moved to Privacy & Security; Add Element folder/Privacy picker result-routing fix; Shield Settings caller return and crash guard |
| `026` | `feature/026-log-keeper-net-speed-noise-20261220` | Exclude routine Internet Speed Monitor telemetry from Log Keeper while retaining genuine errors and unrelated service diagnostics |
| `027` | `feature/027-internet-pause-respects-trackercontrol-bypass-20261220` | Make Internet Pause block Direct and remote-routed apps consistently while respecting Bypass TrackerControl and shared-UID exemptions |
| `028` | `feature/028-reader-sidebar-reliability-crash-fixes-20261221` | Reader retained fold/TTS continuity, Sidebar edit and picker reliability, launcher cache, Shield/backup/symbol-picker crash fixes, and regression verification |
| `029` | `feature/029-full-app-pwa-backup-restore-20261223` | Full App Backup optional PWA selection, original dist ZIPs, per-origin persistent site data, metadata/permissions/preferences, normalized icons, bounded streaming and transactional restore |
| `030` | `feature/030-reliability-backup-diagnostics-20261223` | Shield resource collision, Launcher/Network indicator refresh reliability, Force Stop and Screen Cap backup, PWA capture lifecycle and diagnostics, Copy Report/Log Keeper integration, compact Reader progress row, and Edit menu label |
| `031` | `feature/031-reader-compact-test-contract-20261223` | Reader compact navigation test contract; CI and device QA pending |
| `032` | `feature/032-best-effort-backup-exports-20261224` | Best-effort Full App Backup: isolate module failures, keep successful modules, continue after individual PWA capture failures, and report omitted data |
| `033` | `feature/033-reader-launcher-sidebar-reliability-20261224` | Reader, Launcher and Sidebar reliability work; partial implementation, remaining items pending |
| `034` | `feature/034-sidebar-element-lock-and-launcher-persistent-icon-cache-20261225` | Permanent Sidebar element lock and persistent Launcher system-icon disk cache |
| `035` | `feature/035-log-keeper-diagnostics-20261226` | Bounded asynchronous Log Keeper, process/memory diagnostics, restart observations and compact filtered viewer |
| `036` | `feature/036-sidebar-fast-grid-diagnostics-20261227` | Privacy-safe Sidebar grid timing/memory diagnostics, first-frame measurement, folder-child icon deferral, and widget-host lifecycle telemetry |
| `037` | `feature/037-internet-pause-toggle-ipc-performance-20261227` | Move Internet Pause provider IPC off the UI thread and consolidate readiness polling without changing VPN enforcement |
| `038` | `feature/038-reader-tts-earphone-media-buttons-20261227` | Android MediaSession support for single-press Reader TTS headset pause/resume, without double-press or skip actions |
| `039` | `feature/039-logkeeper-process-component-diagnostics-20261228` | Process CPU/memory/exit-reason samples and privacy-scrubbed component workload/state diagnostics in Log Keeper; diagnostics only |
| `040` | `feature/040-fossify-fork-warning-fix-20261228` | Minimal temporary package-name compatibility during Fossify Commons base initialization to prevent the false-positive fork warning; preserve Vian World's real installed identity |
| `041` | `feature/041-integrated-apk-pipeline-repair-20261228` | Fix integrated APK compile blockers and verify manifest application ID before uploading the Vian World APK artifact |
| `042` | `feature/042-apk-identity-check-fix-20261228` | Replace the failing apkanalyzer manifest parser with Android Build Tools aapt verification; preserve the known-good build and upload sequence |
| `043` | `feature/043-handle-dictionary-backup-dismissal-fixes-20261229` | Handle long-press fallback, Dictionary selection label, Force Stop whitelist backup/restore and Sidebar dismissal diagnostics |
| `044` | `feature/044-logkeeper-runtime-diagnostics-20261230` | Extend lightweight Log Keeper process samples with screen interactivity and own-service state; measure memory-trim cleanup costs |
| `045` | `feature/045-sidebar-launch-dismissal-and-open-performance-20261231` | Unified action-aware dismissal across Hybrid Grid, Apps Page, Widgets Grid, ElementViewRenderer, folder children and locked launches; cache-only folder previews, bounded warm icon cache and full open-phase diagnostics |
| `046` | `feature/046-low-memory-main-heavy-runtime-split-20270101` | Implementation of 2 GB low-memory Main/Heavy separation: compact resident Home Grid, folder dismissal/icon stability, screen-off idling, and on-demand Heavy UI migration |
| `047` | `feature/047-heavy-grid-mount-and-folder-icon-composite-20270103` | Fix late-attached Heavy Grid page selection/mounting, isolate Heavy hosts by Sidebar container + page identity, and load folder mini-icons as one cached composite grid icon |

Branch `000` is reserved for `main`. Numbered branches remain sequential. Branch `047` is the current development branch and is based on Branch `046`; Branch `046` is the preceding low-memory Main/Heavy implementation line and is based on Branch `045`; Branch `044` is the preceding Log Keeper runtime diagnostics line, based on Branch `043`; Branch `043` is the preceding Handle/Dictionary/backup/dismissal line; Branch `040` is a historical Fossify fork-warning fix, based on Branch `039`. Branch `039` is the preceding Log Keeper process/component diagnostics branch, based on Branch `038`. Branch `038` is the preceding Reader TTS headset media-button branch, based on Branch `037`. Branch `037` is the preceding Internet Pause toggle responsiveness branch, based on Branch `036`. Branch `036` is the preceding Sidebar performance/diagnostics branch, based on Branch `035`. Branch `035` is the Log Keeper diagnostics foundation, based on Branch `034`. Branch `034` remains the in-progress Sidebar element lock and Launcher icon-cache line; Branch `033` remains the Reader/Launcher/Sidebar reliability line; Branch `032` is the best-effort backup line; Branch `029` is the Full App PWA backup/restore line; Branch `028` is the Reader/Sidebar reliability line; Branch `027` is the Internet Pause bypass-preservation line; Branch `026` is the earlier Log Keeper diagnostics line; Branch `025` is the Sidebar/Reader/Shield reliability line; Branch `024` remains the Shield ActivityMain task-affinity line; Branch `023` remains the Sidebar Folder/element editing line. Existing older branches remain unchanged and are not being classified retroactively.

## Features

- **Launcher** — adapted from [Fossify Launcher](https://github.com/FossifyOrg/Launcher).
- **Firewall** — adapted from [TrackerControl for Android](https://github.com/TrackerControl/tracker-control-android).
- **Sidebar** — Vian World's integrated Sidebar, developed and maintained directly in this repository.

GitHub is the source of truth for Vian World. ChatGPT edits this repository directly; GitHub Actions builds and tests the APK.

> Branch `016` remains the recovery baseline created from Branch `008`; Branch `015` remains a historical behavioural reference. Branches `018`–`022` are retained as historical Firewall and Reader reference lines, not as the current development head. Branches `023`–`033` are the later sequential development lines listed above; Branch `047` is the current implementation branch and is based on Branch `046`; Branch `046` is the preceding low-memory implementation branch and is based on Branch `045`; Branch `045` is the preceding Sidebar launch-dismissal/open-performance line and is based on Branch `044`; Branch `044` is the preceding Log Keeper diagnostics branch; Branch `043` is the preceding Handle/Dictionary/backup/dismissal line; Branch `040` is a historical Fossify fork-warning fix based on Branch `039`; Branch `039` is the preceding Log Keeper diagnostics line; Branch `036` is the preceding Sidebar performance/diagnostics branch and is based on Branch `035`; Branch `035` is the preceding Log Keeper diagnostics line. Do not assume `main` contains the latest app changes.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE). The upstream projects are also GPL-3.0 licensed.
