# Branch 029 — Full App PWA Backup & Restore

**Branch:** `feature/029-full-app-pwa-backup-restore-20261223`  
**Base:** `9f29d2d54678acdd125f21d451dc34d5ffc917b6` (Branch 028)  
**Goal:** Add optional selected-PWA backup to the existing Full App Backup only.

## Accepted behaviour

1. Existing Full App Backup remains the sole PWA backup creation path.
2. Add an optional PWA checkbox, off by default.
3. Enabling it opens a compact list of installed PWAs with per-PWA checkboxes.
4. Only selected PWAs are added to the full-app ZIP.
5. Each selected PWA contributes its original retained dist ZIP, PWA metadata, supported preferences and capability policy, optional normalized custom icon, and portable persistent site data.
6. Import previews the PWAs in the archive and allows the user to select which to restore.
7. Preserve the PWA ID so the virtual origin `https://pwa-{id}.local` remains stable.
8. Remove the individual PWA backup/export action. Keep ordinary dist ZIP import.

## Site-data boundary

The existing app's WebViews run in the shared `:heavy` process/profile. The legacy `files/pwa_data/{id}` path is set through deprecated WebSQL configuration and is not a complete copy of Chromium storage. Never copy the shared `app_webview` profile as if it were per-PWA.

Capture data from the PWA's own virtual origin using its WebView:
- localStorage
- IndexedDB database names, versions, object-store schemas, indexes, keys and values
- Cache Storage request/response entries
- service-worker script/scope registrations, re-registered from the retained package after data restore

Do not export cookies, active session credentials, sessionStorage, or device-specific SAF URI grants. Fail capture explicitly if a persistent storage value cannot be serialized without loss, if IndexedDB enumeration is unsupported, or if the bounded site-data limit is exceeded. Do not silently produce a partial backup.

Restore site data before the PWA's normal start URL runs. Capture the destination origin first for rollback, apply the snapshot, and restore the previous snapshot if applying the imported data fails. Keep the imported snapshot pending only when it can be retried safely.

## Archive requirements

- Maintain read compatibility with existing format-version 1 Full App backups.
- Introduce a version-2 manifest for the optional PWA module and binary entries.
- Stream PWA dist ZIPs and site-data files; do not base64-embed large binaries in JSON or load them all into RAM.
- Validate manifest paths, entry count, per-entry and total expanded sizes, compression ratios, checksums, duplicate paths, and PWA IDs before restore.
- Stage archive binaries to cache files and clean them after use.
- Use a conservative bounded per-PWA site-data limit and explicit package/total limits appropriate for low-memory devices.
- Preserve the original inner dist ZIP bytes exactly.
- Normalize custom/default icons with bounds-first decode and a small WebP output before cache insertion.

## Restore safety

- Validate every selected PWA and its required binary entries before any database/file mutation.
- Extract each original dist ZIP into a staging directory with Zip Slip, entry-count, per-entry, and total-expanded-size protections.
- Stage all selected PWAs before committing any.
- Preserve/restore existing PWA directories, Room rows, preferences, permission policies, pending site-data snapshots, and custom icons if a commit fails.
- Never swallow Room insert/update failures.
- Report that cookies/login sessions and SAF grants are not transferred.

## Verification gates

1. Unit tests: v1 compatibility, v2 binary archive round-trip, streamed digest verification, malformed/duplicate/unsafe paths, compression bombs, selected PWA filtering, metadata validation, icon bounds/normalization, import rollback.
2. CI: Launcher, Firewall, Reader app tests and debug APK assembly all pass.
3. Device QA on Redmi A5: create a PWA with localStorage + IndexedDB + Cache Storage records; backup selected PWAs; restore to a clean install; verify package opens offline and all supported data survives. Also test same-ID replacement, large icon, missing/corrupt package, oversized data, and a PWA with unsupported IndexedDB values.
4. Do not call the feature complete until the on-device WebView round trip is verified. CI-only evidence is insufficient.

## Explicit non-goals

- No standalone per-PWA export or backup.
- No PWA data capture in the background or on every launch.
- No shared WebView profile copy.
- No cookie/session credential transfer.
- No unrelated app cleanup or refactoring.
