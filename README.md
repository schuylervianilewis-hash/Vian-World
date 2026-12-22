# Vian World — Branch 029

**Branch number:** `029`  
**Branch role:** Full App Backup optional PWA backup and restore, including retained original distribution packages, portable per-origin site data, bounded streaming archive entries, and safe icon normalization.  
**Based on:** `feature/028-reader-sidebar-reliability-crash-fixes-20261221` (`028`)  
**Base commit:** `9f29d2d54678acdd125f21d451dc34d5ffc917b6`  
**Implementation plan:** `docs/implementation/BRANCH_029_PLAN.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Add optional, per-PWA selection to the existing Full App Backup. The PWA selector is off by default and opens a compact checklist of installed PWAs when enabled. A selected PWA contributes its original retained dist ZIP, manifest/runtime metadata, supported preferences and permissions, normalized custom icon, and portable origin-scoped persistent web data.

PWA backup creation remains exclusively inside Full App Backup. Remove the standalone per-PWA export action; importing an ordinary PWA dist ZIP remains supported.

## Scope and boundaries

See [the phase plan](docs/implementation/BRANCH_029_PLAN.md). Preserve the stable PWA ID so its `https://pwa-{id}.local` origin remains identical on restore. Export localStorage, IndexedDB, and Cache Storage through the PWA's own WebView origin; re-register bundled service workers after restore. Do not copy the shared WebView profile or claim the legacy `pwa_data/{id}` directory contains Chromium's complete site storage.

Cookies, active login/session credentials, sessionStorage, and device-specific SAF grants are not portable and must be disclosed. If a storage value cannot be represented safely, fail that PWA capture rather than silently omit it. Keep archive parsing and extraction streamed, bounded, checksummed, and staged before mutation. Normalize icons before caching to prevent oversized bitmap import failures.

No unrelated Reader, Launcher, Firewall, Sidebar, or Shield refactors. No merge to `main`, no historical branch renumbering, and no credentials/signing material.

## Verification

Run all Android unit suites and assemble the debug APK through GitHub Actions. Add archive compatibility, binary streaming, malicious ZIP, icon normalization, and PWA metadata/restore tests. CI does not replace device QA for a real WebView storage round trip on the Redmi A5.
