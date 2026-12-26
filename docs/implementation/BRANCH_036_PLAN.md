# Branch 036 — Sidebar fast grid and privacy-safe diagnostics

Branch: `feature/036-sidebar-fast-grid-diagnostics-20261227`  
Branch number: `036`  
Base: Branch 035, `c405ece8a3ee2defeedf10419c6a2cd7e1571f48`

## Goal

Make the Sidebar Home Grid feel responsive on the primary Redmi A5 / 3 GB RAM / Unisoc device, while collecting enough low-overhead evidence through Log Keeper to guide subsequent optimization without ADB.

The normal grid remains icons-only. Folder tiles render immediately using cached miniature icons, then asynchronously fill missing preview icons after the grid bind, with bounded concurrency and recycled-view identity checks. Opening a folder retains its existing child-icon binding path.

## Scope

1. Add privacy-safe Sidebar performance events for grid creation, attach, render start, render-ready, first frame, page unselection, widget-host acquire/release, folder popup request/show/dismiss, and memory-trim callbacks.
2. Record elapsed durations, aggregate counts and event state only. Do not record element IDs, package names, labels, folder names, provider labels, user content, passwords, PINs, phone numbers, contacts, messages, notifications, credentials, tokens or network payloads.
3. Add asynchronous memory snapshots at grid attach, render-ready and page unselection. No periodic polling.
4. Render folder miniature previews from cache immediately, then asynchronously load missing child icons after binding. Limit concurrent folder-preview jobs and only update an ImageView if its binding token still matches.
5. Keep folder popup's existing icon binding behaviour so its child icons load when the user opens the folder.
6. Preserve the existing widget host selected-page lifecycle. Log acquire/release transitions without logging consumer tags or widget/provider identity.
7. Keep the first grid frame measurable separately from the synchronous render-ready event. The first-frame metric is a view-post/layout proxy, not a guaranteed physical display timestamp.

## Out of scope

- No labels added to the normal Sidebar grid.
- No change to folder contents, order, edit flow, icon artwork, or click/long-press behaviour.
- No widget-provider scheduling changes; provider-owned background work remains Android/provider-controlled.
- No automatic VPN, Call Sensor, handle, Reader or other service shedding.
- No broad icon cache redesign, low-resolution downgrade, or arbitrary cache size change.
- No unrelated refactors.

## Validation gates

- App, Launcher and Firewall unit-test suites through GitHub Actions.
- Debug APK assembly and artifact upload.
- Review diagnostic messages to ensure no user content or identifying item/provider values are emitted.
- Confirm folder popup still renders child icons and interactions.
- Confirm widget host acquire/release remains balanced across page selection/unselection.
- On-device Redmi A5 QA using Log Keeper export: repeated grid open/close, folder open/close, widget page open/close, idle and normal use.
- Compare grid render-ready / first-frame timing and PSS snapshots before and after repeated opens. No claimed device-level improvement until measured.

## Implementation status

- [x] Branch 036 created from Branch 035.
- [x] Grid lifecycle, render and first-frame telemetry added.
- [x] Memory snapshots around grid lifecycle added.
- [x] Folder previews restore miniature child icons asynchronously after the parent grid binds; concurrency is bounded and recycled views are guarded.
- [x] Folder popup and widget-host lifecycle telemetry added.
- [x] Add privacy-safe Log Keeper markers for loaded handle long-press configuration and recognized/no-action long presses.
- [ ] CI, unit tests and APK artifact.
- [ ] Device QA and completion receipt.

Do not merge or describe Branch 036 as complete until validation gates pass.
