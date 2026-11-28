# Receipts Log — 100

Permanent audit trail for code changes, fixes, builds, and test verification.
Capped at 500 lines per file.

---

### Receipt 101 — Heavy Note Editor Typing Fix (IME Insets Focus Race & IMM Binding)
* Timestamp: 2026-11-07T11:03:00-08:00
* One-line summary of what was requested: Fix the inability to type into the actual floating Test Notes mini-app by repairing the WindowInsets focus race and IMM target binding on the Main IME bridge, while preserving Test A diagnostic mode and Phase 13.6 rendering updates.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Diagnosed root cause 1: In `ViewCompat.setOnApplyWindowInsetsListener`, when `activateEmbeddedEditorIme()` cleared `FLAG_NOT_FOCUSABLE`, the resulting window layout update triggered an insets dispatch while `imeVisible` was false. Because the window was already in focus, `isAwaitingWindowFocusForIme` was set to false, causing the insets listener to immediately re-arm `FLAG_NOT_FOCUSABLE` before Android's InputMethodManager could connect.
  - Repaired root cause 1: Added `isNoteEditorImeActive`, `isImeVisibleInInsets`, and `isAwaitingImeVisibility` state tracking. While `isNoteEditorImeActive` or `isAwaitingImeVisibility` is true, the insets listener preserves window focusability. Added `deactivateEmbeddedEditorIme()` which cleanly restores `FLAG_NOT_FOCUSABLE`, clears bridge focus, and hides soft input when the keyboard is confirmed dismissed (`!imeVisible` after being visible), or when the window hides (`onHide()`), or is destroyed (`onDestroy()`).
  - Diagnosed root cause 2: Android's `InputMethodManager` does not bind to off-screen / zero-alpha views unless verified attached with a valid window token and declared as the active served view.
  - Repaired root cause 2: In `triggerImeFocusOnBridge()`, verified `bridge.isAttachedToWindow` and `bridge.windowToken != null` before triggering IMM, deferring via `bridge.post` if not yet ready. Invoked `imm.viewClicked(bridge)` and `imm.restartInput(bridge)` before `imm.showSoftInput()`, and added `windowInsetsController?.show(WindowInsets.Type.ime())` on API 30+.
  - Preserved Heavy authoritative data model: Kept live text synchronization via `syncLiveTextToHeavy` and native `TextWatcher` without feedback loops.
  - Preserved Test A diagnostic mode and all Phase 13.6 timing/placeholder logic completely.
  - In `FloatingMiniAppFrameworkTest.kt`: Added `testNoteEditorImeFocusLockLifecycleAndSync()` and `testNoteEditorImeDeactivationOnHideAndDestroy()` validating focus-lock lifecycle, race prevention, bridge text sync, keyboard dismissal deactivation, and lifecycle clean-up on hide/destroy.
* How it was verified: local build only (`compile_applet` passed, 40/40 tests in `FloatingMiniAppFrameworkTest` passed, `FloatingMiniAppLogFilterTest` passed) — on-device claim only / not tested on physical hardware. Physical keyboard typing and character commit must be verified on a physical Android device.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical device verification required to confirm that soft keyboard opens and characters appear in the embedded Heavy Note editor upon tapping note content.

---

### Receipt 102 — Diagnose and Repair Note Launch Routing & Heavy Editor Touch Delivery
* Timestamp: 2026-11-07T12:41:40-08:00
* One-line summary of what was requested: Diagnose and repair unexpected Note mini-app launch routing (Problem A) and trace/repair complete 6-boundary touch delivery and IME handoff for the Heavy Note editor (Problem B) with evidence-first zero-PII logging, single IME authority, and automated tests.
* Exact files touched:
  - `app/src/main/java/com/example/core/FloatingMiniAppLogFilter.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarView.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarEditNavigator.kt`
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/SidebarEditActivity.kt`
  - `app/src/main/java/com/example/HybridGridEditActivity.kt`
  - `app/src/main/java/com/example/feature/element/ElementActionDispatcher.kt`
  - `app/src/main/java/com/example/feature/miniapps/MiniAppManager.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/heavy/page/HeavyPageHostManager.kt`
  - `app/src/main/java/com/example/feature/floating/TestNotesMiniApp.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Problem A Routing Diagnostics: Added zero-PII logging tagged `MiniAppLaunchRouting` and `ROUTING_DIAG` across the entire action and navigation chain:
    1. `SidebarView.kt`: `EDIT_BUTTON_CLICKED` with session, containerId, pageIndex, pageType.
    2. `SidebarEditNavigator.kt`: `NAVIGATE_TO_EDIT_SCREEN` logging target edit activity.
    3. `AddElementActivity.kt`: `ADD_ELEMENT_ACTIVITY_CREATED`, `ELEMENT_PICKER_ITEM_CLICKED` (distinguishing Note), `HANDLE_ELEMENT_SELECTED`, and `FINISH_WITH_ELEMENT_ID`.
    4. `SidebarEditActivity.kt` & `HybridGridEditActivity.kt`: `ON_ACTIVITY_RESULT` logging request, result, and added element ID.
    5. `ElementActionDispatcher.kt`: `ELEMENT_ACTION_PAGE_WINDOW` and `ELEMENT_ACTION_SYSTEM_ACTION` logging element clicks.
    6. `MiniAppManager.kt` & `FloatingMiniAppBridge.kt`: `MINI_APP_MANAGER_TOGGLE`, `BRIDGE_OPEN_MINI_APP`, and `BRIDGE_TOGGLE_MINI_APP` capturing caller stack traces (`class.method:line`).
    7. Updated `FloatingMiniAppLogFilter.kt` so `MiniAppLaunchRouting` is included in the "Floating Mini-apps" filter chip.
  - Problem B Touch Delivery & IME Architecture:
    1. Traced and logged all 6 touch boundaries:
       - Boundary 1 (`FloatingMiniAppWindow.kt` `rootCardView`): `TOUCH_BOUNDARY_1_MAIN_OVERLAY` on `dispatchTouchEvent`.
       - Boundary 2 (`FloatingMiniAppWindow.kt` `embeddedSurfaceView`): `TOUCH_BOUNDARY_2_MAIN_SURFACE_VIEW_DISPATCH` & `TOUCH_BOUNDARY_2_MAIN_SURFACE_VIEW_TOUCH`.
       - Boundary 3 (`HeavyPageHostManager.kt`): Added `"note"` to mini-app pageType list and logged `TOUCH_BOUNDARY_3_HEAVY_HOST_LIFECYCLE` when `host.setView()` completes.
       - Boundary 4 (`TestNotesMiniApp.kt` root layout): `TOUCH_BOUNDARY_4_HEAVY_ROOT_DISPATCH` & `TOUCH_BOUNDARY_4_HEAVY_ROOT_TOUCH`.
       - Boundary 5 (`TestNotesMiniApp.kt` `EmbeddedNoteEditText`): `TOUCH_BOUNDARY_5_HEAVY_EDITOR_DISPATCH`.
       - Boundary 6 (`TestNotesMiniApp.kt` `EmbeddedNoteEditText`): `TOUCH_BOUNDARY_6_HEAVY_EDITOR_TOUCH` on `ACTION_DOWN` and `ACTION_UP`.
    2. Focus Priming on `ACTION_DOWN`: Added early dispatch of `onEditorFocusedOrTouched()` on `ACTION_DOWN` so Main clears `FLAG_NOT_FOCUSABLE` before `ACTION_UP`, preventing touch-up timing drops.
    3. Architectural Cleanup: Removed competing `imm.showSoftInput(this)` and `windowInsetsController?.show` in Heavy inside windowless `SurfaceControlViewHost`. Main alone owns window focus and soft input activation.
    4. Preserved Test A diagnostic mode, Phase 13.6 rendering delay/placeholder code, and Phase 13.7 focus race fixes.
    5. Added unit tests in `FloatingMiniAppFrameworkTest.kt` verifying touch boundaries, `ACTION_DOWN` focus priming, and routing diagnostics filter tags.
* How it was verified: local build only (`compile_applet` passed, 42/42 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to observe log traces and test keyboard typing.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: On-device testing required to collect `ROUTING_DIAG` trace upon tapping Sidebar Edit and `TOUCH_BOUNDARY` trace upon tapping the Note editor.

---

### Receipt 103 — Phase 14.1 Controlled Heavy-Native IME Experiment
* Timestamp: 2026-11-07T14:34:00-08:00
* One-line summary of what was requested: Configure a controlled, reversible experiment to determine whether the Heavy process can directly own the active Android InputConnection through SurfaceControlViewHost by having Main act strictly as the Focus Carrier while Heavy requests focus and triggers soft input.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/floating/TestNotesMiniApp.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Added `FloatingMiniAppWindow.EXPERIMENT_HEAVY_NATIVE_IME` toggle (default `true` for live physical-device experiment).
  - In `FloatingMiniAppWindow.kt`: When `EXPERIMENT_HEAVY_NATIVE_IME` is `true`, `activateEmbeddedEditorIme` clears `FLAG_NOT_FOCUSABLE` and `FLAG_ALT_FOCUSABLE_IM` to arm window focus, but intentionally skips requesting focus on `imeBridgeEditText` and skips calling `triggerImeFocusOnBridge()`. Main acts strictly as the Focus Carrier window.
  - In `TestNotesMiniApp.kt`:
    1. On `ACTION_UP`, `EmbeddedNoteEditText` requests focus via `requestFocus()`, invokes `imm.viewClicked(this)` and `imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)`, and calls `windowInsetsController?.show(WindowInsets.Type.ime())` on API 30+.
    2. Emits structured diagnostic log `PHASE_14_1_HEAVY_SHOW_IME_ATTEMPT` logging `immClicked`, `showSoftResult`, `insetsResult`, `hasWinFocus`, and `tokenNull`.
    3. Wrapped `onCreateInputConnection()` in `InputConnectionWrapper` to log typing events (`commitText`, `setComposingText`, `finishComposingText`, `deleteSurroundingText`, `setSelection`) without capturing PII.
  - In `FloatingMiniAppFrameworkTest.kt`: Added `testPhase14HeavyNativeImeExperimentToggle` verifying the toggle state and window focus clearing. Maintained 100% test compatibility for existing bridge tests by scoping toggle overrides.
  - Reversibility: The experiment is 100% reversible by setting `FloatingMiniAppWindow.EXPERIMENT_HEAVY_NATIVE_IME = false` or reverting the 2 touched source files.
* How it was verified: local build only (`compile_applet` passed, 43/43 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to observe whether Gboard opens and whether Heavy's `InputConnection` is served.
* Any deviation from what was requested, and why: None.
* Known issue or follow-up needed: Physical on-device test required to check Log Keeper for `PHASE_14_1_HEAVY_SHOW_IME_ATTEMPT` and `INPUT_CONNECTION_CREATED` and observe keyboard typing.

---

### Receipt 104 — Complete Note Mini-App Rebuild (Main-Owned Native Editor)
* Timestamp: 2026-11-08T10:41:00-08:00
* One-line summary of what was requested: Complete rebuild of Note mini-app with Main-owned native EditText architecture, single authoritative editor, clean top bar, formatting popover, and preserved shared floating framework.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Rebuilt Note mini-app content container in `FloatingMiniAppWindow.kt`:
    1. Instantiated single authoritative multiline `EditText` (`noteEditText`) directly in Main's `contentContainer` for `"note"` and `"test_notes"`.
    2. Attached native IME and Gboard bindings directly to `noteEditText` under `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY`.
    3. Added `ACTION_DOWN` window focus clearance (`FLAG_NOT_FOCUSABLE` and `FLAG_ALT_FOCUSABLE_IM` cleared via `applyLayoutUpdate()`) with automatic soft input invocation.
    4. Enforced 16dp rounded card clipping, top-bar drag with touch-slop detection, double-tap maximize/restore, persistent normal bounds, 36dp launcher bubble, and bottom-right sticker controls `[ ×  —  ↘ ]`.
    5. Provided `48dp` bottom clearance padding in the editor to prevent any overlap with `[ ×  —  ↘ ]`.
    6. Cleaned top bar: Note icon, "Note" title, and single "Edit" button. Removed obsolete "Test A" button.
    7. Wired formatting popover (Font Size, Style, Wrap toggle, Line spacing) and actions (Undo, Redo, Clear) directly to the native editor and Main undo/redo stack (`undoStack`, `redoStack`), while continuing to sync with Heavy via IPC.
    8. Preserved `SurfaceView` and `SurfaceControlViewHost` attachment exclusively for non-Note embedded mini-apps (Reader, Speed Monitor, future PWAs).
    9. Pointed `imeBridgeEditText` to `noteEditText` so all existing test hooks and getters (`getImeBridgeEditTextForTesting()`) remain backward-compatible and functional.
  - Backups preserved in workspace: `TestNotesMiniApp.kt.phase14_bak`, `FloatingMiniAppWindow.kt.phase14_bak`.
* How it was verified: local build only (`compile_applet` passed, 43/43 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device verification required to observe native Gboard typing, word suggestions, and formatting updates.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device verification of Note editor typing, word suggestions, formatting popover, sleep/wake persistence, and discard on close.

---

### Receipt 105 — Main-Only Multi-Instance Note Mini-App Architecture
* Timestamp: 2026-11-09T03:17:00-08:00
* One-line summary of what was requested: Complete decoupling of Note mini-app from Heavy process and implementation of placement-identity driven multi-instance Note support.
* Exact files touched:
  - `app/src/main/java/com/example/feature/element/ElementPlacementHelper.kt`
  - `app/src/main/java/com/example/feature/element/ElementIdParser.kt`
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/feature/settings/ActionPickerActivity.kt`
  - `app/src/main/java/com/example/feature/element/ElementActionDispatcher.kt`
  - `app/src/main/java/com/example/feature/miniapps/MiniAppManager.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/core/ipc/HeavyProcessConnectionManager.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Placement-Identity Driven Multi-Instance Note Architecture:
    1. In `ElementPlacementHelper.kt`: Added `assignInstanceIfNote(id)` generating a unique, stable instance token (`system:test_notes:note_${timestamp}_${uuid}`) whenever a Note element is placed on the hybrid grid or handle layout.
    2. In `ElementIdParser.kt`: Updated `parseSystemAction` to match on `baseAction` (`test_notes`) while preserving the full action ID with instance token on `SidebarItem.SystemAction`.
    3. In `AddElementActivity.kt` and `ActionPickerActivity.kt`: Applied `assignInstanceIfNote` to return unique instance IDs on selection.
    4. In `ElementActionDispatcher.kt`: Intercepted Note actions (`test_notes` or `test_notes:<instanceId>`) and `PageWindow` actions to extract the placement `instanceId` and forward it to `MiniAppManager.toggleApp`.
    5. In `MiniAppManager.kt`: Added `instanceId: String? = null` parameter to `toggleApp`, delegating directly to `FloatingMiniAppBridge.toggleMiniApp(pageType, instanceId)`.
  - Zero Heavy Process Dependency for Note Mini-App:
    1. In `FloatingMiniAppBridge.kt`: Added `isMainOnlyMiniApp(appType)` returning true for `"note"` and `"test_notes"`.
    2. In `openMiniApp`: Bypasses `connectionManager.acquireConsumer` completely when `isMainOnlyMiniApp(appType)` is true.
    3. In `sleepMiniApp`: Skips Heavy snapshot request, IPC commands, and Heavy consumer release. Gathers snapshot from Main window (`getCurrentPayload()`), commits snapshot to `DurableMiniAppStore`, unregisters window, and displays launcher bubble.
    4. In `closeMiniApp`: Skips Heavy stop command and consumer release. Unregisters window and deletes/updates snapshot in Main.
    5. In `toggleMiniApp`: Supports `targetInstanceId`. When passed, finds the specific instance window/bubble/snapshot. Brings to front if already open but obscured; sleeps if focused; wakes if sleeping; opens if closed. Falls back to default `miniapp_test_notes` if no ID specified, preserving 100% backward compatibility for legacy Note placements.
    6. In `FloatingMiniAppWindow.kt`: Added `isMainOnlyApp()` helper. In `syncLiveTextToHeavy`, `sendNoteCommand`, `onShow`, and `onHide`, returns immediately without contacting Heavy. In `onAttach` and `onDetach`, avoids registering Heavy connection listener. In `onDestroy`, skips SurfaceView/package release and saves authoritative text directly to `DurableMiniAppStore`. Added `setNoteTextForTesting` helper.
    7. In `HeavyProcessConnectionManager.kt`: Added `getActiveConsumers(): Set<String>` method.
  - Test Suite & Verification:
    1. In `FloatingMiniAppFrameworkTest.kt`: Added `testMultiInstanceNoteIndependentWindowsAndPersistence`, `testMultiInstanceToggleRoutingAndFocusManagement`, `testZeroHeavyDependencyForNoteOperations`, and `testLegacyNoteRecoveryWithoutInstanceId`.
    2. Updated existing Heavy lifecycle tests (`testCloseReleasesInstanceAndSurfaceBeforeFinalConsumerDisconnect`, `testFoldPersistsSuccessfullyBeforeReleasingHeavy`) to use `appType = "reader"` to continue verifying the Heavy process fold/close contract for Heavy-hosted mini-apps.
    3. Executed `./gradlew :app:testDebugUnitTest --tests com.example.feature.floating.FloatingMiniAppFrameworkTest`: 47/47 tests passed (0 failures).
    4. Executed `compile_applet`: Succeeded cleanly.
* How it was verified: local build and JVM test suite only (`compile_applet` passed, 47/47 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to verify multiple simultaneous Note windows on screen, typing in both, folding one to a bubble, and tapping grid elements.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device testing following the On-Device Verification Guide below.

---

### Receipt 106 — Note Persistence Reliability Follow-up & Undo/Redo Restoration
* Timestamp: 2026-11-09T10:24:00-08:00
* One-line summary of what was requested: Implement continuous debounced persistence, fold/close synchronous flushing, stale-write protection, and persistent undo/redo history restoration for the Main-only multi-instance Note mini-app.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/NotePersistenceCoordinator.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Created `NotePersistenceCoordinator.kt`:
    1. Encapsulated continuous saving, debouncing, undo/redo history, and lifecycle flushing for each Note instance (`instanceId`).
    2. Scheduled 400ms debounce (`scheduleDebouncedSave`) using `Handler` posting to a single-threaded background executor (`NotePersistenceWorker`) to offload JSON encoding and file write operations from the UI thread.
    3. Implemented synchronous immediate flush (`flushPendingSave`) for lifecycle transitions.
    4. Implemented monotonic sequence counter (`saveSequence: AtomicLong` and `latestCommittedSequence: AtomicLong`) ensuring stale background write runnables are skipped if a newer sequence has already committed.
    5. Implemented bounded undo/redo stacks (`MAX_HISTORY = 50`) with `serializeHistory` and `deserializeHistory` using `JSONArray`.
    6. Protected undo stack during programmatic state restoration (`isRestoringState`) and during undo/redo actions (`isPerformingUndoRedo`).
  - Integrated into `FloatingMiniAppWindow.kt`:
    1. Replaced local history stacks with delegation to `notePersistence`.
    2. In `setupNoteContentView`: Restored undo and redo stacks from `savedSnapshot` via `notePersistence.restoreHistoryFromSnapshot()`, updated initial state snapshot, and guarded `setText` with `isRestoringState`.
    3. In `TextWatcher.onTextChanged`: Protected against programmatic restoration, pushed undo state, updated snapshot, and called `scheduleDebouncedSave()`.
    4. In `updateNoteEditorText`: Pushed undo state when called as a direct edit, updated snapshot, and scheduled debounced save.
    5. In `dispatchFormatCommand`: Updated snapshot and scheduled debounced save on font size/style/wrap/spacing changes.
    6. In `getCurrentPayload()`: Included `KEY_UNDO_HISTORY` and `KEY_REDO_HISTORY` in the payload map for Main-only apps.
    7. In `flushPendingSave()`: Updated snapshot and synchronously committed state.
    8. In `onHide()` and `onDestroy()`: Called `flushPendingSave()` before window teardown.
    9. Added testing helpers (`getUndoStackForTesting()`, `getRedoStackForTesting()`, `performUndoForTesting()`, `performRedoForTesting()`, `clearContentForTesting()`, `flushPendingSaveForTesting()`).
  - Integrated into `FloatingMiniAppBridge.kt`:
    1. In `sleepMiniApp`: Called `window?.flushPendingSave()` before taking the snapshot and unregistering the window.
    2. In `closeMiniApp`: If `!deleteDurable`, called `window?.flushPendingSave()` before marking the state closed.
  - Tested in `FloatingMiniAppFrameworkTest.kt`:
    1. Added `testNoteDebouncedPersistenceAndFlushing()` verifying typing, flushing, sleep flush, and wake restoration.
    2. Added `testNoteUndoRedoHistoryRestoration()` verifying multi-state typing, undo, sleep/wake serialization across window reconstruction, and redo in the woken window.
    3. Added `testNoteMultilineAndSpecialCharactersHistorySerialization()` verifying complex multiline, quotes, JSON, and unicode emoji escaping.
    4. Added `testNoteStaleWriteProtection()` verifying stale sequence rejection.
    5. Added `testNoteLegacySnapshotWithoutHistoryLoadsGracefully()` verifying zero-crash backward compatibility.
    6. Executed JVM tests: 52/52 tests in `FloatingMiniAppFrameworkTest` passed cleanly.
  - Verification:
    - `compile_applet` succeeded cleanly.
* How it was verified: local build and JVM unit test suite only (`compile_applet` passed, 52/52 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to verify real-time debounced file writes and undo/redo across fold/wake cycles.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device testing following the On-Device Verification Guide below.

---

### Receipt 107 — Phase 14.5 Serialize Note Persistence & Safe Lifecycle Flush
* Timestamp: 2026-11-09T13:29:30-08:00
* One-line summary of what was requested: Fix race conditions by serializing commits per Note instance, make lifecycle flushing safe from main-thread disk I/O, remove redundant synchronous flush from Clear, and add deterministic tests.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/NotePersistenceCoordinator.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/main/java/com/example/feature/floating/DurableMiniAppStore.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Serialized Writes Per Note Instance:
    1. In `NotePersistenceCoordinator.kt`: Added `instanceCommitLock` obtained via companion `ConcurrentHashMap<String, Any>` (`getInstanceLock(instanceId)`).
    2. Wrapped the entire `commitSave` execution (stale check, snapshot loading, payload merge, and file writing) in `synchronized(instanceCommitLock)`.
    3. Guarantees that validation and write operations are strictly atomic per Note instance, preventing an older debounced save from overwriting a newer flush, while keeping different Note instances completely unblocked from one another.
  - Safe Lifecycle Flushing Without Main-Thread Disk I/O:
    1. In `flushPendingSave(timeoutMs = DEFAULT_FLUSH_TIMEOUT_MS)`: Canceled pending debounced callbacks. If called on the main thread, offloaded `commitSave` execution to `backgroundExecutor.submit(Callable { ... })` and waited safely via `future.get(timeoutMs, TimeUnit.MILLISECONDS)`.
    2. Configured `DEFAULT_FLUSH_TIMEOUT_MS = 2000L` with explicit `TimeoutException` handling, logging `NOTE_PERSIST_FLUSH_TIMEOUT` and returning `false`.
    3. In `FloatingMiniAppBridge.kt`: Handled write failures explicitly in `sleepMiniApp`. Checked `saveOk`, logged `DURABLE_SAVE_FAILURE`, and aborted the fold transaction if persistence failed, preventing ghost/empty recovery bubbles.
  - Call Site Review & Clear Optimization:
    1. In `prepareClear()`: Removed synchronous `flushPendingSave()`. Pushed pre-clear state to undo stack, updated latest text to `""`, and called `scheduleDebouncedSave()`.
    2. Maintained undoability of Clear and avoided main-thread blocking during user interface interaction.
  - Unit Test Verification:
    1. Added `testOlderBackgroundSaveRacingWithNewerFlush()` in `FloatingMiniAppFrameworkTest.kt` verifying older debounced writes are rejected when superseded by newer flushes.
    2. Added `testMultipleConcurrentSaveRequestsForSameNoteSerialized()` verifying thread safety and consistency across multiple concurrent writes.
    3. Added `testIndependentSavesForDifferentNoteInstancesDoNotBlock()` verifying independent commit locks and isolation between distinct Notes.
    4. Added `testPendingDebounceSupersededByLifecycleFlush()` verifying immediate supersede semantics on fold.
    5. Added `testLifecycleFlushWaitsForLatestCommittedStateWithoutMainThreadDiskIo()` verifying background offloading and bounded completion.
    6. Added `testFailedWritesReportedAsFailures()` verifying explicit failure reporting.
    7. Added `testNoUnnecessarySynchronousFlushDuringClear()` verifying debounced persistence and full undoability for Clear.
    8. Executed JVM tests: 59/59 tests in `FloatingMiniAppFrameworkTest` passed cleanly.
  - Build Verification:
    - Executed `compile_applet`: Succeeded cleanly.
* How it was verified: local build and JVM unit test suite only (`compile_applet` passed, 59/59 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to verify real-time typing, background writes, and UI responsiveness.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device testing following the On-Device Verification Guide below.

---

### Receipt 108 — Phase 14.6 Authoritative, Non-Blocking Note Lifecycle Flush
* Timestamp: 2026-11-10T09:32:00-08:00
* One-line summary of what was requested: Make Note persistence coordinator flush authoritative and non-blocking, eliminate duplicate persistence paths in bridge and window destroy, isolate Note instances via cached thread pool, and add 12 deterministic unit tests.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/NotePersistenceCoordinator.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Lifecycle Flush Authority & Duplicate Elimination:
    1. In `FloatingMiniAppBridge.kt`: Removed secondary `durableStore.saveSnapshot()` write from `sleepMiniApp`. In Main-only apps, `NotePersistenceCoordinator` is the single authority for state and content persistence.
    2. In `FloatingMiniAppWindow.kt`: Prevented duplicate `durableStore.updatePayload(...)` in `onDestroy()` for Main-only apps (`!isMainOnlyApp()`), eliminating uncoordinated disk overwrites on window tear-down.
    3. In `NotePersistenceCoordinator.kt`: Added `targetState: MiniAppState?` parameter to `flushPendingSave` and `flushPendingSaveAsync`. Transitions to `MiniAppState.SLEEPING` and `MiniAppState.CLOSED` commit in one atomic snapshot write.
  - Non-Blocking Asynchronous UI Lifecycle Flush:
    1. In `NotePersistenceCoordinator.kt`: Added `flushPendingSaveAsync(timeoutMs = DEFAULT_FLUSH_TIMEOUT_MS, targetState = null, onComplete: (Boolean) -> Unit)`. Offloads disk writes completely to `backgroundExecutor`, posts completion to `mainHandler` on the Android UI thread, and sets a timeout callback that cancels late completions.
    2. In `FloatingMiniAppWindow.kt`: Added `flushPendingSaveAsync(timeoutMs, targetState, onComplete)`.
    3. In `FloatingMiniAppBridge.kt`: Updated `sleepMiniApp(instanceId, onComplete)` to use `window.flushPendingSaveAsync(targetState = MiniAppState.SLEEPING)`. If successful: unregisters window, displays launcher bubble, and logs `FOLD_TRANSACTION_COMPLETE`. If failed: keeps window active and logs `FOLD_TRANSACTION_ABORTED`.
    4. In `FloatingMiniAppBridge.kt`: Updated `closeMiniApp(instanceId, deleteDurable, onComplete)` to use `window.flushPendingSaveAsync(targetState = MiniAppState.CLOSED)` when `!deleteDurable`. If `deleteDurable`: deletes snapshot immediately and unregisters window.
  - Thread Pool Isolation Across Multiple Note Instances:
    1. In `NotePersistenceCoordinator.kt`: Replaced single-thread executor with `Executors.newCachedThreadPool` using daemon worker threads (`NotePersistenceWorker`).
    2. Maintained strict per-instance commit serialization via `synchronized(getInstanceLock(instanceId))` so distinct Note instances do not head-of-line block each other during debounced or lifecycle writes.
  - Deterministic Test Suite (12 Scenarios):
    1. `testPhase146NonBlockingFoldTransactionCompletesOnSuccess()`
    2. `testPhase146FoldAbortsAndKeepsWindowOnFailedFlush()`
    3. `testPhase146NonBlockingCloseRetainsStateOnSuccess()`
    4. `testPhase146CloseWithDeleteDurablePurgesImmediately()`
    5. `testPhase146SingleAuthorityCoordinatorEliminatesDuplicateWrites()`
    6. `testPhase146LateCompletionAfterTimeoutIgnored()`
    7. `testPhase146MultiInstanceThreadPoolIsolation()`
    8. `testPhase146PreservesUndoRedoHistoryAcrossAsyncFlush()`
    9. `testPhase146PreservesBoundsAcrossLifecycleTransitions()`
    10. `testPhase146ZeroHeavyInteractionDuringAsyncFlush()`
    11. `testPhase146StaleSequenceSupersededDuringAsyncFlush()`
    12. `testPhase146WindowOnDestroyDoesNotOverwriteAuthoritativeSnapshot()`
  - Verification:
    - Executed `./gradlew :app:testDebugUnitTest --tests com.example.feature.floating.FloatingMiniAppFrameworkTest`: 71/71 tests passed (0 failures).
    - Executed `compile_applet`: Succeeded cleanly.
* How it was verified: local build and JVM unit test suite only (`compile_applet` passed, 71/71 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to observe smooth, non-blocking folding and closing animations under load.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device testing following the On-Device Verification Guide below.

---

### Receipt 109 — Phase 14.6 Correction: Note Lifecycle Persistence & Teardown Idempotency
* Timestamp: 2026-11-10T12:12:00-08:00
* One-line summary of what was requested: Remove duplicate synchronous persistence during window teardown, implement operation generation authorization against late-commit races, make timeout handling deterministic via ScheduledExecutorService, and verify genuine asynchronous execution across 71 unit tests.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/NotePersistenceCoordinator.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/floating/DurableMiniAppStore.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Teardown Idempotency & Duplicate Elimination:
    1. In `FloatingMiniAppWindow.kt`: Removed duplicate synchronous `flushPendingSave()` calls from `onHide()` and `onDestroy()`.
    2. Replaced with idempotent check: `if (notePersistence.hasPendingEdits()) { notePersistence.scheduleDebouncedSave(0L) }`.
    3. Guarantees zero main-thread disk I/O and non-blocking teardown during window dismiss or activity teardown.
  - Operation Generation Authorization (`opGen`):
    1. In `NotePersistenceCoordinator.kt`: Added `currentOperationGeneration` (`AtomicLong`) and `activeOperationGeneration` (`AtomicLong`).
    2. Each lifecycle flush assigns a unique generation counter (`opGen`) to the target state transition (`SLEEPING` or `CLOSED`).
    3. On timeout or failure, `activeOperationGeneration.compareAndSet(opGen, 0L)` invalidates authorization.
    4. Evaluated authorization in `commitSave` right after snapshot loading and prior to state mutation. If invalidated, target state transition is discarded while updated text/formatting is safely preserved.
  - Deterministic Timeout Handling:
    1. In `NotePersistenceCoordinator.kt`: Replaced `mainHandler.postDelayed` with a daemon `ScheduledExecutorService` (`timeoutScheduler`).
    2. Guarantees deterministic timeout firing regardless of Android UI looper queuing states or JVM unit test threading.
    3. Added `dispatchCallback` to invoke callbacks on the Android UI thread (`Looper.getMainLooper()`) when present.
  - Store Interceptability:
    1. In `DurableMiniAppStore.kt`: Marked `open fun loadSnapshot(instanceId: String): MiniAppRecoverySnapshot?` to support test interceptors and subclass isolation alongside existing `open fun saveSnapshot`.
  - Genuine Asynchronous Concurrency Verification:
    1. In `FloatingMiniAppFrameworkTest.kt`: Converted Phase 14.6 test suite from synchronous test mode to real multi-threaded execution (`TEST_DISPATCH_IMMEDIATELY = false`).
    2. Verified timeout invalidation using `CountDownLatch`, simulated load latency, and latch synchronization.
    3. Ran `./gradlew :app:testDebugUnitTest --tests com.example.feature.floating.FloatingMiniAppFrameworkTest`: 71/71 tests passed (0 failures).
    4. Ran `compile_applet`: Succeeded cleanly.
* How it was verified: local build and JVM unit test suite only (`compile_applet` passed, 71/71 tests in `FloatingMiniAppFrameworkTest` passed) — on-device claim only / not tested on physical hardware. Physical on-device execution required to observe smooth folding and closing transitions without ANRs.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device testing following the On-Device Verification Guide below.


---

### Receipt 110
* Timestamp: 2026-11-11 18:48 UTC
* One-line summary of what was requested: Sidebar three combined updates: Fix Note floating-window keyboard dismissal, expand Android Settings shortcuts catalogue with search, and allow manual correction of Internet Speed Monitor daily data total.
* Exact files touched:
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarItem.kt`
  - `app/src/main/java/com/example/feature/element/ElementActionDispatcher.kt`
  - `app/src/main/java/com/example/feature/settings/ActionPickerActivity.kt`
  - `app/src/main/java/com/example/core/DailyDataUsageHelper.kt`
  - `app/src/main/java/com/example/feature/settings/NetSpeedSettingsScreen.kt`
  - `app/src/test/java/com/example/feature/floating/FloatingMiniAppFrameworkTest.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  1. Fix Note Floating-Window Keyboard Dismissal:
     - In `FloatingMiniAppWindow.kt`: Prevented transient layout/insets passes from prematurely deactivating the Note editor. Added `imeSessionToken: Long` session tracking to invalidate stale callbacks across activations.
     - Implemented `scheduleDebouncedImeDismissCheck(source: String)` with `IME_DISMISS_DEBOUNCE_MS = 250L`.
     - Inside the debounced runnable, performed double verification of insets (`ViewCompat.getRootWindowInsets`) and display frame visible geometry (`getWindowVisibleDisplayFrame`). If keyboard is still visible, the dismiss is rejected as transient.
     - In `cancelPendingImeDismissCheck()`: Clears pending callbacks from both `mainHandler` and `targetView`.
     - In `activateEmbeddedEditorIme()` and `onTouchEvent()`: Advances `imeSessionToken++` and cancels pending dismiss checks.
     - Added `isDraggingWindow` state protection to ensure window dragging or resizing cannot falsely deactivate the IME session.
  2. Expand Android Settings Shortcuts Catalogue:
     - In `SidebarItem.kt`: Expanded `ALL_SETTINGS_SHORTCUTS` from 11 to 39 items covering all system settings categories (Network/Wi-Fi, Bluetooth, Mobile Network, Data Usage, Hotspot, Airplane Mode, VPN, NFC, Cast, Display, Night Light, Wallpaper, Sound, DND, Notifications, Apps, Default Apps, Permission Manager, Battery, Storage, Security, Privacy, Biometrics, Accounts, Languages, Keyboard/Input, Backup, Accessibility, Developer Options, Device Info, System Update, etc.). Preserved original 11 action IDs with zero breaking changes.
     - In `ElementActionDispatcher.kt`: Implemented explicit and intent-based mappings with API level checks and a safe fallback to `Settings.ACTION_SETTINGS` in a `catch` block to guarantee zero crashes across OEM skins.
     - In `ActionPickerActivity.kt`: Added a search bar with real-time text filter and keyword synonym matching (e.g., searching "internet" matches Wi-Fi/Mobile Data, "volume" matches Sound/DND).
  3. Internet Speed Monitor Daily Total Manual Correction:
     - In `DailyDataUsageHelper.kt`: Added `DailyCorrectionInfo`, `getTodayDataUsageBytes(context)` with transparent offset accumulation (`rawBytes + offset`), `setDailyDataUsageCorrection()`, `clearDailyDataUsageCorrection()`, `getCorrectionInfo()`, and `convertToBytes(value, unit)` supporting B, KB, MB, and GB. Ensured automatic expiration/reset across calendar day boundaries (`yyyy-MM-dd`).
     - In `NetSpeedSettingsScreen.kt`: Added "Overall Daily Data Total" section displaying current calculated daily total and manual adjustment badge. Provided an "Adjust" action opening a Material 3 dialog with numeric input, unit chips (B, KB, MB, GB), input validation, and a "Reset to Measured" button.
  4. Test Suite and Build Validation:
     - In `FloatingMiniAppFrameworkTest.kt`: Added 7 comprehensive regression tests covering transient insets rejection, confirmed keyboard dismissal, geometry change safety, stale callback invalidation, all 39 settings shortcuts parsing and dispatching, daily data usage manual correction/accumulation, and unit conversion/validation.
     - Ran Gradle unit tests: 78/78 tests passed in `FloatingMiniAppFrameworkTest`.
     - Ran `compile_applet`: Build succeeded cleanly.
* How it was verified: Local JVM unit test suite (78/78 tests passed in `FloatingMiniAppFrameworkTest`) and clean `compile_applet` compilation — on-device claim only / not tested on physical hardware. Physical on-device execution required to observe soft keyboard behavior with real Android IMEs and Settings intent dispatching across OEM ROMs.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed: Physical on-device verification of soft keyboard interactions and Settings intent launches.


---

### Receipt 103 — WireGuard Import Launch Crash & Launcher Target Placement

* Timestamp: 2026-11-23 (time not recorded)
* One-line summary of what was requested: Resolve the on-device WireGuard profile import crash before the Android document picker opens, and fix launcher Sidebar additions being inserted at the first/top row instead of their requested location.
* Exact files touched:
  - `app/src/main/java/com/example/App.kt`
  - `external/tracker-control-android/app/src/main/java/net/kollnig/missioncontrol/ActivityWireGuardProfiles.java`
  - `external/tracker-control-android/app/src/test/java/net/kollnig/missioncontrol/ActivityWireGuardProfilesThemeTest.java`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Launcher placement root cause: the host application's custom `AddElementBridge` delegate launched `AddElementActivity` directly and discarded `targetX`/`targetY`. This bypassed `MainActivity.showAddSidebarElementPicker()`, which owns `pendingSidebarElementPlacement`. The result handler therefore received no preferred cell and fell back to `findFirstEmptyCell()`, placing the new item at the first available cell.
  - Launcher repair: route the custom delegate through `activity.showAddSidebarElementPicker(targetX, targetY)`. This reuses the existing placement-aware path, preserves the selected coordinates, and retains the existing result flow.
  - WireGuard crash root cause: `ActivityWireGuardProfiles.onCreate()` called `getSupportActionBar().setTitle()` and `setDisplayHomeAsUpEnabled()` without ensuring that the effective host/library theme had created an AppCompat ActionBar. The device crash report showed the ActionBar was null at the first call, before the file picker could be launched.
  - WireGuard repair: when no decor ActionBar exists, install a local AppCompat `Toolbar` above the existing Compose profile screen and register it with `setSupportActionBar()`. Preserve the existing title and up-navigation behaviour. Do not change the global Firewall theme.
  - Test repair: retain the manifest theme assertion and add a Robolectric activity-creation test that asserts the runtime SupportActionBar exists and has the expected profile-management title. This tests the behaviour that the earlier theme-ID-only test missed.
  - The confirmed Firewall action ordering and disabled-VPN explanatory toast were reported working on the user's device and were not changed.
* How it was verified: GitHub source inspection established both root causes. Changes and a runtime regression test were committed to the working branch. CI/build/test results are pending at receipt creation; no physical-device verification of either repair has yet occurred.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed:
  - Confirm on-device that WireGuard profile management opens without crashing and that Import from file launches Android's system document picker.
  - Test selection, parsing, persistence and activation separately.
  - Confirm Sidebar elements added from desktop cells and every dock position land in the intended cell; test occupied targets and the no-coordinate add flow.
  - Re-run the full relevant GitHub Actions workflow and inspect the APK artifact before asking for device retest.


---

### Receipt 104 — WireGuard Regression Test Compile Fix

* Timestamp: 2026-11-23
* One-line summary of what was requested: Resolve the CI failure introduced by the new runtime ActionBar regression test.
* Exact files touched:
  - `external/tracker-control-android/app/src/test/java/net/kollnig/missioncontrol/ActivityWireGuardProfilesThemeTest.java`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - Inspected GitHub Actions run #451 and downloaded the failing job log.
  - The failure was a Java compile error in `ActivityWireGuardProfilesThemeTest`: `Robolectric.buildActivity(...)` was referenced without importing `org.robolectric.Robolectric`.
  - Added the missing explicit import. No test logic or production source was changed in this correction.
  - Commit for the import correction: `1eb953c8d982df3d91206b6e1745f5a490da6792`.
* How it was verified: GitHub source read-back confirms the missing import is present. A new full workflow run for this exact commit has not yet been observed/completed; no test pass or APK artifact is claimed.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed:
  - Confirm a new Actions run is triggered for commit `1eb953c8d982df3d91206b6e1745f5a490da6792`.
  - Inspect full CI result; if successful, verify APK artifact and checksum.
  - Continue physical-device QA for WireGuard import and launcher target placement.


---

### Receipt 105 — Folder Editor Multi-Add Session

* Timestamp: 2026-11-23
* One-line summary of what was requested: Allow the folder editor to add multiple child elements in one picker session while preserving the existing one-item Add Element flow for all other callers.
* Exact files touched:
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/SidebarEditActivity.kt`
  - `app/src/main/java/com/example/feature/element/ElementSelectionSession.kt`
  - `app/src/test/java/com/example/feature/element/ElementSelectionSessionTest.kt`
  - `receipts/RECEIPTS_100.md`
* What was actually done — factual, not persuasive:
  - The folder editor now launches Add Element with an explicit multi-select flag; the ordinary Sidebar editor does not set it.
  - In multi-select mode, each selected element is retained in the picker session and the toolbar exposes a Done action with the current selection count. Done returns the ordered ID list in one result; backing out cancels the session.
  - Selection state is restored across activity recreation.
  - The folder editor appends the returned batch in selection order and saves once. The previous single ELEMENT_ID result path remains as a compatibility fallback.
  - Non-folder callers retain the original immediate single-item return path.
* Verification:
  - Pending unit tests, CI and APK artifact verification at receipt creation.
  - Physical-device QA remains outstanding.
* Any deviation from what was requested, and why: None.
* Any known issue or follow-up needed:
  - Verify repeated app/shortcut/widget/action selections remain in the picker until Done, and all children persist after returning to and reopening the folder.
  - Verify ordinary Sidebar Add still returns immediately after one selection.
  - Verify cancellation discards the unsubmitted batch without altering the folder.


### Receipt 105 — Verification Addendum (23 November 2026)

* GitHub Actions run: [#454](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/45081374709), attempt 2.
* Verification result:
  - `:launcher:testDebugUnitTest` passed.
  - `:firewall:testGithubDebugUnitTest` passed.
  - `:app:testDebugUnitTest` passed, including `ElementSelectionSessionTest`.
  - `:app:assembleDebug` passed.
  - APK artifact upload passed.
* The first attempt failed because Maven Central returned HTTP 429 while Robolectric fetched `android-all-instrumented`; 17 Robolectric tests failed on artifact download. The failed job was rerun and all test/build steps passed on attempt 2.
* Artifact: `vian-world-debug`, ID `14777536801`, ZIP size 51,774,225 bytes.
* Extracted APK: 58,914,834 bytes.
* APK SHA-256: `c60f2afeae814d6d3cee725eb1bdbe147ae2baab414235a91fb564a7d9a751d1`.
* The APK was built from source implementation commit `28d1a9f9ed1c833d7cc38dbd2a9589ade06b12a3`.
* Physical-device QA has not been performed. Do not mark Stage 4 fully complete until the folder multi-add acceptance checks pass on-device; bundle pending Stage 1, 2 and 3 device checks as recorded in the staged work order.


---

### Receipt 106 — Folder Add Returns and Saves One Item Immediately

* Timestamp: 2026-11-23
* One-line summary of what was requested: Replace the folder-only multi-select/Done session with the app's existing immediate single-item Add Element flow.
* Exact files touched:
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/SidebarEditActivity.kt`
  - `app/src/main/java/com/example/feature/element/ElementSelectionSession.kt` (removed; no remaining callers)
  - `app/src/test/java/com/example/feature/element/ElementSelectionSessionTest.kt` (removed; tests covered the retired batch-session mechanism)
  - `receipts/RECEIPTS_100.md`
* What was actually done:
  - Removed the folder multi-select extra, selection accumulator, saved-state selection restoration, and Done button from AddElementActivity. The picker now consistently completes through its existing single `ELEMENT_ID` result contract.
  - Removed the folder editor's `MULTI_SELECT` launch flag. Selecting an App, Shortcut, Intent, Widget, Popup Widget, Folder, Link, Offline PWA, Android action, or other returned element now exits the Add Element flow after that one selection.
  - Simplified SidebarEditActivity's Add result handling to append the returned `ELEMENT_ID`, notify the inserted row, and call `saveIds()` immediately. The user can tap Add again for another item.
  - Left individual picker implementations and their established return/configuration flows unchanged. Hybrid Grid's direct-placement path remains in AddElementActivity and the dedicated picker paths; it is not routed through folder persistence.
  - Preserved the existing note-instance assignment in `finishWithId()`, popup-widget ID conversion, floating-trigger conversion, and folder auto-save behavior.
* Verification:
  - Source-level transformation checks confirmed each intended old block was found exactly once before replacement.
  - GitHub Actions verification is pending for the resulting commit; no passing build/test claim is made here.
  - Physical-device QA is pending.
* On-device QA required:
  1. Open a folder, tap Add, choose App, select one app; confirm the picker closes and the app appears in the folder editor immediately.
  2. Tap Add again and add a Shortcut, Intent, Widget, Popup Widget, Link, Offline PWA and an Android action; verify each selection returns immediately and each item appears once.
  3. Save/leave/reopen the folder and confirm every item persists.
  4. Cancel each picker without selecting; confirm no item is added.
  5. Verify widget configuration still completes before returning the widget ID.
  6. Verify normal Sidebar Add still returns after one selection.
  7. Verify Hybrid Grid App/PWA/Action direct-add still leaves its picker open and writes to the grid, and Widget Grid continuous-add behavior is unchanged.
* Known limitation: CI validates compilation and automated tests, not real picker interactions, Android widget configuration, or on-device persistence.


---

### Receipt 111 — Stage 5 Editor Controls and Shield System-App Corrections

* Timestamp: 2026-11-24
* One-line summary: Make grid editing explicit and collision-safe, and correct Shield's system-app default-deny and bulk-action scope.
* Exact files touched:
  - `app/src/main/java/com/example/SidebarEditActivity.kt`
  - `app/src/main/java/com/example/WidgetsGridEditActivity.kt`
  - `app/src/main/java/com/example/HybridGridEditActivity.kt`
  - `app/src/main/java/com/example/feature/sidebar/GridEditorLayoutPolicy.kt` (new)
  - `app/src/test/java/com/example/feature/sidebar/GridEditorLayoutPolicyTest.kt` (new)
  - `external/tracker-control-android/app/src/main/java/net/kollnig/missioncontrol/data/InternetPermissionPolicy.java`
  - `external/tracker-control-android/app/src/main/java/net/kollnig/missioncontrol/details/FirewallFragment.java`
  - `external/tracker-control-android/app/src/test/java/net/kollnig/missioncontrol/data/FirewallPolicyLogicTest.java`
  - `external/tracker-control-android/app/src/test/java/net/kollnig/missioncontrol/data/InternetPermissionPolicyTest.java`
  - `receipts/RECEIPTS_100.md`
* Implemented:
  - Sidebar list editor uses a dedicated drag grip; long-press drag on the full card is disabled so normal list scrolling remains available.
  - Widgets Grid and Hybrid Grid use a dedicated drag grip instead of making the whole card a drag surface. Normal card/empty-canvas swipes remain available for scrolling.
  - Both grid editors calculate effective widget spans from provider minimum dimensions, size the canvas from the occupied item extents with a minimum work area and trailing space, and draw matching row guides.
  - Added shared half-open rectangle geometry policy for move/resize bounds and overlap checks. Invalid moves/resizes are rejected, return to the previous geometry, and show concise feedback; valid operations persist through the existing callbacks.
  - Column reduction checks effective spans before changing the column count.
  - Shield automatic default-deny no longer exempts all system packages solely because they carry system flags. The app's own UID and explicitly critical Android/network identities remain exempt; shared-UID packages remain outside automatic reconciliation.
  - Shield bulk actions now target the currently visible, filtered/search-matched list, including system apps, rather than silently excluding system apps and acting on hidden rows. Shared-UID groups and protected identities are skipped for safety.
  - Added regression coverage for grid overlap/bounds/provider minimum spans/column fit, system-only policy ordering, and system-app default-deny eligibility.
* Verification:
  - GitHub API source transformations were checked for unique expected anchors before creating blobs.
  - Automated build/test verification is pending CI for the resulting commit; no passing build/test claim is made here.
  - Physical-device QA remains pending and must be bundled with the previously deferred Stage 1–4 checks.
* On-device QA required:
  1. Verify Sidebar drag starts only from the grip and normal vertical scrolling works.
  2. In Widgets Grid and Hybrid Grid, verify grip drag, resize handle, delete, folder edit, normal scrolling, and empty-canvas scrolling.
  3. Try valid moves/resizes, partial and full overlaps, edge-adjacent placements, and out-of-bounds placements; invalid operations must not persist.
  4. Verify tall layouts remain scrollable and the grid guides extend to the actual item extents.
  5. Attempt to reduce columns below an item's effective widget minimum; confirm the change is rejected and existing layout data remains unchanged.
  6. Verify app/container/page isolation, add/reload behavior, and save/reopen persistence for both grid editors.
  7. In Shield, inspect System-only and User-only filters, verify Direct → VPN → Blocked → Excluded order under each supported sort mode, and verify Block All affects only the currently visible eligible rows.
  8. Verify a non-critical system app without INTERNET permission is auto-blocked, while critical platform identities and shared-UID apps remain protected from automatic deny.
* Known limitations:
  - Absence of INTERNET permission is a technical proxy for no direct network access, not a semantic guarantee that the app is unneeded. OEM-specific dependencies still require device QA.
  - Shared-UID bulk targets are deliberately skipped rather than partially applying a UID-wide policy.
  - CI does not replace Android device testing.


---

### Receipt 112 — Folder Multi-Add, Three-Column Defaults & Sidebar Popup/Back UX

* Timestamp: 2026-11-24
* One-line summary: Add a folder-scoped multi-selection session, align Widgets/Hybrid grids to three-column defaults, and correct Sidebar/launcher popup and Back dismissal behaviour.
* Exact files touched:
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/SidebarEditActivity.kt`
  - `app/src/main/java/com/example/feature/sidebar/WidgetsGridPageView.kt`
  - `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
  - `app/src/main/java/com/example/WidgetsGridEditActivity.kt`
  - `app/src/main/java/com/example/HybridGridEditActivity.kt`
  - `app/src/main/java/com/example/feature/sidebar/AppsPageView.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarView.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarWindow.kt`
  - `app/src/main/java/com/example/feature/sidebar/SidebarWindowCoordinator.kt`
  - `launcher/src/main/kotlin/shura/home/helpers/SidebarBackDispatcher.kt`
  - `app/src/main/res/layout/item_sidebar_app.xml`
  - `launcher/src/main/kotlin/shura/home/activities/MainActivity.kt`
  - `receipts/RECEIPTS_100.md`
* Implemented:
  - Folder editing opens Add Element in a folder-scoped session. Each completed selection returns to the Add Element category screen; the selected count is shown and Done commits the ordered selection list to the folder editor.
  - Back/toolbar exit returns selected IDs as one result. Empty sessions return cancelled with no folder mutation. Selection order is preserved and duplicates are filtered in both the picker session and folder editor. Session IDs survive Activity recreation through saved instance state.
  - Ordinary Add Element retains its one-result contract. Hybrid Grid direct-add retains its existing placement path.
  - Apps retains its existing three-column default. Widgets Grid and Hybrid Grid page views and editors now use three columns only when no explicit saved column preference exists; saved/custom values remain authoritative.
  - Sidebar's default three-column width is 219dp; existing 155dp and 265dp fallbacks and saved width preferences remain intact. Sidebar icon maximum dimensions are 49dp and root padding is 8dp.
  - Sidebar folder popup placement chooses the side with available space and clamps its position to the visible display frame. Launcher folder Back closes the open launcher folder before other home-screen Back handling.
  - A launcher-module Back dispatcher asks the active Sidebar coordinator to close the overlay when Vian World is foreground; the coordinator hides any Sidebar-owned IME before the close animation. The Sidebar's own Back handler also hides its keyboard and closes in one action when the overlay owns key focus. Outside-touch dismissal and its keyboard-transition guard are retained.
  - Android launcher Home Screen grid sizing was not changed.
* Verification:
  - Source-level transformations were checked against unique expected anchors before writing.
  - GitHub Actions build/test verification is pending; no passing build/test claim is made here.
  - Physical-device QA for these new UX changes is pending. User has separately confirmed the Stage 5 grid-editor and Shield fixes work on-device.
* On-device QA required:
  1. In an Apps folder, add multiple Apps, Shortcuts, Intents, Widgets (including configuration), Popup Widgets, Links, Offline PWAs and Android actions without leaving Add Element; confirm order, count, duplicate prevention and save/reopen persistence.
  2. Cancel the folder picker without a selection and confirm no folder mutation. Confirm normal Sidebar Add still returns one item per selection and Hybrid Grid direct-add still behaves as before.
  3. Verify fresh Widgets Grid and Hybrid Grid pages default to three columns, while previously saved custom column counts remain unchanged.
  4. Verify icon size/padding and 219dp default width visually, including saved/custom width overrides and the 155dp/265dp fallbacks.
  5. Open folders near all four screen edges and confirm popup anchoring, horizontal side choice, and vertical clamping.
  6. Open a launcher folder and press Back; confirm only the folder closes. Open Sidebar with keyboard visible and press Back; confirm keyboard and Sidebar close together. Repeat with keyboard hidden.
  7. Confirm outside-touch dismissal, focus restoration, keyboard input, and Sidebar close animation still work.
* Known limitations:
  - CI does not verify real Android IME/overlay key delivery, widget-provider configuration, popup geometry across OEM display cutouts/insets, or persistence on a physical device.
  - The launcher Back bridge is effective while Vian World is the foreground launcher Activity. Android does not deliver system Back to a non-focusable overlay displayed over another app; global interception there would require changing overlay focus behaviour or adding an AccessibilityService, neither of which is included.
  - Existing saved four-column settings are intentionally preserved; three columns is the default for pages without an explicit stored value.


---

### Receipt 113 — Dictionary & Translation Master Switches; ML Kit Runtime Deferred

* Timestamp: 2026-11-27
* One-line summary: Consolidate Dictionary and Translation controls into one settings page, gate both entry-point families with durable master switches, and remove ML Kit Translate/Language ID runtime payloads while preserving the disabled Translation settings/service shell.
* Exact files touched:
  - `app/build.gradle.kts`
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/java/com/example/App.kt`
  - `app/src/main/java/com/example/SettingsActivity.kt`
  - `app/src/main/java/com/example/feature/floating/FloatingMiniAppBridge.kt`
  - `app/src/main/java/com/example/feature/language/LanguageFeatureSettings.kt` (new)
  - `app/src/main/java/com/example/feature/language/TranslationMiniAppInstance.kt`
  - `app/src/main/java/com/example/feature/language/translation/TranslationEngineBackend.kt`
  - `app/src/main/java/com/example/feature/language/translation/TranslationModels.kt`
  - `app/src/main/java/com/example/feature/language/translation/TranslationService.kt`
  - `app/src/main/java/com/example/feature/selection/MeaningSelectionActivity.kt`
  - `app/src/main/java/com/example/feature/selection/SelectionPopupShell.kt`
  - `app/src/main/java/com/example/feature/selection/TranslateSelectionActivity.kt`
  - `app/src/main/java/com/example/feature/settings/AddElementActivity.kt`
  - `app/src/main/java/com/example/feature/settings/DictionarySettingsScreen.kt`
  - `app/src/main/java/com/example/feature/settings/TranslationSettingsActivity.kt`
  - `app/src/main/java/com/example/feature/settings/TranslationSettingsSectionReference.kt`
  - `app/src/test/java/com/example/feature/language/DictionaryMiniAppTest.kt`
  - `app/src/test/java/com/example/feature/language/TranslationUiAndSelectionTest.kt`
  - `app/src/test/java/com/example/feature/language/translation/TranslationBackendUnavailableTest.kt` (new)
  - `receipts/RECEIPTS_100.md`
* Implemented:
  - Replaced separate Dictionary and Translation Settings list entries with one Dictionary & Translation entry and one unified settings screen. The Translation section is at the bottom of that screen.
  - Dictionary master switch defaults ON; Translation master switch defaults OFF. Translation controls remain visible but disabled/greyed while Translation is off; language preferences and the service contract remain available for future engine restoration.
  - Master switches gate Android text-selection popup entry points and floating mini-app entry points. Disabling a feature closes its active popup/window while retaining its saved configuration. Dictionary individual dictionary enablement and priority state remain independent of the master switch.
  - Added durable cross-process feature state with a file lock and recoverable same-directory temp/backup rename protocol. The test verifies Translation state survives recreating the settings accessor.
  - Retained a safe Translation backend/service shell. If Translation is enabled without an engine, it reports that the engine is unavailable; it does not return fake translated text.
  - Removed ML Kit Translate and Language ID runtime dependencies from the app APK. OCR, QR and barcode placeholders were not changed.
  - Updated integration tests for the unified screen, switch persistence and entry-point gating. Fixed test fixture singleton leakage and corrected source-contract assertions to the actual retained Translation composable.
* Verification:
  - GitHub Actions run [#620, attempt 2](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/45905838628) passed: Launcher unit tests, Firewall unit tests, app unit tests, debug APK assembly and artifact upload. Commit: `12cd26fbd78b4f01eae8864f543b4d622d38a5b9`.
  - Downloaded and inspected the actual APK from artifact `vian-world-debug` (artifact ID `15159020009`). APK size: 59,720,319 bytes; SHA-256: `c50b8bde48d8f9eb3591cb23538350e6162bb2736a36433ef6beb45ad27c5adb`.
  - Compared with the successful baseline APK at commit `d2f1702`: 92,016,857 bytes before versus 59,720,319 bytes after, a reduction of 32,296,538 bytes (35.1%, approximately 30.8 MiB).
  - Inspected all 34 DEX files: no `com/google/mlkit`, `com.google.mlkit`, or internal ML Kit package strings found. Inspected native libraries: no `libtranslate_jni.so` or `liblanguage_id_l2c_jni.so` remains for any ABI. APK ZIP integrity check passed.
  - The baseline APK was independently confirmed to contain ML Kit DEX references and both native libraries across four ABIs, so the before/after comparison is concrete rather than inferred from Gradle declarations.
  - CI #620 attempt 1 had an external Maven fetch failure for Robolectric's `android-all-instrumented` artifact; retry attempt 2 passed without source changes.
* On-device QA required:
  1. Install the debug APK and confirm the Settings list contains exactly one Dictionary & Translation entry.
  2. Confirm Dictionary defaults ON and Translation defaults OFF; inspect the Translation section at the bottom and verify its controls are visibly disabled/greyed.
  3. With Dictionary OFF, verify the Android text-selection dictionary popup and Dictionary floating mini-app cannot open; verify an already-open Dictionary window closes and saved individual dictionary settings remain intact.
  4. Turn Dictionary back ON and verify normal dictionary popup and floating-window behaviour, including independent per-dictionary enablement and priorities.
  5. With Translation OFF, verify Translate text-selection and Translation floating-window entry points are blocked. Verify existing Translation UI state/preferences remain saved.
  6. Turn Translation ON deliberately and verify the UI clearly reports that the engine is unavailable; verify no crash and no fabricated translation output.
  7. Verify switch changes are observed across Main and `:heavy` processes, including after process recreation.
  8. Verify source/target language and Wi-Fi-only preferences remain retained while Translation is disabled.
* Known limitations:
  - Automated tests and APK inspection do not replace physical-device verification of Android component enablement, process-to-process state propagation, popup closure and floating-window lifecycle.
  - Translation is intentionally unavailable until a translation engine is restored in a later, separately approved task.
  - This branch is not merged to main. Device QA and release approval remain pending.


---

### Receipt 114 — Sidebar Device Runtime Repair Pass
* Timestamp: 2026-11-29
* One-line summary of what was requested: Repair the runtime regressions reported after the Track A APK test, using the supplied device log and the live Track A branch as the source of truth.
* Exact files touched:
  - `launcher/src/main/kotlin/shura/home/views/HomeScreenGrid.kt`
  - `app/src/main/java/com/example/feature/sidebar/HybridGridPageView.kt`
  - `app/src/main/java/com/example/feature/sidebar/HeavyPagePlaceholderView.kt`
  - `app/src/main/java/com/example/feature/sidebar/CompassPageView.kt`
  - `app/src/main/java/com/example/utils/AppTrackerHelper.kt`
  - `app/src/main/java/com/example/feature/sidebar/SchedulerPageView.kt`
  - `app/src/main/java/com/example/core/TriggerHandleView.kt`
  - `blueprint/BLUEPRINT.md`
  - `receipts/RECEIPTS_100.md`
* What was changed:
  - Floating Trigger taps now use the existing `ElementActionDispatcher` path, which delegates to `FloatingTriggerManager.handleSidebarTriggerItem()`; the old click branch incorrectly attempted to open a Sidebar container with the trigger target ID.
  - Heavy page placeholders no longer interpret every temporary Android view detachment as page unselection. Explicit Sidebar page callbacks and holder release still unselect and release consumers. On reattachment, a still-selected page resumes surface creation when the surface and Heavy connection are ready.
  - Compass now uses the same Heavy-to-Main `NAVIGATE_PAGE` action contract already used by App Tracker for horizontal page swipes. Vertical and compass interactions remain un-intercepted until a horizontal swipe crosses the existing touch-slop/direction threshold.
  - Launcher folder preview generation is now a second pass after normal app icons and shortcuts are resolved. The preview generator reads child drawables from the shared grid model, so database row ordering no longer produces an empty first preview.
  - Sidebar folder popup now uses the live Sidebar width and matching square grid-cell geometry rather than fixed 72dp cells. The popup is non-focusable and does not request IME interaction; its screen position is clamped to display bounds.
  - App Tracker expands the bounded UsageEvents lifecycle observation window to six hours and retains the existing fresh foreground observer; it does not use aggregate usage history as a live-process substitute. This broadens the manual Force Stop candidate list while preserving the explicit Android limitation: it is not a complete live-process inventory. Existing Stop All and Utilities → Force Stop Apps entry points and the manual App Info → user Force stop → Back flow remain unchanged.
  - Scheduler now logs page selection, collection start, initial Flow emission and cancellation state. This is diagnostic instrumentation; the supplied log showed successful page construction/embedding but did not prove a database failure.
  - TriggerHandleView now logs touch start/cancel, recognized tap/double-tap/long-press, mapped swipes and unmapped swipes. Gesture thresholds and action execution remain unchanged pending a device trace through the service callback.
* Verification:
  - Source-level replacements were checked for unique expected anchors before creating the commit.
  - Automated tests and GitHub Actions build have not yet run at the time this receipt was authored.
  - Physical-device verification has not been performed by ChatGPT. Required checks include Floating Trigger activation/deactivation, App Tracker candidate list and both manual sequence entry points, Compass page swipes, launcher folder previews before first open, Sidebar folder popup sizing and keyboard preservation, Scheduler first Flow emission/list rendering, and all handle gestures.
* Known limitations:
  - App Tracker remains best-effort recent-use discovery; Android does not expose a complete live background-process inventory to an ordinary app.
  - Scheduler and handle gestures have added diagnostics, not a confirmed behavioural root-cause fix. If either still fails on-device, collect the new tagged logs before changing behaviour.
  - No Track B imports, Translation/ML Kit changes, Firewall changes, merge to main, or release actions are included.
