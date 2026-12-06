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
- The supplied Literader archive contains adaptive foreground/background assets, but the integrated Vian World repository currently contains only `drawable/ic_literader_launcher.png`; no adaptive mipmap layers are present in this branch.

### Required implementation
- Folded Reader bubble: simple grey book symbol centred inside existing circular bubble; preserve bubble size, accent border, touch/drag behaviour and accessibility description.
- Floating Window Mini-Apps picker: original Literader launcher artwork, untinted.
- Placed Sidebar Reader element: same Literader launcher artwork, untinted.
- Launcher Home Screen Reader element: same Literader launcher artwork, untinted through the Sidebar home-element provider.
- Unfolded Reader top bar: no app icon.
- Reuse one shared resource/rendering helper if that is the smallest safe way to ensure consistent normal icon treatment. Preserve all other element icon paths.
- Keep the existing original Literader launcher artwork resource and its colours consistent across normal placements. Do not claim adaptive masking where the integrated resource is a single PNG; record the resource limitation for visual QA.

### Stage 3 verification
- Trace each renderer and confirm it resolves the same source icon assets/layers.
- Add/update tests for resource selection where feasible.
- Run resource/build checks.
- Visual device verification is required for the normal icon's crop/shape and folded grey symbol.

**Status:** Implementation complete — folded bubble uses a dedicated grey book glyph; normal Reader renderers consistently use the existing original Literader PNG artwork with its original colours. Integrated CI and device visual verification remain pending.

**Files changed so far:**
- `app/src/main/res/drawable/ic_reader_folded_book.xml` (new)
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppLauncherBubble.kt`
- `app/src/main/java/com/example/feature/sidebar/SidebarAppsManager.kt`

**Renderer audit:** The picker already references `ic_literader_launcher` without tint. The placed Sidebar element references the same drawable through `ALL_FLOATING_WINDOWS` and its binder clears tint for `ebook_reader`. Launcher Home Screen obtains the Sidebar icon bitmap through `SidebarHomeElementProvider`; its call to `SidebarAppsManager.getIconBitmap` previously applied a white tint to all resource-backed system actions. That path now preserves the original Literader colours. The unfolded Reader top bar remains icon-free.

## Stage 4 — Reader Library, chapter list, reading behavior and floating Reader

### User-approved work items
- Reader Library / File Explorer: sort folders and supported book files by name ascending, name descending, newest modification date or largest file size; keep folders grouped above files. Reduce folder and Back-button spacing below the top bar while retaining usable touch targets.
- Chapter list: compact row vertical padding/margins and heading padding so more chapter rows fit.
- Reading layout: use one newline between adjacent paragraphs instead of blank-line gaps, while retaining intentional single line breaks and paragraph boundaries.
- Chapter navigation Undo: use one shared Undo action for a deliberate direct jump greater than four chapters. It restores the pre-jump chapter/scroll position and, when a Tracker high-water update occurred from reading that destination, reverts that Tracker update too. No Undo is offered for jumps of four chapters or fewer, ordinary Next/Previous, or unrelated reading activity.
- Floating Reader unfold: reduce avoidable repeated work without compromising Reader features or shared floating-window stability.
- Auto-scroll: opening the reading toolbar pauses active auto-scroll; explicit Play resumes it. Order controls as Play, decrease speed, current speed value, increase speed, close.
- Scroll-position jumps: guard stale chapter restoration callbacks, investigate chapter transitions and resume persistence, and prevent the Undo banner from changing the reading viewport geometry.
- Chapter-edge navigation: retain the existing 1-second hold-and-drag gesture. At the bottom edge, a deliberate short upward drag advances; at the top edge, a deliberate short downward drag goes back. It must not trigger during ordinary scrolling, selection, release, reversal or a stale edge state.
- Lightweight floating Reader: audit Reader-only allocations, rendering, background work, observers, handlers and cleanup. Reduce redundant work, not functionality. No unrelated mini-app changes.

### Source audit findings
- Recent-books sorting already exists in `ReaderLibraryView.kt`; File Explorer previously had only natural name sorting and no visible sort control.
- Standalone folder explorer's top bar included a tall Back button and Folder action. Root padding and button padding were reduced.
- TOC chapter rows used 44dp minimum height, 2dp vertical margins and 10dp vertical padding; TOC card and heading also had generous vertical padding.
- EPUB paragraph tags were converted to double newlines by `EpubParser.htmlToCleanText`; Reader displayed raw chapter text. The view now normalizes runs of 2+ newline characters to one newline. TTS now splits on newline runs to preserve spoken paragraph progression.
- Auto-scroll previously continued when the reading toolbar appeared, and its speed control was one cycling button.
- A one-second edge hold-and-drag gesture already existed at chapter boundaries. Its direction, selection, release, reversal and edge checks are now isolated and testable.
- The existing Tracker high-water Undo banner is now the single shared Reader/Tracker Undo affordance. It is created only by a direct chapter jump whose absolute chapter-index delta is greater than four. Tracker updates are attached to that pending jump Undo; ordinary reading/progress updates do not create standalone Undo.
- Chapter load uses posted scroll restoration and deferred layout callbacks. A generation token now prevents stale callbacks from applying after a newer chapter load, including A→B→A navigation. Pending layout listeners and debounced progress saves are cancelled when a new chapter opens.
- The Tracker Undo banner is now overlaid on the reading viewport instead of participating in vertical layout, preventing its appearance/disappearance from shifting the reading content.
- Warm Reader resume previously reloaded the Library database on every unfold. Library resume now skips redundant reloads for 15 seconds and still refreshes on explicit library events or when stale.
- Auto-scroll is stopped when the floating Reader is hidden; TTS behavior is unchanged.

### Stage 4 verification
- File Explorer sort modes preserve folder grouping, natural ordering, filtering and directory navigation.
- Compact layout preserves touch targets and increases visible chapter rows.
- Paragraph normalization tests cover multiple blank lines and single line breaks.
- Toolbar appearance pauses auto-scroll; Play resumes it. Speed controls appear in the requested order and adjust in 0.5x steps.
- Chapter restore generation tests cover stale A→B→A callbacks.
- Edge gesture tests cover direction, boundary tolerance, 1-second hold and cancellation conditions.
- Tracker Undo banner parent is verified as an overlay, not a layout-flow child.
- Run focused Reader tests, full unit suite, Android module build and CI artifact generation. Device QA remains separate.

### Stage 4 implementation and verification record
- In progress — cold-start fallback to the most recent usable Recent book, shared >4-chapter Reader/Tracker Undo, and the three prior CI test corrections are implemented in source/tests. Full CI verification and physical-device QA remain outstanding.
- Files changed: `ReaderFolderBrowserView.kt`, `ReaderLibraryView.kt`, `ReaderReadingView.kt`, `ReaderMiniAppInstance.kt`, `ReaderMiniAppTest.kt`.
- Cold-start recovery: keep the last-active book as first choice; if its file is missing, try a valid snapshot book, then the Recent list in actual recency order and select the first entry whose EPUB binary exists. If no recent entry has a usable file, retain the existing re-import/library behavior. This is deliberately a file-validity fallback, not a blind Recent[0] open.
- Shared Undo: capture pre-jump chapter and live scroll position only for direct jumps with `abs(targetChapter - currentChapter) > 4`; retain that snapshot across a normal Next/Previous transition so a Tracker update caused by reading the destination can be attached. One Undo restores both states. Small direct jumps clear any previous Undo; ordinary navigation never creates one.
- Floating Reader lifecycle audit: existing warm instance retains its views and reading state across fold/unfold; release cleanup cancels jobs, stops auto-scroll/TTS and releases the rolling EPUB cache. Library refresh remains throttled on warm resume. No process move, redesign or feature removal was made.

## Stage 4 verification update — 7 December 2026

- Latest integrated CI run `47703034589` at commit `e3f3cdbe597e12da7a509d83c1696209e6f879d2` completed 652 tests with 2 failures: `ReaderArchitectureAndBackupTest.testPreventFalseNextProgressShortChapterCompletionAndResumeSeparation` and `ReaderMiniAppTest.toolbarPausesAutoScrollAndPlayResumesItWithRequestedControlOrder`.
- Because the unit-test task failed, debug APK assembly and artifact upload were skipped. Stage 4 is not CI-verified.
- The two failures remain under investigation; do not mark Stage 4 complete until the full suite passes.

## Stage 5 — Integrated regression

- Run all focused tests from Stages 1–4, including saved-book/recent fallback selection, >4-chapter shared Undo, paragraph newline normalization, and auto-scroll control order.
- Run full Android debug build and repository CI workflow.
- Inspect the final diff for scope creep and accidental changes to unrelated features.
- Update this temporary blueprint with exact files changed, test/build results, limitations and remaining physical-device QA.
- Do not claim device verification without a device run.

**Status:** Not started.

## Execution log

Stages 1 and 2 are implemented and CI-verified. Stage 3 implementation is complete pending integrated CI verification; Stage 4 is in progress. This file remains the task-specific working blueprint; update each stage after implementation and verification, and do not mark a stage complete until its checks pass.
