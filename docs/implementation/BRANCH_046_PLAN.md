# Branch 046 — Low-Memory Main/Heavy Runtime Separation

**Branch number:** `046`  
**Branch:** `feature/046-low-memory-main-heavy-runtime-split-20270101`  
**Base:** Branch 045, commit `990bda6c489dc89b004c825dd1b7dad0d97f2e69`  
**Default branch:** `main` (`000`)  
**Document status:** Planning and source-audit baseline only. No application implementation is authorized by this document.

## Goal

Make Vian World reliable on 2 GB Android devices by keeping the resident Main process to the smallest practical runtime, while retaining the existing UI, element behaviour, data, and safety-critical services. Heavy UI and content runtimes should start only when requested and be released when their work is finished.

This is a resource-ownership change, not a feature-removal or UI-redesign project. Do not trade away Firewall/VPN, HandleService, Call Sensor, Reader state/TTS, toggle semantics, or existing element functionality to reduce memory.

## Target process ownership

### Main — resident, minimal

Keep only:

- HandleService and the trigger handles it owns.
- The single resident Sidebar Home Grid: `default_hybrid` on Handle 1's primary Sidebar-opening gesture. Other Sidebar pages/grids remain Heavy.
- Sidebar window/gesture/container shell and the compact Home Grid runtime described below.
- Firewall/VPN host runtime and the minimum required host integration.
- Internet Speed Monitor, active only when enabled and screen-on; no idle screen-off polling loop.
- Call Sensor / CallRecorderManager listener and state machine. Recording engines, audio buffers and recording UI remain Heavy.
- Reader floating mini-app full runtime (the agreed Main-process exception), plus its folded trigger.
- Floating mini-app window chrome and folded buttons for other mini-apps. Do not keep their full content UI or content runtime in Main.
- Only the minimum IPC, state snapshots, and input bridge needed to preserve those functions.

Do not add a new permanent Main service to warm Heavy. Do not retain inactive page views, WebViews, AppWidgetHostViews, or full mini-app content in Main.

### Heavy — on-demand and disposable

Move or keep here:

- All non-resident Sidebar pages, grids, widgets and content-backed elements.
- Full floating mini-app content other than Reader: Dictionary, Translation, Pomodoro and Notes, including the floating Dictionary window.
- Dictionary text-selection popup (`MeaningSelectionActivity`).
- Settings, pickers, Book Tracker, PWA/WebView and other heavyweight activities.
- Call recording engine and recording UI; active recording is a workload that must prevent Heavy from idling out.

Heavy should start on demand, instantiate only the requested page/mini-app, release its runtime and surface when the user closes or finishes it, and stop when no active pages, mini-apps, modules, or recording work remain. Folded mini-app shells/buttons stay in Main; folded content should sleep/release in Heavy after its state has been safely saved.

**Special lifecycle cases:**
- Pomodoro must not lose elapsed timer state when Heavy sleeps or is killed. Either keep Heavy alive while a timer is actively running or persist a monotonic/deadline-based session state that can be reconstructed without resetting the timer. Do not silently pause or restart it.
- Notes must preserve text, undo/redo, selection and IME behaviour. The current source has a Main-owned native editor/IME architecture; migrate the content carefully and retain only the minimum Main-side input bridge required by Android's cross-process IME constraints.
- Dictionary and Translation must preserve query/input, settings, results, and reopen state across Heavy release/restart. Do not assume the current generic Heavy factory is an adequate replacement for their dedicated UI.
- Reader TTS remains in Heavy and must continue independently of Reader folding or safe Reader UI cleanup.

## Home Grid: compact element runtime

The resident Home Grid must not retain a full parsed object graph for every element.

For ordinary 1×1 elements, keep only the minimum runtime projection:
- Stable element address/ID.
- Icon reference/cache key (and bounded decoded icon only where useful).
- A small action discriminator/dispatch reference sufficient to route the original tap or toggle behaviour.

Do not retain full per-element configuration, child lists, widget hosts, or content views in the resident grid. Resolve the authoritative element data from its existing persisted source when the user taps or opens it. This must preserve the existing per-type action semantics: apps launch, links/PWAs open, folders open, and toggles/control actions continue toggling without closing Sidebar.

For folders, retain the folder address and icon in the parent grid. Load the child list and any missing child icons only when the folder opens. Keep folder preview rendering cache-only on the parent grid.

For Android widgets, popup widgets, multi-cell/non-1×1 elements and other content-backed elements, render a lightweight placeholder in the parent grid and create the actual runtime only when visible/selected or explicitly opened. Release it when no longer needed. Preserve placement, dimensions, ordering, folder membership and all other durable layout/configuration data on disk; the compact projection is runtime-only and must never overwrite or simplify the persisted model.

Keep visible labels and existing UI intact. If a label or display field is not in the compact projection, resolve it cheaply from the stable element address/metadata rather than retaining the full element object.

## Folder child launch: close both layers correctly

Branch 045 introduced the shared action-aware `SidebarLaunchDisposition` and close-after-success logic for direct grid and folder-child actions. The current source shows:

- Unlocked Hybrid Grid folder children dismiss the folder popup and request Sidebar close after a successful external/full-screen action.
- Locked launches run through `:heavy` `SidebarElementLaunchActivity`, which currently sends the package-targeted `com.example.CLOSE_SIDEBAR` broadcast.
- The repository already has typed Heavy-to-Main IPC: `HeavyProcessHost.requestCloseSidebar()` and Main's `MainActionType.CLOSE_WINDOW` handler.

Use the existing typed IPC for the locked Heavy-to-Main close request rather than relying on an unverified broadcast receiver. Verify the exact callback/acknowledgement path end-to-end. Apply the same policy to Hybrid Grid, nested folder children and ElementViewRenderer folder children.

Required behaviour:
- Successful external/full-screen launch from a folder: dismiss folder popup and close the main Sidebar.
- Successful toggle/control/mini-app action: preserve the existing action behaviour and keep Sidebar open; dismiss the folder popup where current behaviour does so.
- Failed or unhandled launch: do not close Sidebar.
- Locked and unlocked paths must produce the same result after authentication.
- Do not close Sidebar merely because an item is a folder child. Use the shared action-aware disposition.

Log the route, lock/auth result, dispatch result, disposition, IPC result, Sidebar close request and actual window detach. A close request is not proof of detach.

## Folder icon stability and Sidebar reopen

Branch 045 already has a bounded 1 MB process-local icon LRU and cache-only parent-grid folder previews. However, `SidebarAppsManager.trimMemory(level)` currently evicts the icon cache unconditionally, and icon-update broadcasts also invalidate it. This can make folder previews appear to rebuild or refresh on reopen.

Retain the bounded cache through ordinary Sidebar close/reopen and low-severity trim events. Evict it only at an appropriate memory-pressure threshold or when the relevant package/custom icon actually changes. Keep invalidation targeted where possible. When a severe trim does evict icons, show a stable fallback and reload missing child icons on folder open, not during parent-grid rendering. Verify custom folder icons and the nine-child preview path as well as normal app icons.

## Reader: image-free and responsive

Keep Reader in Main as the explicit full-content exception. Reader should not display book-cover artwork or embedded EPUB/PDF images; preserve text-first reading and the existing control glyphs. Current source inspection found the EPUB parser extracts cleaned chapter text and the library uses letter/book glyphs rather than book-cover thumbnails. Preserve that lightweight direction; add tests that imported chapters do not introduce image rendering.

Keep the current immediate fold/unfold path fast. Folding should pause nonessential visual updates and auto-scroll while retaining the current warm view for quick unfold. Do not add image decoding, cover caches, or image preloading. Only consider deeper Reader runtime release under measured memory pressure and after confirming it cannot stop active TTS or lose reading progress. The existing Reader release path can call TTS stop logic, so do not invoke it blindly.

## Main-process startup and background workload

Audit `App.onCreate()` and every Main-owned singleton/service for eager work that is not required by the resident list. Make initialization process-specific and defer nonessential setup until its feature is used. Preserve essential Log Keeper diagnostics, overlay policy, Firewall host initialization, HandleService, trigger restoration and recovery paths; remove duplicate/unneeded setup from Main only after proving it is not required by another process.

Stop the Internet Speed Monitor's one-second repost while screen-off rather than waking every second merely to skip sampling. Resume with a fresh TrafficStats baseline on screen-on. Keep Call Sensor event-driven; do not replace it with polling.

Audit memory-trim ownership. The generic trim path must not indiscriminately release active Firewall/VPN, HandleService, Call Sensor, active Reader/TTS, or user-visible tasks. Release inactive Heavy surfaces, off-screen widgets, disposable element runtimes and caches first. Use trim severity rather than treating every callback identically.

## Implementation sequence

1. **Baseline and launch correctness**
   - Capture current Branch 045 behaviour and CI state.
   - Trace locked and unlocked folder-child launches through all folder renderers.
   - Replace the locked launch's broadcast close path with the existing typed Heavy-to-Main close IPC; add regression tests for external launches and keep-open toggles.
   - Verify popup dismissal and actual Sidebar detach independently.

2. **Home Grid runtime reduction**
   - Introduce a compact runtime projection for ordinary 1×1 elements.
   - Resolve full element data only on tap; preserve all action/toggle semantics.
   - Defer folder child data/icon work until folder open.
   - Defer widget and non-1×1/content-backed runtime creation until needed.
   - Correct icon-cache trim policy and folder icon refresh behaviour.

3. **Move non-Reader floating content to Heavy**
   - Move floating Dictionary content and text-selection popup first.
   - Add dedicated Heavy factories/adapters for Dictionary, Translation, Pomodoro and Notes; do not route them to a generic placeholder.
   - Keep Main window shell/folded buttons; use existing SurfaceControl/IPC architecture for Heavy content.
   - Preserve Notes IME, Dictionary/Translation state, Pomodoro timing, and mini-app sleep/restore/close semantics.
   - Verify Heavy stops when work is complete and remains alive only for genuine active work.

4. **Main startup and background minimisation**
   - Separate process-specific App startup and remove only proven nonessential Main initialization.
   - Stop screen-off speed-monitor reposts.
   - Audit trim callbacks and global runtime release ownership.

5. **Reader and final low-memory hardening**
   - Verify image-free Reader behaviour and fast warm fold/unfold.
   - Make only safe, measured Reader memory reductions; protect active TTS.
   - Profile Main and Heavy after each stage and tune cache/lifecycle thresholds from device evidence.

## Validation and acceptance

Primary acceptance device remains Redmi A5, 3 GB RAM / Android 15 Go. Engineering stress floor is 2 GB RAM. No per-process MB budget is set from historical PSS samples; use repeatable before/after measurements.

Required automated coverage:
- Main/Heavy process-routing and manifest tests.
- Compact Home Grid projection tests for every element family, including folders and toggles.
- Lazy widget/non-1×1 creation and release tests.
- Folder launch disposition tests for locked/unlocked App, Link, PWA, IntentAction, SettingsShortcut and QuickCall, plus keep-open toggles and failed launches.
- Typed Heavy-to-Main close IPC success/failure tests and actual detach event assertions.
- Folder icon cache, trim severity, invalidation and reopen tests.
- Dictionary/Translation/Notes/Pomodoro snapshot, sleep, restore and process-death tests.
- Reader image-free rendering, fold/unfold, progress and active-TTS continuity tests.
- Heavy idle-stop tests with active page, mini-app, timer and call-recording workloads.

On-device QA:
- Run repeated cold/warm Sidebar opens and folder opens; compare median and p95 open/first-icon readiness.
- Test folder child launches for Android apps and PWAs, locked and unlocked; confirm both popup and Sidebar close on external launch.
- Confirm all toggles retain their existing behaviour.
- Exercise widget/multi-cell placeholders and on-demand creation.
- Open/close each floating mini-app; fold/unfold; verify state restoration and Heavy process exit after work ends.
- Keep Firewall/VPN enabled, test screen-off, Call Sensor events and active call recording.
- Test Reader quick unfold, long fold, low-memory trim and active TTS.
- Repeat under 2 GB-class memory pressure; inspect Log Keeper PSS/heap/CPU, process importance, exits/restarts and device available memory.

Acceptance requires no feature/UI regression, no lost user data, no unexpected Sidebar dismissal, no active service/TTS interruption, and materially lower Main retained UI/runtime memory. Report actual measured results; do not claim 2 GB reliability from unit tests alone.

## Explicit exclusions

- No UI redesign or feature removal.
- No changes to durable element IDs, folder membership, layout/placement, or backup format merely to make runtime objects smaller.
- No broad refactor of Firewall/VPN or HandleService.
- No permanent Heavy process, warm-up foreground service, new polling loop, or unbounded cache.
- No speculative per-process RAM budget.
- No source implementation or APK build as part of this planning branch.
