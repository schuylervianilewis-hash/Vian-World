# Work in Progress — RF Radar, Knitting Camera & Related UI Plan

**Status:** Temporary working plan — not an approved implementation checklist  
**Repository branch:** feature/rf-radar-camera-minimal-ui-20261205 (003)  
**Last source check:** 6 December 2026  
**Purpose:** Hold the current design decisions and implementation approach separately from the permanent to-do list and blueprint. This file is temporary and may be revised or retired when the work is implemented and verified.

> This is a working plan, not a completion record. Nothing described below should be treated as implemented or device-tested unless a later implementation receipt explicitly says so.

## Scope and boundaries

This plan covers RF Radar presentation and session history, a separate SIM/cellular information area, Knitting Camera feedback/framing, the Literader icon rendering investigation, and the remaining agreed Add Element/Folder flow work.

Widget Grid keeps its existing one-item-at-a-time selection behaviour. Floating Trigger remains a single-item association exception. No unrelated refactors or new features are included.

## RF Radar

### Radar presentation

- Keep the radar as the primary visual area.
- The exact centre of the radar represents the user's phone. Render a distinct phone marker at that centre.
- Keep Wi-Fi and Bluetooth selection controls and one Start Scan action.
- Device dots may be arranged around the phone marker, with compact approximate proximity tags.
- Use qualitative **Near / Medium / Far** proximity derived from received signal strength. Do not show invented metre distances.
- The current dot angle is synthetic, not a measured compass bearing. If retained as a visual arrangement, make clear that it is illustrative rather than a real direction reading.
- The user wants a rough physical-above/below indication using + or − above a dot. Ordinary Wi-Fi/Bluetooth scan data cannot determine whether another device is physically above or below the phone. If a rough visual estimate is still presented, label it unmistakably as approximate/illustrative and do not imply that Android measured altitude. Do not silently convert RSSI into a physical height measurement.

### Session-only Noted Points

- Add a Noted Points list below the radar; the radar remains visually dominant.
- Retain devices discovered during the current open scanner session even if they disappear from later scans.
- Deduplicate by the best stable identifier available and refresh the latest signal/details when rediscovered.
- Place a Copy action at the top of the list.
- Clear the list when RF Radar closes.
- Do not add persistent storage or background collection.
- Preserve existing scan throttling, cached-result reporting, foreground-only BLE scanning, permission checks and honest error states.

### Cellular / SIM information

Add a separate Cellular/SIM section rather than mixing cellular data into Wi-Fi/Bluetooth results. Show only information Android actually returns, such as:

- Active SIM slots and subscription/carrier identity where accessible.
- Network technology and service/registration state.
- Signal information where available.
- Serving and neighbouring cell information returned by Android, with stale/unavailable states made explicit.

Android access to cell information is permission-, API-, device- and carrier-dependent. Results may be cached or incomplete. A normal third-party app cannot promise a complete scan of all nearby carriers or towers. Do not label this as a full cellular network scanner. Check runtime permission behaviour and target-device support before implementation.

## Knitting Camera

### Preview and framing UI

- Move toward an almost-full-screen live preview with compact overlays.
- Replace the circular composition guide with document-scanner-style corner/framing markers.
- Keep normal tap-to-focus as the primary focus interaction.
- Optional manual reference points remain available: four corners for square/rectangular work, or four perimeter points plus centre for circular work.
- These points are user-selected framing references, not independent autofocus regions.
- Do not claim automatic knitted-piece boundary or corner detection unless a real detector is implemented and validated.

### Feedback

Use compact, actionable feedback bubbles for the conditions the camera can assess:

- Tilt/angle.
- Framing and relative size/distance.
- Lighting and glare.
- Focus.
- Sharpness and phone stability.

Show the most important correction first, with short guidance such as “Tilt left”, “Move closer”, “Add light”, or “Hold still”. Feedback should explain why Auto Capture is waiting. Use brief red/green flashes only when a condition changes state; avoid continuous flashing and keep the workpiece visible. If a sensor or estimate is unavailable or unreliable, show that state rather than treating it as passed.

### Preserve the existing capture workflow

- Preserve the current CameraX capture pipeline and original JPEG quality.
- Keep manual capture available even when autofocus fails or is uncertain.
- Preserve explicit Auto Capture arming and condition-driven capture; no fixed-interval burst loop.
- Preserve the short capture window and maximum of three successful captures per session.
- Add framing/tilt readiness gates only where supported by real sensor data or user-selected reference points.
- Preserve temporary session photos, review, Save to device, Discard and Keep working behaviour.
- Keep photos out of the Vian World ZIP backup and avoid creating a permanent in-app photo library.

## Literader icon

- Investigate using the standalone Literader adaptive icon XML and its foreground/background layers.
- Trace both the Add Element picker rendering and the placed Sidebar element renderer.
- The picker and placed element should show a consistent launcher-style squircle.
- If consistent adaptive rendering cannot be achieved, retain the current icon. Do not substitute a flattened square image.

## Add Element / Folder flow

Continue only the previously agreed scope:

- Keep immediate-add and child-picker-reopen behaviour for supported multi-add destinations.
- Keep Widget Grid as one item at a time.
- Keep Floating Trigger as a single-item association exception.
- Folder selections should update the open Folder editor provisionally; the existing Save commits them and Cancel/Back discards uncommitted changes.
- Preserve existing placement IDs, storage, destination filtering, duplicate prevention and process boundaries.
- Do not broaden this into a redesign of Add Element.

## Suggested implementation sequence

The work can be staged so each area can be built and checked independently:

1. RF Radar session history, Copy action, centre phone marker and honest approximate proximity presentation.
2. Cellular/SIM information as a separate permission-aware section, after checking Android API and target-device behaviour.
3. Knitting Camera framing and compact feedback UI while preserving the current capture/review engine.
4. Literader adaptive icon investigation and consistent rendering, only if both display locations can be supported.
5. Finish the Folder provisional-edit transaction and verify the agreed Add Element flows without changing Widget Grid's one-item behaviour.

## Verification expectations

For each implemented stage, record the exact files changed, build/CI result, runtime behaviour verified, limitations and outstanding device QA. Do not mark physical-device behaviour as verified based on source inspection or compilation alone.

**Current state:** Planning only. No implementation, build, or on-device QA is recorded by this file.
