# Branch 030 — Reliability, Backup Coverage & Diagnostics

**Branch:** `feature/030-reliability-backup-diagnostics-20261223`  
**Base:** `8dae1914c63fd2d4592550c89cad3ef755c33cb3` (Branch 029)  
**Goal:** Correct the repeated Shield and icon-refresh failures, complete the missing Full App Backup settings coverage, make PWA capture diagnostics actionable, and finish the small Reader/Launcher UI corrections without unrelated refactors.

## Agreed scope

### Shield Settings crash
- Rename Firewall's colliding `activity_settings.xml` resource to `activity_shield_settings.xml`.
- Update `ActivitySettings` to inflate the unique resource.
- Keep the Launcher `activity_settings.xml` untouched.
- Verify the merged app resource and Robolectric activity inflation, not only isolated Firewall logic.

### Launcher and network status icon
- Make `AllAppsFragment.gotLaunchers()` idempotent when the exact cached launcher list is offered again; real catalogue changes still rebind.
- Re-read Android's active network before recomputing the combined Pause/WireGuard notification after Internet Pause changes.
- Refresh network state on screen-on and user-present transitions.
- Preserve the existing network handover grace period; do not trade icon flicker for a speculative latency improvement.
- Device QA is required to prove the reported delayed Stop-to-dynamic-icon transition is resolved.

### Force Stop Apps whitelist
- Preserve the existing per-container `forceStopWhitelists` archive map.
- Add an explicit primary/current whitelist snapshot for the legacy global keys so the primary list is not dependent solely on container enumeration.
- Normal restore merges incoming values with destination values; exact rollback replaces them.
- Validate package names and keep old archives without the optional field readable.
- Unit coverage verifies primary list selection and merge-versus-exact-rollback behaviour. A full installed-app round trip remains device QA.

### Screen Cap backup
- Add an independently selectable `Screen Cap` module to Full App Backup.
- Include `save_location`, `screenshot_delay`, `record_quality`, and `record_audio`.
- Restore through `OverlaySyncManager` so the settings process receives the same cross-process preference updates as the settings UI.
- Preserve the save-location string; disclose that Android's persisted SAF permission is device-bound and may need to be granted again.

### PWA capture and restore
- Replace `loadDataWithBaseURL` capture/restore pages with the existing intercepted same-origin routes loaded as real top-level WebView documents.
- Start capture/restore scripts only when the matching route finishes loading.
- Keep unsupported storage failures explicit; do not silently omit Service Worker or other site data.
- Add route/host tests. Device WebView round-trip verification is still mandatory.
- **Security gate remains open:** localStorage/IndexedDB can contain authentication tokens and the archive is not encrypted. Do not describe this backup as safe for sensitive cross-device transfer until the user chooses a protection model. A portable passphrase would permit cross-device restore but loss of the passphrase would make the protected data unrecoverable.

### Backup & Restore diagnostics
- Add a permanent bottom-of-screen **Copy Report** action.
- Reports include a correlation ID, timestamp, app version, operation, stage, outcome, exception type and cause chain.
- Mirror backup export, PWA preparation, archive validation and restore outcomes into Log Keeper.
- Redact content/file URIs, URL query strings and token/password-like values. Never include PWA storage values, cookies, file contents, or private document URIs.

### Reader and Launcher wording
- Reduce the Reader chapter navigation row control height to 40dp.
- Preserve the user-requested compact row; note that 40dp is below Android's commonly recommended 48dp minimum touch target.
- Change only the app long-press menu label from **Change icon** to **Edit**; retain the existing icon picker.

## Verification gates

1. GitHub Actions: Launcher, Firewall and app unit tests pass; debug APK assembles.
2. Verify the merged APK contains the unique Shield layout and that `ActivitySettings` inflates it.
3. Inspect the archive schema and tests for Screen Cap; confirm old archives remain readable.
4. Verify the PWA route test and run a real WebView capture/restore round trip on device.
5. Verify Force Stop list export/import for primary and secondary containers, including normal merge and exact rollback.
6. Verify Copy Report for backup success/failure, PWA capture failure, archive rejection and restore failure; correlate report IDs with Log Keeper.
7. Verify app drawer icon retention after repeated app switches and real package updates.
8. Verify repeated Internet Pause transitions and Stop-to-dynamic status icon timing on device.
9. Verify Reader row height and long-press Edit action on device.

## Explicit boundaries

- No changes to signing keys, keystores, credentials or unrelated modules.
- No merge to `main`.
- No historical branch renumbering.
- No claim of device QA from CI.
- `blueprint/MASTER_PLAN.md` remains untouched because it is explicitly archived/skipped; update the active Blueprint and branch receipt only.
