# Branch 033 — Reader, Launcher and Sidebar reliability

Branch: `feature/033-reader-launcher-sidebar-reliability-20261224`  
Base: Branch 032, `1b26d0d9b57ad47128bdc59b53dec7d227dade38`

## Implemented, pending validation

- Sidebar app long-press: rename Change Icon to Edit; retain picker and Reset Icon.
- Reader chapter navigation/progress row: 40dp to 36dp.
- Reader: defer focus release on child touch cancellation to allow ScrollView interception to continue the gesture.
- Launcher drawer: avoid redundant full rebinds for unchanged white label color; retain an existing same-item icon during reload; compare full launcher identifiers in DiffUtil.
- Handle: retain the configured legacy move_handle long press; start repositioning on long press, move along the edge, persist on release, revert on cancellation. Other long-press actions retain existing dispatch.

## Pending

- Sidebar element lock/unlock integration with existing Launcher lock mechanism remains unimplemented.
- Confirm the actual cause of recurring drawer icon flicker and Reader manual scrolling on device; these changes are not proof of resolution.
- Book Tracker excluded. No unrelated refactors.

## Verification

CI build and unit tests required. On device: scroll Reader manually from middle and chapter edges, select text and use selection actions, check chapter hold gestures and 36dp row usability; repeatedly switch apps and reopen Launcher drawer, test icon changes/archived apps; long-press and move handle along each edge, release and restart, cancel and verify position; test configured tap, double tap, swipe and long-press actions; check Sidebar Edit and Reset Icon.

## Receipt

Source changes committed on this branch. No device QA or successful build claimed yet. Sidebar lock/unlock remains pending; do not merge as complete.
