# Vian World — Branch 047

**Branch number:** `047`  
**Branch:** `feature/047-heavy-grid-mount-and-folder-icon-composite-20270103`  
**Base:** Branch 046, `dbf3c5750bf942c99bb54a9b4ede41f3d5109d68`  
**Default branch:** `main` (`000`)

## Scope

Repair Heavy-hosted Sidebar grid mounting when ViewPager2 binds or attaches a page holder after the selection callback, isolate Heavy page/surface/widget host ownership by the composite Sidebar-container + page identity, and make folder mini-icon previews load as one cached composite icon through the ordinary grid ImageView path.

## Boundaries

- Keep the resident Main Home Grid and all existing Main/Heavy process ownership from Branch 046.
- Preserve all page content, folder appearance/styles, child order, custom folder icons, placement and tap/toggle semantics.
- Load only the icons visible in the selected folder preview style (Grid: up to four; Stack: up to two), asynchronously and with duplicate-load suppression.
- Keep a visible folder fallback while the composite is being prepared; never render an empty/invisible folder.
- Keep Notes mini-apps, Reader fold/unfold, Firewall/VPN, HandleService, Call Sensor, and unrelated mini-app migrations untouched.
- Do not change durable layout or folder data formats.

## Validation

Automated tests cover late-attached holder selection policy, container-scoped Heavy host identity and folder preview icon-count policy. GitHub Actions must compile, run the relevant unit tests, assemble the debug APK, verify APK identity and upload the artifact. On-device validation remains required for two simultaneous Heavy grids, fast page switching, folder icon first-open visibility and folder content/icon updates. No 2 GB device acceptance claim is made until tested on hardware.
