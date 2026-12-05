# Receipt 117 — Add Element Special Items and Floating Window Mini-Apps Picker

**Date:** 5 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/rf-radar-camera-minimal-ui-20261205` (**003**)  
**Parent branch:** `feature/rf-radar-camera-grid-fixes-20261205` (**002**)  
**Parent commit:** `5be436d797cad515c0454faa73d23957e752626a`

## Scope implemented

- Consolidated Quick Calls, Utilities and Floating Window Mini-Apps under the existing Special items section; removed standalone Quick Calls and Floating Windows headings.
- Kept Folder and Floating Trigger directly available on the main Add Element page.
- Reused the existing Utilities picker and `utilities` category without rebuilding or changing its contents.
- Added a dedicated Floating Window Mini-Apps child picker containing Dictionary, Translation, eBook Reader and Note.
- The child picker returns `ELEMENT_ID` and `DISPLAY_NAME` to the parent `AddElementActivity`; it does not place elements itself. Existing Hybrid Grid, Apps Grid multi-add, Folder multi-add, and direct-selection handling remain authoritative.
- Preserved Dictionary/Translation feature gating, eBook Reader artwork, Note element ID and instance assignment.
- Registered the child Activity in the existing `:heavy` process.
- Kept Knitting Camera in Utilities; it is not part of this picker.

## Validation

- Source edits committed atomically to branch 003.
- GitHub Actions build and unit-test workflow: pending.
- Physical-device QA: pending. Test normal Sidebar, Hybrid Grid, Apps Grid multi-add and Folder multi-add; verify picker cancellation/back navigation, Folder creation, Floating Trigger association, Utilities reuse and Knitting Camera placement.
- No claim of successful compilation or device verification until CI and on-device checks complete.

## Scope boundaries

- No changes to the Utilities picker implementation or Knitting Camera.
- No changes to element IDs, placement algorithms, session semantics or Floating Trigger runtime.
- No new branch created; branch 003 retained.
- No merge to `main`.
