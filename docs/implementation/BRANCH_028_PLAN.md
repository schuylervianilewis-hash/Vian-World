# Branch 028 — Implementation Plan & Phase Gates

**Branch:** `feature/028-reader-sidebar-reliability-crash-fixes-20261221`  
**Branch number:** `028`  
**Base:** `feature/027-internet-pause-respects-trackercontrol-bypass-20261220`  
**Base commit:** `4a4c9c33fde1f724d97ee56fdd4378b25f7709a1`  
**Date:** 21 December 2026  
**Status:** In progress — plan committed before implementation.

## Operating rules

- GitHub branch 027 is the source baseline. Do not import unpushed Google AI Studio Sidebar/Map work into this repository.
- Work one phase at a time. After each phase: inspect the diff, run the narrowest relevant tests, check regressions, record exact results, then proceed.
- Do not merge to `main`. Do not rewrite older branches or renumber them.
- Do not modify credentials, signing keys, keystores, or secrets.
- Keep changes minimal and feature-preserving. No unrelated refactors.
- If a suspected cause is not confirmed by source, add diagnostics or obtain evidence before applying a speculative fix.
- CI can verify compilation/tests; it cannot prove physical-device behavior. Keep device QA explicitly pending until performed.

## Phase 0 — Baseline and branch hygiene

1. Reconfirm branch 027 head and branch 028 base.
2. Record the existing CI workflows and current source paths for each workstream.
3. Preserve all prior features and branch 027 Internet Pause behavior.
4. Keep this plan and the branch README current as phases complete.

**Gate:** branch 028 exists at the exact branch 027 head; branch README and main README directory are correct.

## Phase 1 — Reader retained fold/unfold and uninterrupted TTS

1. Trace every Reader fold entry point from UI action through bridge, manager, and window.
2. Route Reader fold/unfold through the existing retained-window presentation path, not the sleep/unregister/recreate path.
3. Compare the implementation directly with Lite Reader's `setFolded` behavior: keep the same root/view attached, switch presentation visibility, update existing window layout/bounds, and avoid rebuilding content.
4. Preserve TTS while folded. Do not stop playback service, release Reader resources, or restart speech on unfold.
5. Preserve current spoken position/highlight, chapter navigation, text selection, STT, and Reader recovery behavior.
6. Add focused tests for routing/state transitions and diagnostics where the current tests cannot observe lifecycle behavior.

**Gate:** targeted tests pass; diff proves all Reader fold triggers use retained presentation; no TTS-stop/release call is reachable from fold. Device latency/TTS continuity remains pending physical QA.

## Phase 2 — Sidebar Edit route audit and repair

1. Audit every edit route: app, shortcut/link, PWA, folder/nested folder, floating mini-app, and special element.
2. Trace item identity, editor intent extras, parse/validation, Save/Cancel, and result routing.
3. Find the shared failure if evidence supports one; otherwise fix only the failing route(s).
4. Add diagnostic events with editor type, source/container, item ID presence, parse/validation outcome, and result code without logging private content.
5. Preserve stable IDs, placement, launch configuration, runtime state, and transactional Save/Cancel behavior.

**Gate:** route-specific tests cover all editor types; Cancel/Back is non-mutating; Save changes only intended fields. Device crash reproduction still needs Logcat/device QA.

## Phase 3 — Add Element: Privacy & Security in gesture picker

1. Reconcile capability policy and UI filtering.
2. Make the dedicated Privacy & Security picker available in handle-gesture selection where allowed.
3. Preserve the existing picker, request code, and result contract; selecting an item must not execute it prematurely.
4. Keep floating-trigger restrictions and other capability exclusions intact.

**Gate:** policy/UI tests cover ordinary Add Element, handle gesture, floating trigger, folder, and grid destinations.

## Phase 4 — Launcher icon cache stability

1. Trace trim-memory callbacks, drawable cache ownership, adapter diff behavior, and resume submission.
2. Preserve app catalogue/metadata separately from drawable resources.
3. Keep drawable caching bounded and lazy-load visible rows; avoid unnecessary full eviction/rebinding on ordinary app switching.
4. Retain aggressive release under genuinely severe memory pressure.
5. Add diagnostics/tests for trim level, cache state, and visible icon reload behavior.

**Gate:** cache tests pass and memory remains bounded; device memory-pressure behavior pending device QA.

## Phase 5 — Shield Settings crash

1. Inspect every `activity_settings.xml` resource-qualified variant, themes, manifest, and layout inflation path.
2. Determine why runtime `ActivitySettings` receives a null `settings_container` despite the default layout containing it.
3. Fix the resource/theme/inset target mismatch; use a defensive null path only where it represents a legitimate supported layout, not to mask a wrong layout.
4. Preserve dedicated Shield task affinity, caller-preserving Back behavior, VPN profile, Firewall and Internet Pause state.

**Gate:** resource/layout tests and compile pass; launch/return and state preservation require device QA.

## Phase 6 — Backup import cancellation

1. Trace import coroutine ownership and fallback order for ZIP, Tracker TSV, and Moon+ formats.
2. Move long-running import to an Activity/ViewModel-owned scope appropriate to the intended lifecycle.
3. Preserve cancellation and never treat cancellation as malformed/unsupported input.
4. Attempt alternate formats only after genuine format-detection/parse failures.
5. Keep all three formats and existing backup compatibility.

**Gate:** tests cover all formats, malformed files, cancellation, and no fallback-after-cancel.

## Phase 7 — Symbol picker theme crash

1. Inspect all relevant theme parents, resource attributes, min/target SDK, and layout inflation context.
2. Resolve the missing `selectableItemBackgroundBorderless` attribute using a theme-compatible resource/inflation approach.
3. Keep picker appearance, click feedback, glyph data, and all symbol choices.

**Gate:** inflate the picker under every supported host theme; resource and unit tests pass.

## Phase 8 — Internet Pause and cross-feature regression

1. Re-run Internet Pause regression tests from branch 027.
2. Verify Direct and remote-routed apps remain blockable; explicit Bypass TrackerControl and shared-UID packages remain exempt.
3. Verify disabling Pause removes only the temporary overlay and preserves permanent settings.
4. Check Reader, Sidebar, Shield, launcher, backup, symbol picker, and Log Keeper interactions for regressions.

**Gate:** targeted tests pass; device network behavior remains pending until manually tested.

## Phase 9 — Preserve and verify existing feature commitments

1. Preserve on-demand TTS, STT, and Autofill; inspect startup isolation and avoid eager initialization.
2. Fix the known CI test-compilation failure and TTS startup isolation only after current source/CI evidence identifies the exact failure.
3. Preserve Security Vault Favorites and local bookmarks; add missing coverage only if source shows a gap.
4. Preserve text selection/context menu, Reader chapter navigation/recovery, and floating mini-app behavior.
5. Make only the minimal README feature documentation change after confirming the actual implemented features.

**Gate:** relevant tests and CI pass; no feature is claimed preserved solely from an unverified checklist.

## Phase 10 — Final CI, APK pipeline, and receipts

1. Run targeted tests after each phase, then full CI build/test workflow.
2. Inspect workflow logs for compilation failures and test execution, not just workflow conclusion.
3. Inspect APK artifact metadata/size and confirm the artifact corresponds to branch 028 head.
4. Record commit IDs, changed files, tests run, failures, deferred items, and device QA checklist in a numbered receipt.
5. Do not merge to main. Report exact verification and limitations.

**Gate:** all automated checks reported with evidence; device-only items clearly marked pending; README and receipt re-read from GitHub after saving.

## Explicitly out of scope

- Changes to Sidebar/Map projects in Google AI Studio.
- Unapproved refactors, UI redesigns, dependency upgrades, or branch merges.
- Changes to permanent TrackerControl preferences, routing, tracker rules, or permanent blocklist as part of Internet Pause work.
- Claims of device verification without a physical-device test.
