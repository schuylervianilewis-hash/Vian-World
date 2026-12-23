# Branch 032 — Best-Effort Full App Backup

**Branch:** `feature/032-best-effort-backup-exports-20261224`  
**Base:** Branch 031, `1b874e29bf33ad9ef81d28600c93bff5884502bd`  
**Scope:** Make Full App Backup resilient when one selected module or selected PWA fails to prepare/export. Keep archive validation and restore transaction semantics intact.

## Agreed behaviour

1. Attempt each selected top-level module independently: Launcher, Firewall, Sidebar, Reader Settings & Book Tracker, Screen Cap, and optional Offline PWAs.
2. If one module throws or fails validation, record its failure and continue with the remaining selected modules.
3. Do not create an archive if every selected module fails.
4. If at least one module succeeds, write a valid ZIP containing only successful modules. The archive manifest/checksums describe exactly what is included.
5. A PWA capture failure must not cancel backup of non-PWA modules.
6. Capture selected PWAs sequentially. If one PWA capture fails, record it and attempt the remaining selected PWAs. Pass only successful captured IDs/files into PWA module export.
7. If no PWA captures succeed, omit the PWA module and continue with other selected modules. If PWA was the only selected data and all captures fail, do not create an empty ZIP.
8. If a module's JSON payload exceeds the archive per-entry bound, skip that module before archive writing, so it cannot invalidate other successful module payloads.
9. Display included module names and skipped module/PWA reasons. Copy Report and Log Keeper receive sanitized failure details.
10. Preserve cancellation semantics; cancellation must not be swallowed as a recoverable module failure.
11. Do not alter restore behaviour: restore remains validate-first and transaction/rollback based. A restore failure is not treated as a reason to continue mutating later modules.

## Failure boundaries

- Module adapter/serialization/validation failure: skip that module, continue.
- Individual PWA WebView capture failure: skip that PWA, continue with later PWAs.
- PWA module export failure: skip the PWA module, continue with non-PWA modules.
- All selected modules fail: report failure and do not create a ZIP.
- Destination creation/open/write failure, device storage exhaustion during ZIP output, or ZIP stream failure: archive creation fails as a whole. Once the destination stream itself fails, the app cannot safely promise a valid partial ZIP. The UI must report this as an archive I/O failure rather than claiming a partial backup exists.

## Implementation

- Add a deterministic best-effort module collector that isolates ordinary exceptions per module and rethrows cancellation.
- Return an export report listing included modules and failures.
- Continue PWA capture after per-PWA failures; return successful IDs/paths plus failure messages.
- Resolve the post-capture selection from requested modules and successful PWA IDs. Keep non-PWA modules even if PWA capture returns zero successes.
- Ensure temporary PWA snapshot files are cleaned, with deletion constrained to the PWA staging directory.
- Prevalidate each module JSON payload against the archive entry limit before collecting it.
- Add unit tests for isolated module failures, all-failed behaviour, PWA-only failure preserving other modules, and partial PWA selection.
- Keep old archive compatibility and archive schema unchanged.

## Verification

- GitHub Actions: Launcher, Firewall and Reader unit tests pass; debug APK assembles/uploads.
- Unit tests cover module export isolation and PWA selection resolution.
- Verify the ZIP manifest lists only successful modules and checksums validate.
- Device QA: force a selected module adapter failure and confirm other selected modules are included; fail one PWA capture and confirm later PWAs plus non-PWA modules are still included; fail all selected modules and confirm no empty archive is created.
- Device QA: test destination cancellation, permission loss, and low-storage/output-stream failure. Confirm no claim of successful partial backup for a broken destination.
- Correlate skipped-module details in Copy Report and Log Keeper.

## Boundaries

- No restore transaction changes.
- No PWA storage format/security model change. Existing PWA backup remains an unencrypted ZIP and localStorage/IndexedDB may contain sensitive data; do not treat it as protected portable storage.
- No unrelated refactors, merge to main, credentials, keystores, or historical branch changes.
