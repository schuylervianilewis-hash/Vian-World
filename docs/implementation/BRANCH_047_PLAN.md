# Branch 047 — Heavy Grid Mount Reliability and Folder Composite Icons

**Branch:** `feature/047-heavy-grid-mount-and-folder-icon-composite-20270103`  
**Base:** Branch 046 at `dbf3c5750bf942c99bb54a9b4ede41f3d5109d68`  
**Status:** Implementation underway; CI and device QA pending.

## Goal

Fix the two observed Sidebar regressions without broad UI or feature changes:

1. A Heavy-owned grid can remain blank when ViewPager2 selection happens before its RecyclerView holder is attached/bound.
2. A folder icon can be invisible on first Sidebar open because its special drawable depends on child icons already being present in the cache.

Also make Heavy host ownership safe when different Sidebar containers contain pages with the same page ID.

## Implementation

### A. Selected Heavy page lifecycle

- Treat ViewPager2's current item as authoritative selection state.
- Reconcile holder selection after binding and after RecyclerView attaches a holder.
- Reconcile all attached holders on page-selection callbacks.
- Unselect when a holder detaches or is rebound to a different page.
- Keep non-selected, non-retained pages lazy; do not eagerly instantiate all pages.
- Deliver `onPageSelected()` exactly once per selected interval and pair it with `onPageUnselected()`.

### B. Container-scoped Heavy identity

- Define one stable, collision-safe identity from `containerId + pageId`.
- Use it for Heavy legacy windows, embedded SurfaceControl hosts, popup/back state, desired-height deduplication and AppWidget listening consumers.
- Carry `containerId` through mount, bounds, unmount and Back commands.
- Include both `pageId` and `containerId` in Heavy page events so Main placeholders ignore events belonging to another container.
- Keep actual page IDs intact for PageManager lookups and user-facing diagnostics.

### C. Folder composite icon

- Treat a folder preview as one cached bitmap icon rendered through the same `ImageView` path as ordinary elements.
- Load only the child icons the selected style actually draws: up to four for Grid and two for Stack.
- Resolve child icons asynchronously on IO; reuse the existing app/custom/link/PWA icon stores where available.
- Compose once using the existing folder style renderer and cache by the complete serialized folder identity, so content/style changes produce a new cache key.
- Suppress duplicate concurrent composition for the same folder.
- Show a normal folder glyph while a composite is unavailable, so the folder is never invisible.
- Preserve custom folder icon override and invalidate the composite when that folder icon is explicitly invalidated.

## Validation matrix

| Area | Required test |
|---|---|
| Selection | Holder attached after selection callback still becomes selected and requests Heavy mount |
| Selection | Detached, stale-position and NO_POSITION holders do not mount |
| Selection | Repeated reconciliation does not duplicate selection lifecycle callbacks |
| Identity | Same page ID in different containers produces different host identities |
| Identity | Relayout, release, Back, bounds and unmount target only the matching container/page |
| Folder | Grid style uses at most four child icons; Stack uses at most two |
| Folder | Empty/missing child cache still displays a visible fallback |
| Folder | Composite is cached and reused for the same serialized folder |
| Folder | Changed folder contents/style use a different composite cache key |
| Regression | Existing app, PWA, link, toggle and folder popup actions remain unchanged |

## Device QA

1. Open Sidebar with two Heavy grids configured; verify both render without needing to switch away and back.
2. Rapidly swipe between the grids repeatedly, including immediately after opening Sidebar.
3. Repeat on Android 15 Go and a 2 GB RAM stress device where available.
4. Open Sidebar with a folder whose child app icons are not warm in cache; verify a visible icon appears immediately and the composite preview replaces the fallback.
5. Close/reopen Sidebar and verify the composite is reused.
6. Add/remove/reorder folder children and change folder style/icon; verify the correct composite is shown.
7. Verify nested folders, Android apps, PWAs, links and toggle elements retain their existing tap behaviour.

## Out of scope

- Dictionary/Translation/Pomodoro process migrations from Branch 046.
- Reader or Notes floating mini-app changes.
- Sidebar launch-dismissal changes unless the new regression run demonstrates a failure in those paths.
- UI redesign, layout/schema migration, broad cache-policy changes or unrelated refactors.

## Completion evidence

Record the exact source commit, GitHub Actions run, unit-test results, APK artifact, and device QA outcomes. CI success is not equivalent to 2 GB device acceptance.
