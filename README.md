# Vian World — Branch 033

**Branch number:** `033`  
**Branch role:** Reader, Launcher and Sidebar reliability work (partial)  
**Based on:** Branch 032, `1b26d0d9b57ad47128bdc59b53dec7d227dade38`  
**Default branch:** `main` (`000`)

See [Branch 033 plan](docs/implementation/BRANCH_033_PLAN.md) for scope and status.

## Implemented

- Rename Sidebar app icon action to Edit, retaining the existing picker.
- Reduce Reader chapter navigation/progress row target from 40dp to 36dp.

## Pending

Reader manual scrolling focus, Launcher app drawer icon flicker, handle long press, and Sidebar element lock/unlock. Book Tracker is excluded. No claim of device verification.

## Verification

Run Android unit suites and debug APK build. Verify the changed row and Edit action on device. See the plan for remaining QA. Do not merge as complete.
