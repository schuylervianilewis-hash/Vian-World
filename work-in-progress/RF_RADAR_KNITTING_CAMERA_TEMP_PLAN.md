# Work in Progress — RF Radar, Knitting Camera & Related UI Plan

**Status:** Temporary working plan — not an approved implementation checklist  
**Repository branch checked:** feature/floating-reader-pomodoro-20261206 (005)  
**Last source check:** 6 December 2026  
**Purpose:** Hold current design decisions and implementation approach separately from the permanent to-do list and blueprint. This file is temporary and may be revised or retired when the work is implemented and verified.

> This is a working plan, not a completion record. Nothing described below should be treated as implemented or device-tested unless a later implementation receipt explicitly says so.

## Scope and boundaries

This plan now covers only RF Radar presentation and session history, Knitting Camera feedback/framing, and Literader icon rendering. Cellular/SIM information is explicitly out of scope; it will be handled later through the Map module.

This is a planning document only. Do not merge these items into the permanent to-do list or blueprint as part of this update.

### Historical Add Element / Folder notes — superseded; do not implement from this section

The Folder-specific instruction below to return to the Folder editor after every selection is obsolete and inconsistent with the final unified Add Element flow. Mark this entire Add Element / Folder section as historical reference only. Do not treat it as outstanding work or use it to guide implementation. The current unified flow and its Folder transaction rules are already implemented on the active development line; remaining verification is separate device QA.

### Explicit Add Element destination exceptions

- **Launcher Home Screen:** keep its existing separate one-item result/placement flow. Do not force it into the repeated child-subpage flow.
- **Widget Grid:** keep its existing one-item-at-a-time picker flow.
- **Floating Trigger:** keep its existing single-item association flow.
- **Folder:** use the unified child-picker experience, but retain Folder editor-owned provisional changes and explicit Save/Cancel semantics described below.
- Other supported Sidebar grid destinations—including Sidebar Home Grid, Apps Grid and Hybrid Grid—should use the same ordinary multi-add experience.

No unrelated refactors or new features are included.

## RF Radar

### Radar presentation

- Keep the radar as the primary visual area.
- The exact centre of the radar represents the user's phone. Render a distinct phone marker at that exact centre.
- Keep Wi-Fi and Bluetooth selection controls and one Start Scan action.
- Device dots may be arranged around the phone marker, with compact approximate proximity tags.
- Use qualitative **Near / Medium / Far** proximity derived from received signal strength. Do not show invented metre distances.
- The current dot angle is synthetic, not a measured compass bearing. If retained as a visual arrangement, make clear that it is illustrative rather than a real direction reading.
- **Do not show any physical-above/below + or − indication.** Ordinary Wi-Fi/Bluetooth scan data cannot determine whether another device is physically above or below the phone. Do not derive a sign from RSSI, hash, screen position, or any other proxy. Reconsider this only if a genuine supported vertical measurement becomes available; otherwise omit the indication completely.

### Session-only Noted Points

- Add a Noted Points list below the radar; the radar remains visually dominant.
- Retain devices discovered during the current open scanner session even if they disappear from later scans.
- Deduplicate by the best stable identifier available and refresh the latest signal/details when rediscovered.
- Place a Copy action at the top of the list.
- Clear the list when RF Radar closes.
- Do not add persistent storage or background collection.
- Preserve existing scan throttling, cached-result reporting, foreground-only BLE scanning, permission checks and honest error states.

### Cellular / SIM information — out of scope

Do not implement Cellular/SIM information in this work. The user will add this capability later through the Map module.

## Knitting Camera

### Preview and framing UI

- Use an almost-full-screen live preview, keeping the workpiece visible and avoiding unnecessary text/padding.
- Replace the circular composition guide with document-scanner-style framing/corner markers.
- Keep normal tap-to-focus as the primary focus interaction, using a normal camera-style focus/target marker.
- Optional manual reference points may remain available: four corners for square/rectangular work, or four perimeter points plus centre for circular work.
- These points are user-selected framing references, not independent autofocus regions.
- Do not claim automatic knitted-piece boundary or corner detection unless a real detector is implemented and validated. Static guide marks must never be presented as detected workpiece edges.

### Feedback

Use compact, actionable feedback for conditions the camera and available sensors can actually assess:

- Tilt/angle.
- Lighting and glare.
- Framing and relative size/distance, only to the extent supported by the current analysis.
- Focus.
- Sharpness and phone stability.

Show the most important correction first, with short guidance such as “Tilt left”, “Move closer”, “Add light”, or “Hold still”. Keep status text concise and avoid explanatory paragraphs/padding in the camera view. Feedback should explain why Auto Capture is waiting. Use brief red/green flashes only when a condition changes state; avoid continuous flashing and keep the workpiece visible. If a sensor or estimate is unavailable or unreliable, show that state rather than treating it as passed.

### Preserve the existing capture workflow and features

- Preserve the existing CameraX preview/capture pipeline and original JPEG quality.
- Preserve normal tap-to-focus and manual capture.
- Preserve explicitly armed, condition-driven Auto Capture; do not replace it with a fixed-interval loop or continuous burst.
- Preserve the existing short capture window and maximum of three successful captures per session, subject to checking the current implementation before changing any threshold.
- Preserve existing sensor/analysis capabilities and do not invent corner detection or additional measurements.
- Preserve torch and other useful existing camera controls unless a specific control is deliberately relocated as part of the agreed compact UI.
- Preserve whole-piece confirmation, live analysis/status information, temporary photo review, Save to device, Discard and Keep working behaviour.
- Keep photos out of the Vian World ZIP backup and avoid creating a permanent in-app photo library.

## Literader icon

- For the folded floating Reader button, use a simple grey book symbol centred inside the existing bubble. Do not use the full-colour Literader launcher artwork in the folded bubble.
- Separately investigate using the standalone Literader adaptive icon XML and its foreground/background layers for the Add Element picker and placed Sidebar element.
- Trace both the Add Element picker rendering and the placed Sidebar element renderer.
- The picker and placed element should show a consistent launcher-style squircle.
- The adaptive icon mask is what creates the launcher silhouette; a flattened square image or ordinary ImageView does not automatically reproduce it.
- If consistent adaptive rendering cannot be achieved in both display locations, retain the current icon. Do not substitute a flattened square image.
- Verify both locations visually on device before calling the icon work complete.

## Add Element / Folder flow — historical reference only; superseded

Everything in this section records earlier planning and is not outstanding work. The Folder instruction to return to the Folder editor after each selection is specifically obsolete. Do not implement or reintroduce that behaviour. The final unified flow is already implemented on the active development line.

### Unified ordinary Add Element experience

The goal is one shared Add Element interaction model for ordinary supported Sidebar grid destinations—not separate picker implementations that merely look alike.

- Use the same root-to-child navigation pattern, selection behaviour, immediate placement/queueing rules, child-subpage retention/reopening behaviour, and error/cancel handling across supported ordinary Sidebar grid destinations.
- When the user opens an ordinary child subpage and selects an item, add that item immediately to the selected destination and keep the user on that same child subpage. The user can select more items from the same subpage without being sent back to the root Add Element page.
- Do not add a Save button to the root Add Element page or to ordinary child subpages. Selection is the add action for these destinations.
- Apply the same behaviour regardless of which supported Sidebar grid destination launched Add Element: Sidebar Home Grid, Apps Grid, and Hybrid Grid.
- The shared implementation should be a genuinely unified coordinator/flow, not duplicated destination-specific picker code with superficially matching UI. Destination-specific capabilities and persistence remain respected.
- Filter available element types and child pages according to the actual destination's capabilities. For example, do not offer full-size Android widgets in Apps Grid.
- Preserve the current destination, placement position/order, element identity, storage ownership, duplicate prevention, result contracts and Main/Heavy process boundaries. Do not silently route an item into a different grid or process.

### Folder editor transaction

Folder uses the same child-subpage selection experience, but Folder editor owns the final commit:

1. From the open Folder editor, open an Add Element child subpage.
2. Selecting an item adds it provisionally to the current Folder editing session.
3. Return to the Folder editor after that selection. Do not commit the Folder to persistent storage yet.
4. From the Folder editor, the user can open the same or another child subpage and add further items. Each child subpage uses the same selection model; it does not have its own Save button.
5. The user commits the pending Folder changes only by tapping **Save in the Folder editor**.
6. Cancel/Back out of the Folder editor without saving must discard all provisional changes from that edit session, including every item added through child subpages.
7. Reopening a child subpage must retain the current pending Folder session and must not lose or duplicate previously selected items.

Do not mistake “return to Folder editor after a selection” for “commit the Folder.” Returning is navigation; Save in the Folder editor is the commit boundary.

### Exceptions and compatibility

- Launcher Home Screen remains on its separate existing one-item flow; do not apply the repeated child-subpage behaviour to it.
- Widget Grid remains one item at a time.
- Floating Trigger remains a single-item association exception.
- Preserve existing IDs, storage, destination filtering, duplicate prevention, cancellation semantics and process boundaries.
- Do not broaden this into a redesign of Add Element or change unrelated picker categories.

### Required audit and verification

Before implementation, map every relevant caller and child picker, including Sidebar Home Grid, Apps Grid, Hybrid Grid, Folder, Launcher Home Screen, Widget Grid and Floating Trigger. Record each caller's destination identity, process, supported element types, selection result contract and persistence owner.

Verify these scenarios independently:

- Ordinary Sidebar grid: select multiple items from one child subpage without returning to root.
- Ordinary Sidebar grid: navigate between child subpages and continue adding without losing the destination.
- Apps Grid: unsupported element types (including full-size widgets) are not offered.
- Hybrid Grid and Sidebar Home Grid: same ordinary multi-add interaction and correct placement.
- Folder: add one item, return to Folder editor, reopen the child page, add another, then Save; both items persist exactly once.
- Folder: repeat the same sequence but Cancel/Back; no provisional item is persisted.
- Launcher Home Screen: existing one-item behaviour remains unchanged.
- Widget Grid: existing one-item behaviour remains unchanged.
- Floating Trigger: existing single-item association behaviour remains unchanged.
- Process boundaries, cancellation, duplicate prevention and placement ordering remain correct.

## Suggested implementation sequence

The work can be staged so each area can be built and checked independently:

1. RF Radar session history, Copy action, exact-centre phone marker and honest qualitative proximity presentation; explicitly omit physical + or −.
2. Knitting Camera framing and compact feedback UI while preserving the existing capture/review engine and all useful camera features.
3. Folded Reader bubble: replace the full-colour app artwork with a simple grey book symbol; separately investigate consistent adaptive-icon rendering in the Add Element picker and placed Sidebar element.

## Verification expectations

For each implemented stage, record the exact files changed, build/CI result, runtime behaviour verified, limitations and outstanding device QA. Do not mark physical-device behaviour as verified based on source inspection or compilation alone.

**Current state:** Planning only. Cellular/SIM and Add Element/Folder are out of scope for this plan. The Folder return-to-editor wording is retained only as explicitly superseded historical reference. This plan update does not implement any feature, run a build, or record on-device QA.
