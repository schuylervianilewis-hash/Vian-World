# Branch 034 — Sidebar element lock and persistent Launcher icon cache

Branch: `feature/034-sidebar-element-lock-and-launcher-persistent-icon-cache-20261225`  
Branch number: `034`  
Base: Branch 033, `3f52594ce621e296c5245ee2832c8c1637fba651`

## Scope

One integrated implementation containing both workstreams. Book Tracker and unrelated Reader work remain excluded.

## Workstream A — permanent Sidebar element lock

- Reuse the existing Launcher `locked_apps` Room table and stable key `sidebar-element:<elementId>`; do not create a second lock database.
- Lock and unlock individual Sidebar elements, independent of global App Lock enablement.
- Require fresh authentication on every launch of a locked element. Successful launch authentication must not create a reusable unlocked session.
- Require fresh authentication for explicit Unlock; unlock is permanent until the user locks the element again.
- A locked element's long-press menu must expose only Unlock. No edit, move, resize, delete, rename, icon reset/change, App Info, or other action.
- Enforce the lock on every execution route: direct tap, gestures, folders and nested children, links, popup widgets, and alternate surfaces.
- Enforce mutations at the data/write boundary, not only by hiding menu entries. Protect locked IDs against changes from every editor/save route.
- Use the existing Sidebar/Launcher provider bridge for authoritative cross-process lock state and refresh. Confirm Room/database behaviour across processes.
- Preserve lock records and element IDs through restart, reboot, and full backup/restore.

### Confirmed policy

Individual Sidebar element locks remain active even when the global App Lock switch is disabled.

## Workstream B — persistent Launcher system-icon cache

- Add a rebuildable, app-private, bounded disk cache for normalized raw system icons.
- Cache identity must include package, activity/component, package version/update state, density and schema; include profile/user identity where supported.
- Disk reads/writes and image decode/encode must stay off the UI thread; use atomic writes.
- Consult disk cache before PackageManager; retain a bounded RAM LRU as the working cache.
- Keep `custom_icons` separate and higher priority. Never overwrite or merge user custom icons into the system cache.
- Apply lock/archive overlays at render time; cache raw icons only.
- Invalidate only affected package/component entries on update, package change/replacement, install/uninstall and archive/unarchive.
- Reuse the same raw icon source for the app drawer and home-screen grid.
- Do not add a permanent service or include the rebuildable cache in backup.

## Validation gates

### Lock
- Every element type, launcher placement and Sidebar surface.
- Tap, gestures, folder cover mode, folder children, linked/popup actions.
- Locked long-press shows only Unlock.
- Failed/cancelled authentication; repeated launches require repeated authentication.
- Global App Lock disabled while individual lock remains enforced.
- All editor and save paths reject mutations of locked IDs.
- Process death, restart/reboot, backup/restore and cross-process refresh.

### Icon cache
- Cold load, disk hit, process death/reboot and repeated drawer open/close.
- Large app catalogue and bounded disk/RAM use.
- Custom icon apply/reset/restore precedence.
- Lock/archive overlays change without rewriting raw cache.
- Package update/change/replacement, install/uninstall and archive/unarchive invalidation.
- Corrupt/missing entry recovery and no redundant PackageManager lookup on valid cache hit.

### CI and device QA
- Run Launcher, app and Firewall unit suites plus the debug APK build.
- Investigate the inherited Branch 033 test failures; fix only genuine regressions or stale assertions, without unrelated scope expansion.
- Device QA is required for biometric UX, real cross-process behaviour, drawer flicker, and cache behaviour across process death.

## Known Branch 033 baseline

The prior workflow assembled the debug APK but failed three Reader tests:
- `HandleBehaviorFixesTest.testLegacyMoveHandlePreferenceResolvesToNone`
- `ReaderMiniAppTest.chapterNavigationAndProgressUseCompactRowContract`
- `ReaderUndoBannerLayoutTest.chapterNavigationControlsUseTheReducedFortyDpRowHeight`

Launcher and Firewall suites passed in that run. This is an inherited failing baseline, not a Branch 034 result.

## Implementation status

- [x] Branch 034 created from the verified Branch 033 head.
- [x] Scope and confirmed lock policy recorded.
- [ ] Sidebar lock/unlock implementation.
- [ ] Persistent system-icon cache implementation.
- [ ] Regression tests and CI.
- [ ] Device QA and completion receipt.

Do not merge or describe Branch 034 as complete until all implementation and validation gates pass.
