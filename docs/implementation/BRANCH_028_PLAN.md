# Branch 028 — Implementation Plan & Phase Gates

**Branch:** `feature/028-reader-sidebar-reliability-crash-fixes-20261221`  
**Branch number:** `028`  
**Base:** `feature/027-internet-pause-respects-trackercontrol-bypass-20261220`  
**Base commit:** `4a4c9c33fde1f724d97ee56fdd4378b25f7709a1`  
**Date:** 21 December 2026  
**Status:** In progress — Phase 0 complete; Phase 1 and Phase 2 changes implemented; Phase 2 follow-up build exposed a Kotlin visibility error, now corrected; follow-up CI pending.

## Phase completion ledger

- **Phase 0:** complete — Branch 028, plan, branch README, and main README directory verified.
- **Phase 1:** retained Reader fold routing implemented; Launcher, Firewall, and Reader unit-test suites passed on CI run `50677143721`. Debug APK assembly was still running when Phase 2 work began; final artifact verification is deferred to Phase 10. Physical-device latency and TTS continuity remain pending.
- **Phase 2:** implementation and route policy tests in place; latest CI compile exposed a public/internal return-type visibility error, corrected in the current commit; follow-up CI pending.
- **Phase 3:** Privacy & Security gesture-picker capability correction is committed; focused CI verification pending.
- **Phases 4–10:** not started.

## Operating rules

- GitHub branch 027 is the source baseline. Do not import unpushed Google AI Studio Sidebar/Map work into this repository.
- Work one phase at a time. After each phase: inspect the diff, run the narrowest relevant tests, check regressions, record exact results, then proceed.
- Do not merge to `main`. Do not rewrite older branches or renumber them.
- Do not modify credentials, signing keys, keystores, or secrets.
- Keep changes minimal and feature-preserving. No unrelated refactors.
- If a suspected cause is not confirmed by source, add diagnostics or obtain evidence before applying a speculative fix.
- CI can verify compilation/tests; it cannot prove physical-device behavior. Keep device QA explicitly pending until performed.

## Cross-repository scope boundary

- The on-demand RHVoice TTS/STT, Autofill, Security Vault Favorites, and local bookmark implementation belongs to the separate repository `Vian-board-from-heliboard`, not this Vian-World app.
- That work is present on `fix/rhvoice-native-build` at documentation/receipt commit `7f7b422243e8d690957195c5f1e75c37b6929859`; GitHub Actions run `50661965659` passed. CHAT-0190 records the selective Autofill reconciliation: retain the newer branch's process isolation and generation-based authorization revocation; do not wholesale merge or blindly cherry-pick the older `feature/security-vault-autofill` branch.
- Branch 028 must not copy those features into Vian-World or modify the separate repository. Physical-device QA for the Vianboard work remains outstanding as recorded in CHAT-0190.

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
7. Preserve the existing 300 ms long-press drag gate: source comparison confirms Lite Reader uses the same 300 ms delay; do not change it to one second.

**Gate:** targeted Launcher, Firewall, and Reader unit-test suites passed on CI run #50677143721. Source review confirms both Reader fold entry points use retained presentation and no TTS-stop/release call is reachable from fold. CI run #50677143721 passed all unit-test suites but failed during universal debug APK packaging with `OutOfMemoryError: Java heap space` in `ApkFlinger`; this is tracked in Phase 10. The 2 GB Gradle heap is being raised to 4 GB. A one-worker experiment left the launcher test step running for more than ten minutes without advancing; that worker cap has been removed, restoring Gradle's default concurrency. Device latency/TTS continuity remains pending physical QA.

## Phase 2 — Sidebar Edit route audit and repair

**Source findings:** Hybrid Grid's ordinary-app Edit action incorrectly launched `FloatingMiniAppEditActivity`, which only accepts floating SystemAction IDs and immediately finished for app IDs. The corrected route uses `IconPickerActivity`; floating mini-apps retain their dedicated editor. `WidgetsGridPageView` also bypassed `EditNavigation` and called `context.startActivity` directly; it now uses the shared task-preserving launcher. The shared launch log records only whether expected extras are present. Floating mini-app and PWA early-rejection/load paths now log validation outcomes without raw IDs or private content.

1. Audit every edit route: app, shortcut/link, PWA, folder/nested folder, floating mini-app, and special element.
2. Trace item identity, editor intent extras, parse/validation, Save/Cancel, and result routing.
3. Find the shared failure if evidence supports one; otherwise fix only the failing route(s).
4. Add diagnostic events with editor type, source/container, item ID presence, parse/validation outcome, and result code without logging private content.
5. Preserve stable IDs, placement, launch configuration, runtime state, and transactional Save/Cancel behavior.
6. Route overlay-originated editors through `EditNavigation`; do not bypass shared task/back-stack handling.

**Gate:** route-policy tests pass; every grid editor uses shared navigation; missing extras and rejected parser results are diagnosable without private data. Cancel/Back and Save semantics still require device QA.

## Phase 3 — Add Element: Privacy & Security in gesture picker

**Implementation note:** the capability policy now exposes the dedicated Privacy & Security picker for handle-gesture selection while preserving the floating-trigger exclusion. The picker/result contract is unchanged. Focused CI verification is pending.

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

1. Preserve Vian-World Reader TTS, text selection/context menu, chapter navigation/recovery, floating mini-app behavior, Shield, and Internet Pause.
2. Treat RHVoice TTS/STT, Autofill, Security Vault Favorites, and local bookmarks as a separate Vianboard repository scope. Verify that its current branch and CI remain intact; do not duplicate or modify that implementation from Vian-World Branch 028.
3. The Vianboard TTS test-compilation failure, on-demand worker startup isolation, and Autofill branch reconciliation are recorded as completed in CHAT-0190 and verified by Vianboard CI run #50661965659. Physical-device QA remains pending there.
4. Make only minimal README feature documentation changes for features actually implemented in this repository.

**Gate:** relevant tests and CI pass; no feature is claimed preserved solely from an unverified checklist.

## Phase 10 — Reader APK/resource reduction (last optimization)

The user clarified that “R minify” means reducing APK size and resource consumption, not merely obfuscating code. Keep this pass last, after the correctness work:

1. Measure baseline APK size and identify the largest DEX, native-library, asset, and resource contributors.
2. Inspect Reader-specific assets/resources and dependency footprint; remove only demonstrably redundant or unused material.
3. Do not blindly enable R8/resource shrinking or remove Reader capabilities. If code/resource shrinking is justified, review keep rules and test reflective loading, Room, TTS/STT, selection, chapter navigation, fold/unfold, and notifications.
4. Compare before/after APK size, resource footprint, memory use, and Reader responsiveness; retain the change only if the measured result is positive without regressions.

## Phase 11 — Final CI, APK pipeline, and receipts

1. Run targeted tests after each phase, then full CI build/test workflow.
2. Inspect workflow logs for compilation failures and test execution, not just workflow conclusion.
3. Inspect APK artifact metadata/size and confirm the artifact corresponds to branch 028 head. The 2 GB `ApkFlinger` heap failure is addressed by the 4 GB Gradle heap setting; verify it in this final run.
4. Record commit IDs, changed files, tests run, failures, deferred items, and device QA checklist in a numbered receipt.
5. Do not merge to main. Report exact verification and limitations.

**Gate:** all automated checks reported with evidence; device-only items clearly marked pending; README and receipt re-read from GitHub after saving.

## Explicitly out of scope

- Changes to Sidebar/Map projects in Google AI Studio.
- Unapproved refactors, UI redesigns, dependency upgrades, or branch merges.
- Changes to permanent TrackerControl preferences, routing, tracker rules, or permanent blocklist as part of Internet Pause work.
- Claims of device verification without a physical-device test.
