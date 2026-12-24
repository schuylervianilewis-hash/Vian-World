# Vian World — Branch 033

**Branch number:** `033`  
**Branch role:** Reader, Launcher and Sidebar reliability work (in progress)  
**Based on:** Branch 032, `1b26d0d9b57ad47128bdc59b53dec7d227dade38`  
**Default branch:** `main` (`000`)

See [Branch 033 plan](docs/implementation/BRANCH_033_PLAN.md) for scope, receipts and QA.

## Implemented, pending validation

- Sidebar app icon action renamed Edit, retaining picker and reset.
- Reader chapter row reduced to 36dp; defer focus release when ScrollView intercepts a text gesture.
- Launcher drawer avoids redundant full rebinds for unchanged label color and same-item placeholder flashes.
- Handle long-press move_handle retained and repositioning implemented with release persistence and cancellation rollback.

## Pending

Sidebar element lock/unlock integration remains unimplemented. Reader scrolling and Launcher flicker require device verification; root causes are not proven. Book Tracker excluded.

## Verification

Run Android unit suites and debug APK build; device QA remains necessary. Do not merge as complete.
