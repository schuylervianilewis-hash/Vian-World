# Receipts Log — 114

Permanent audit trail for code changes, fixes, builds, and test verification.
Capped at 500 lines per file.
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

