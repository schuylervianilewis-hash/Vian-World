# Branch 033 — Reader, Launcher and Sidebar reliability

Branch: `feature/033-reader-launcher-sidebar-reliability-20261224`  
Base: Branch 032, `1b26d0d9b57ad47128bdc59b53dec7d227dade38`

## Scope and status

- Implemented: Sidebar app long-press label changed from Change Icon to Edit; existing icon picker and Reset Icon remain.
- Implemented: Reader chapter navigation/progress row touch target reduced from 40dp to 36dp. Device usability still needs verification.
- Pending: Reader manual scrolling/focus investigation and fix.
- Pending: Launcher app drawer icon flicker investigation and fix. Do not assume default launcher status is the cause.
- Pending: Handle long-press behavior; legacy move_handle currently resolves to none. Preserve existing configured gestures.
- Pending: Sidebar element lock/unlock integration.
- Excluded: Book Tracker sorting, backup and restore. No unrelated refactors.

## Verification

Run Android unit suites and debug build. On device check Reader manual scroll, text selection, chapter edge gestures, compact row usability; Launcher drawer icon stability across app switching and refresh; handle long press and existing gestures; Sidebar Edit picker and reset. Lock/unlock remains pending.

## Receipt

Only the two implemented changes above have been committed so far. No on-device validation or completed CI verification is claimed. Do not merge as a completed reliability fix.
