# Vian World — Branch 030

**Branch number:** `030`  
**Branch role:** Shield resource-collision repair, launcher/status-icon refresh reliability, Force Stop and Screen Cap backup coverage, PWA capture/restore diagnostics, and compact Reader navigation.  
**Based on:** `feature/029-full-app-pwa-backup-restore-20261223` (`029`)  
**Base commit:** `8dae1914c63fd2d4592550c89cad3ef755c33cb3`  
**Implementation plan:** `docs/implementation/BRANCH_030_PLAN.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

Repair the confirmed Shield settings layout collision; prevent identical launcher app lists from rebinding icons; refresh the network indicator after state/screen transitions; preserve Force Stop whitelist snapshots; add Screen Cap settings to Full App Backup; repair PWA capture document lifecycle; add Copy Report and Log Keeper operation diagnostics; reduce Reader chapter-row height; and rename the remaining app long-press action to Edit.

PWA backup creation remains exclusively inside Full App Backup. Remove the standalone per-PWA export action; importing an ordinary PWA dist ZIP remains supported.

## Scope and boundaries

See [the phase plan](docs/implementation/BRANCH_030_PLAN.md). Preserve the stable PWA ID so its `https://pwa-{id}.local` origin remains identical on restore. Export localStorage, IndexedDB, and Cache Storage through the PWA's own WebView origin; re-register bundled service workers after restore. Do not copy the shared WebView profile or claim the legacy `pwa_data/{id}` directory contains Chromium's complete site storage.

Cookies and sessionStorage remain excluded. localStorage and IndexedDB may still contain authentication tokens; the archive is not encrypted. Do not treat PWA backup as safe portable storage for sensitive data until an encryption model is chosen. Screen Cap preserves the save-location string, but Android's persisted SAF permission is device-bound and may need to be granted again.

No unrelated Reader, Launcher, Firewall, Sidebar, or Shield refactors. No merge to `main`, no historical branch renumbering, and no credentials/signing material.

## Verification

Run all Android unit suites and assemble the debug APK through GitHub Actions. Verify the merged Shield layout resource, Screen Cap archive compatibility, Force Stop merge/rollback, PWA capture routes, Reader row height and Copy Report logging. CI does not replace device QA for repeated Launcher icon transitions, Stop-to-dynamic status icon timing, or a real WebView site-data round trip.
