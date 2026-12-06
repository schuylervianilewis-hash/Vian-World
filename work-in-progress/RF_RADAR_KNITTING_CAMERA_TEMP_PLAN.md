# Temporary Implementation Blueprint — RF Scanner, Knitting Camera & Floating Reader

**Status:** Active implementation blueprint — follow this file stage by stage  
**Implementation branch:** `feature/rf-radar-knitting-camera-reader-20261206` (**006**)  
**Base:** `feature/floating-reader-pomodoro-20261206` (**005**)  
**Date:** 6 December 2026

This temporary file is the working blueprint for this task. Update its stage status and verification evidence after each stage. Do not update the permanent blueprint or permanent to-do list as part of this task unless explicitly requested.

## Scope

1. RF Scanner presentation and session-only Noted Points history.
2. Knitting Camera framing and actionable feedback presentation while preserving the existing CameraX/capture/review engine.
3. Literader icon consistency across the Floating Window Mini-Apps picker, Sidebar element and Launcher Home Screen element.
4. Audit and finish the Reader floating mini-app only, including Reader Library/File Explorer, chapter list and reading behavior. Other floating mini-apps are explicitly out of scope.

## Hard boundaries

- Cellular/SIM information is excluded; it belongs to the later Map module.
- No physical vertical `+/-` indicator in RF Scanner.
- No invented RF distance, compass bearing, or location. Radar point placement is illustrative; proximity labels may only be qualitative and derived from RSSI.
- Noted Points exist only for the current RF Scanner activity session. No persistent history, background scanning, or retained data after close.
- Preserve Wi-Fi scan throttling/cached-result honesty, permission checks, foreground-only BLE scanning, and error states.
- Knitting Camera must not claim automatic knitted-piece boundary/corner detection. Manual reference points are framing aids only, not separate autofocus regions.
- Preserve CameraX preview/capture, original JPEG quality, tap-to-focus, manual capture, explicit condition-driven Auto Capture, existing short capture window and maximum three successful Auto captures per session, torch, whole-piece confirmation, live analysis, temporary review, Save to device, Discard and Keep working.
- Preserve photos as temporary session files; no permanent in-app photo library and no photos in the Vian World ZIP backup.
- Keep camera UI compact and camera-specific. Do not replace it with a generic camera UI or add unapproved capture features.
- Folded Reader bubble: simple grey book symbol inside the existing bubble. No full-colour Literader launcher art.
- Normal Reader representations (Floating Window Mini-Apps picker, placed Sidebar element, Launcher Home Screen element): same original full-colour Literader launcher artwork resource and original colours. Do not substitute a generic book glyph or apply a white tint.
- Reader unfolded top bar remains icon-free.
- Keep the existing Reader mini-app architecture and 005 functionality. Audit and fix only Reader-specific defects/incompleteness. Do not redesign Pomodoro, Note, Dictionary, Translation, or other mini-apps.
- No unrelated refactors, Add Element flow changes, Folder changes, or permanent blueprint/to-do changes.

## Stage 1 — RF Scanner

### Current source observations
- `RfRadarActivity.kt` currently replaces Wi-Fi results on each scan.
- `startBluetoothScanNow()` clears `bluetoothResults` and `bluetoothDevices` at each scan, so the activity does not retain session discoveries.
- The radar currently draws a central sweep dot, not a distinct phone marker.
- The existing device plot is explicitly synthetic and the detail dialog already discloses that bearing/distance are not supplied by Android.

### Required implementation
- Introduce one session-scoped Noted Points collection for both Wi-Fi and BLE devices.
- Retain previously discovered devices across repeated scans, including when absent from a later scan.
- Deduplicate by the best available stable identifier. Wi-Fi BSSID is the preferred key; BLE must avoid reading device address because current permission intent deliberately avoids address access. Use the strongest available non-address stable key and document limitations; do not mistake a per-process hash for a durable identity.
- On rediscovery, update current signal/details/freshness without creating a duplicate.
- Clearly distinguish a newly observed item from one retained from an earlier scan. Avoid claiming a retained item is currently present.
- Add a compact Noted Points list below the radar, with Copy at the top. The radar remains the dominant visual.
- Copy a readable text export containing kind, display name, RSSI, and current/last-observed context; use Android clipboard service and a short confirmation.
- Clear session collection when the activity closes/destroys. Do not persist it.
- Draw a distinct phone marker at the exact radar centre; keep sweep behind/around it.
- Keep Near / Medium / Far qualitative labels only if thresholds are transparent and RSSI-derived. No metre values or vertical sign.
- Keep one Start Scan action and Wi-Fi/BLE selectors.
- Preserve current permission, throttle, timeout, foreground, and cached-result behaviours.

### Stage 1 verification
- Add/update unit tests for stable-key/deduplication and session merge semantics where practical.
- Check Wi-Fi repeated scan merge, BLE repeated scan merge, no duplicate on rediscovery, retention when absent, latest RSSI update, Copy output, and session reset.
- Run relevant unit tests and Android build/CI.
- Source/CI verification is not physical-device verification. List device QA still required.

**Status:** Complete — implemented, unit-tested and APK-built on branch 006.

**Files changed:**
- `app/src/main/java/com/example/feature/settings/RfRadarActivity.kt`
- `app/src/main/java/com/example/feature/settings/RfRadarModels.kt`
- `app/src/main/java/com/example/feature/settings/RfRadarScreen.kt`
- `app/src/test/java/com/example/feature/settings/RfRadarSessionTest.kt` (new)

**Verification:** GitHub Actions run `1063` (commit `14b4691b2acd58fd9feeadc383b77865180eba9a`) passed. 636 unit-test cases, 0 failures, 0 errors; all 6 RF session tests passed. Vian World debug APK assembly and artifact upload succeeded. A prior full-suite attempt had one intermittent existing Reader resume-scroll assertion (expected 420, got 0); the rerun and final 636-test run both passed. No Reader source was changed for that failure.

**Remaining:** Physical-device QA for repeated scans, clipboard, foreground/background transitions and session cleanup.

## Stage 2 — Knitting Camera

### Current source observations
- `KnittingCameraScreen.kt` currently uses a large circular composition guide and generic-looking text/button layout.
- `KnittingCameraActivity.kt` already owns CameraX preview, image capture and analysis; it also already handles tap-to-focus, manual capture, condition-driven Auto Capture, torch, temporary photo review and save/discard/keep-working.
- Current frame analysis reports light, sharpness and motion/level information, but some estimates are not true focus or edge detection.

### Required implementation
- Keep the live preview almost full-screen; remove excess text and padding.
- Replace the circular composition guide with document-scanner-style corner framing markers. They are static framing references, not detected workpiece edges.
- Keep normal tap-to-focus and show a brief camera-style focus target at the tapped position if it can be added without interfering with CameraX metering.
- Preserve the user's planned Knitting Camera-specific button arrangement and existing controls; improve their visual hierarchy and compactness rather than substituting generic Android camera controls.
- Keep manual Capture immediately accessible.
- Keep Focus, explicitly armed condition-driven Auto Capture, Torch and whole-piece confirmation available in a compact Controls area; do not silently remove any control.
- Use short actionable status bubbles for supported conditions: tilt/level, lighting/glare, framing only where current analysis supports it, focus, sharpness and phone stability.
- Prioritize one correction at a time. Brief red/green state-change feedback only; no continuous flashing.
- Explain why Auto Capture is waiting with concise status, without paragraphs or bulky padding.
- If a measurement is unavailable/unreliable, report unavailable rather than passing it.
- Preserve existing review and save/discard workflow.

### Stage 2 verification
- Add/update focused UI/state tests where practical.
- Check guide geometry, focus tap pass-through, manual capture, Auto Capture arming and gate, torch, whole-piece confirmation, session maximum, review, save, discard and keep-working.
- Run relevant unit tests and Android build/CI.
- Device camera, focus and sensor QA remains required.

**Status:** Complete — implementation committed, focused feedback tests added, full CI unit-test job passed and debug APK assembled/uploaded.

**Files changed:**
- `app/src/main/java/com/example/feature/system_hub/KnittingCameraActivity.kt`
- `app/src/main/java/com/example/feature/system_hub/KnittingCameraModels.kt`
- `app/src/main/java/com/example/feature/system_hub/KnittingCameraScreen.kt`
- `app/src/main/java/com/example/feature/system_hub/KnittingCameraSensorTracker.kt`
- `app/src/test/java/com/example/feature/system_hub/KnittingCameraFeedbackTest.kt` (new; 14 focused tests)

**Implementation:** Replaced the circular guide with static scanner-style corner markers; preserved CameraX preview and tap-to-focus while adding a brief visual focus target; added one compact actionable feedback bubble with a brief readiness transition pulse; condensed the header/control spacing; kept Capture prominent and Focus, Auto Capture, Torch and whole-piece confirmation in the expandable Controls area. Added explicit unavailable level/motion sensor handling and made Auto Capture report when stability cannot be verified. No knitted-piece boundary detection was introduced. Capture, review, save/discard/keep-working and the existing session cap were not redesigned.

**Verification:** GitHub Actions run `47662042431` for commit `e1f97d5f2b500e6525872aab7c59ecc59d070301` completed successfully. The `Build and test Android modules` job passed, including the launcher/Firewall/host unit-test step, debug APK assembly and artifact uploads. The focused Knitting Camera feedback test file contains 14 test cases. The workflow uploaded `vian-world-debug` and `vian-world-unit-test-reports` artifacts. This is CI/source verification, not physical camera verification.

**Remaining:** Physical-device QA for preview framing, tap-to-focus target alignment, sensor availability messages, Auto Capture gating and session cap, torch, photo review, Save, Discard and Keep working.

## Stage 3 — Literader icon consistency

### Current source observations
- `FloatingMiniAppLauncherBubble.kt` currently uses the full-colour Literader launcher artwork for the folded Reader bubble; this is opposite to the latest decision.
- `FloatingWindowMiniAppsPickerActivity.kt` uses the Literader launcher drawable in a plain ImageView.
- The placed Sidebar element and Launcher Home Screen have separate rendering paths and must be traced before changing.
- The original Literader adaptive icon XML and foreground/background assets are available in the supplied Literader source archive; verify the actual repository resource equivalents before implementation.

### Required implementation
- Folded Reader bubble: simple grey book symbol centred inside existing circular bubble; preserve bubble size, accent border, touch/drag behaviour and accessibility description.
- Floating Window Mini-Apps picker: original Literader launcher artwork, untinted.
- Placed Sidebar Reader element: same Literader launcher artwork, untinted.
- Launcher Home Screen Reader element: same Literader launcher artwork, untinted through the Sidebar home-element provider.
- Unfolded Reader top bar: no app icon.
- Reuse one shared resource/rendering helper if that is the smallest safe way to ensure consistent normal icon treatment. Preserve all other element icon paths.
- Never use a flattened square substitute if the adaptive mask cannot be reproduced. Retain current icon and document limitation instead.

### Stage 3 verification
- Trace each renderer and confirm it resolves the same source icon assets/layers.
- Add/update tests for resource selection where feasible.
- Run resource/build checks.
- Visual device verification is required for the adaptive silhouette and folded grey symbol.

**Status:** In progress — folded bubble now uses a dedicated grey book glyph; normal Reader renderers are being aligned on the existing original Literader artwork and colour handling.

**Files changed so far:**
- `app/src/main/res/drawable/ic_reader_folded_book.xml` (new)
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppLauncherBubble.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarAppsManager.kt`

**Renderer audit:** The picker already references `ic_literader_launcher` without tint. The placed Sidebar element references the same drawable through `ALL_FLOATING_WINDOWS` and its binder clears tint for `ebook_reader`. Launcher Home Screen obtains the Sidebar icon bitmap through `SidebarHomeElementProvider`; its call to `SidebarAppsManager.getIconBitmap` previously applied a white tint to all resource-backed system actions. That path now preserves the original Literader colours. The unfolded Reader top bar remains icon-free.

## Stage 4 — Reader Library, chapter list, reading behavior and floating Reader

### User-approved work items
- Reader Library / File Explorer: add a meaningful sort control for file/folder entries (separate from existing Recent-books sorting); reduce folder and Back-button spacing below the top bar without reducing touch targets below usable sizes.
- Chapter list: compact row vertical padding/margins and heading padding so more chapter rows fit.
- Reading layout: normalize excess paragraph separation so adjacent paragraphs have one blank line at most, while preserving intended paragraph boundaries and EPUB formatting semantics.
- Chapter navigation: ordinary Next/Previous chapter navigation must not offer an Undo action. Undo remains available for actual full-book jumps/seeks only; distinguish this from Tracker high-water progress undo and preserve that separate recovery action.
- Floating Reader unfold: trace the current unfold path and reduce avoidable setup or duplicate work without compromising Reader features or shared floating-window stability.
- Auto-scroll: opening the reading toolbar by a clean tap pauses active auto-scroll; explicit Play resumes it. Reorder controls to Play, decrease speed, current speed label/value, increase speed, close.
- Scroll-position jumps: trace chapter transition, scroll restoration, high-water Undo banner visibility/layout, deferred callbacks and progress persistence. Fix the race/re-layout source rather than masking it with an arbitrary delay.
- Chapter-edge navigation: verify and improve the 1-second hold-and-drag gesture. At the bottom edge, a deliberate short upward drag advances; at the top edge, a deliberate short downward drag goes back. It must not trigger during ordinary scrolling, selection, or a reversed/aborted gesture.
- Lightweight floating Reader: audit Reader-only allocations, rendering, background work, observers, handlers and cleanup. Reduce redundant work, not functionality. No unrelated mini-app changes.

### Current source findings
- Recent-books sorting already exists in `ReaderLibraryView.kt` (Opened / Title / Progress). File Explorer has its own filter/sort helper and needs a user-facing sort control.
- Standalone folder explorer currently puts a `← Library` button and Folder title in its top bar, while embedded mode has a compact breadcrumb. Root padding and Back button dimensions add vertical overhead.
- TOC chapter rows currently use 44dp minimum height, 2dp vertical margins and 10dp vertical padding; TOC card and heading also have generous vertical padding.
- Reading text uses raw chapter text directly. Trace the exact source of paragraph separation through EPUB/TXT parsing before normalizing; do not blindly collapse intentional line breaks.
- Auto-scroll is not paused in `setBottomToolbarVisible(true)`; the current speed control cycles speed in one button.
- A one-second edge hold-and-drag gesture is already implemented at chapter boundaries. Verify gesture interception and edge thresholds rather than assuming the feature is absent.
- The Undo banner currently represents Tracker high-water progress, not navigation-jump undo. No separate visible navigation undo implementation was found in the inspected reading view; verify surrounding floating Reader wrapper and jump flows before changing semantics.
- Chapter load uses posted scroll restoration and deferred layout callbacks. Progress persistence and chapter transitions require a race audit; avoid arbitrary timer-based fixes.

### Stage 4 verification
- File Explorer sort modes preserve folder navigation and filter behavior.
- Compact layout preserves accessible tap targets and increases visible rows.
- Paragraph normalization tests cover multiple blank lines, single line breaks, headings and list-like content.
- Toolbar appearance pauses auto-scroll; Play resumes at current speed.
- Speed controls appear in requested order and update persisted speed.
- Next/Previous chapter and TOC/jump navigation distinguish Undo semantics correctly.
- Regression tests cover rapid chapter changes, pending scroll restoration, banner show/hide and resume-position persistence.
- Edge gesture tests cover direction, boundary tolerance, hold duration, cancellation, text selection and ordinary scrolling.
- Run focused Reader tests, full unit suite, Android module build and CI artifact generation. Device QA remains separate.

### Stage 4 implementation and verification record
- In progress — source audit underway. Record exact files, test evidence, CI run and remaining device QA here.

- Inspect 005 Reader floating-window implementation and its tests before editing.
- Verify compact top bar and bottom toolbar; unfolded top bar remains icon-free.
- Verify selection popup actions: Bookmark, Share, Dictionary, Close.
- Bookmark must reuse the existing per-chapter bookmark record and selected reading position; do not store selected text or introduce a second bookmark type.
- Share must use Android's native share chooser.
- Dictionary must reuse the existing offline StarDict service and visibly report unavailable/disabled/no-match/error outcomes.
- Verify one-second chapter-edge hold gestures, including cancellation on release/reversal/ordinary scrolling/active text selection.
- Verify Reader lifecycle, fold/unfold and close behaviour without affecting Pomodoro or other mini-apps.
- Fix only demonstrable Reader-specific defects. If existing 005 implementation already passes inspection and tests, leave it unchanged.

### Stage 4 verification
- Run Reader and floating-window regression tests.
- Verify fold/unfold, toolbar, selection actions, bookmark reuse, share, dictionary outcomes, gesture cancellation and close cleanup.
- Verify no regressions in Pomodoro and other mini-app types.

**Status:** Not started.

## Stage 5 — Integrated regression

- Run all focused tests from Stages 1–4.
- Run full Android debug build and repository CI workflow.
- Inspect the final diff for scope creep and accidental changes to unrelated features.
- Update this temporary blueprint with exact files changed, test/build results, limitations and remaining physical-device QA.
- Do not claim device verification without a device run.

**Status:** Not started.

## Execution log

Stages 1 and 2 are implemented and CI-verified. Stage 3 is next. This file remains the task-specific working blueprint; update each stage after implementation and verification, and do not mark a stage complete until its checks pass.
