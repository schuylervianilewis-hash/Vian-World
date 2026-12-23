# Vian World — Branch 031

**Branch number:** `031`  
**Branch role:** Shield resource-collision repair, launcher/status-icon refresh reliability, Force Stop and Screen Cap backup coverage, PWA capture/restore diagnostics, and compact Reader navigation.  
**Based on:** `feature/030-reliability-backup-diagnostics-20261223` (`030`)  
**Base commit:** `ef5090e6c4c11d7bde5f3d4dcc4ca21f06a1b82e`  
**Implementation plan:** `docs/implementation/BRANCH_031_PLAN.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

**Branch 031 scope:** Align the Reader compact navigation test with the 40dp production contract. Physical touch usability and CI verification remain pending.

## Purpose (inherited from Branch 030)

Repair the confirmed Shield settings layout collision; prevent identical launcher app lists from rebinding icons; refresh the network indicator after state/screen transitions; preserve Force Stop whitelist snapshots; add Screen Cap settings to Full App Backup; repair PWA capture document lifecycle; add Copy Report and Log Keeper operation diagnostics; reduce Reader chapter-row height; and rename the remaining app long-press action to Edit.

PWA backup creation remains exclusively inside Full App Backup. Remove the standalone per-PWA export action; importing an ordinary PWA dist ZIP remains supported.

## Scope and boundaries

See [the phase plan](docs/implementation/BRANCH_030_PLAN.md). Preserve the stable PWA ID so its `https://pwa-{id}.local` origin remains identical on restore. Export localStorage, IndexedDB, and Cache Storage through the PWA's own WebView origin; re-register bundled service workers after restore. Do not copy the shared WebView profile or claim the legacy `pwa_data/{id}` directory contains Chromium's complete site storage.

Cookies and sessionStorage remain excluded. localStorage and IndexedDB may still contain authentication tokens; the archive is not encrypted. Do not treat PWA backup as safe portable storage for sensitive data until an encryption model is chosen. Screen Cap preserves the save-location string, but Android's persisted SAF permission is device-bound and may need to be granted again.

No unrelated Reader, Launcher, Firewall, Sidebar, or Shield refactors. No merge to `main`, no historical branch renumbering, and no credentials/signing material.

## Verification

Run all Android unit suites and assemble the debug APK through GitHub Actions. Verify the merged Shield layout resource, Screen Cap archive compatibility, Force Stop merge/rollback, PWA capture routes, Reader row height and Copy Report logging. CI does not replace device QA for repeated Launcher icon transitions, Stop-to-dynamic status icon timing, or a real WebView site-data round trip.
