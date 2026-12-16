# Vian World — Branch 023

**Branch number:** `023`  
**Branch role:** Sidebar Folder and element editing  
**Based on:** `feature/reader-apk-corrections-20261216` (`022`)  
**Base commit:** `3d2922aa25bb1e1c4525ccfb3329091a920ed58d`  
**Implementation scope:** Reader TTS Main/:heavy IPC and lifecycle, visible-line start and word highlighting, LiteReader-style selection timing, Reader hide/show folding, toolbar/top-bar layout correction, and shared one-second hold-before-drag gestures for mini-app top bars and folded triggers  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Branch 023 purpose

Implement the approved Sidebar Folder and element editing backlog without merging to `main`. GitHub is the source of truth. Branch 022 remains unchanged as the baseline.

### Approved scope

1. **Folder edit transaction safety**
   - Opening and leaving the Folder editor without an explicit Save must not mutate the parent Folder.
   - Back and Cancel discard pending child, name and icon changes.
   - Explicit Save is the only commit path.
   - Preserve original folder JSON metadata and exact child IDs, including nested folders, Links and PWAs.
   - Stage a changed Folder icon separately until Save; discard staged icon data on cancellation.

2. **Folder name and icon editing**
   - Long-press a Folder and choose Edit.
   - Edit the Folder name.
   - Change the Folder icon using the Sidebar icon picker (installed-app icon search, image from storage, and reset to default).
   - Preserve existing Folder style/layout and older serialized Folder records.

3. **Launcher-equivalent icon picker for Sidebar elements**
   - Match the launcher's searchable installed-app icon selection experience.
   - Keep image-from-storage and reset-to-default choices.
   - Apply to Sidebar elements without changing their identity, target, URL, package or runtime settings.

4. **Floating-window mini-app Edit action**
   - Add an explicit Edit action for floating-window mini-app elements.
   - At minimum, support Change Icon and reset-to-default through the shared icon picker.
   - Do not recreate mini-apps or alter element IDs, placement, configuration or lifecycle.

### Explicit boundaries

- Do not refactor unrelated Sidebar or Launcher systems.
- Do not alter PWA, Link, nested Folder, or mini-app runtime data while changing icons.
- Do not commit Folder edits when leaving the editor without Save.
- Do not merge to `main` without approval.
- Do not claim CI or device verification until the corresponding checks have actually completed.

### Verification gates

- Unit tests for Folder transaction commit/cancel, metadata preservation, and icon staging/promotion/reset.
- Verify Folder editor open → Back/Cancel leaves original serialized Folder byte-for-byte unchanged.
- Verify explicit Save updates only the intended Folder and retains nested Folder, Link and PWA children.
- Verify rotation/recreation does not auto-commit pending Folder edits.
- Verify Folder name, custom icon, reset-to-default and old Folder compatibility.
- Verify installed-app icon search, storage image selection, cancellation and reset.
- Verify icon edits for apps, links, PWAs and supported Sidebar elements refresh without changing IDs or targets.
- Verify mini-app Edit/Change Icon/Reset preserves placement, launch behaviour and mini-app state.
- Run the complete GitHub Actions test/build workflow and inspect test reports and APK artifact.
- Physical-device QA remains required for picker interaction, Folder editor lifecycle, icon refresh and mini-app launch.

## Branch status

Branch `023` is the current numbered development line. Branch `022` and all earlier branches remain unchanged. The next new numbered branch is `024`.

## Implementation and verification receipt

Pending implementation and CI.
