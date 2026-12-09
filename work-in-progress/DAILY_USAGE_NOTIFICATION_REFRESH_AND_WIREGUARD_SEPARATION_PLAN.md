# Work Plan — Daily Usage Notification Refresh & Independent VPN Notification

**Branch:** `feature/daily-usage-notification-refresh-wireguard-separation-20261210` (011)  
**Base:** branch 010, commit `ba45e10b35f4f0765a7a9e71c24fe55bed8d955b`  
**Status:** Implementation committed; automated verification pending; physical-device QA pending.

## Approved behavior

### Daily data total
- A successful manual correction save or reset in NetSpeed Settings must reach the resident HandleService process.
- The exact correction snapshot must be synchronized before querying usage because Settings runs in `:heavy` while HandleService runs in the resident process; process-local SharedPreferences caches must not be assumed coherent.
- NetworkStats queries remain asynchronous and do not add polling frequency.
- Once a query completes, refresh the active notification on the main thread without waiting for another speed sample.
- If a correction arrives while a query is active, queue one follow-up query so a pre-correction result cannot remain the final displayed value.
- If usage access is unavailable, preserve the existing `--` presentation. If a query throws, retain the previous notification value.

### Sidebar and WireGuard notifications
- Sidebar HandleService retains notification ID `1001`.
- Firewall VPN foreground notification uses ID `1002` for waiting and enforcing states.
- WireGuard failure detail is consolidated into the VPN foreground notification at ID `1002`; the old standalone error ID `12` is canceled for upgrade cleanup and is not reposted.
- VPN foreground notification content is Shield-owned and does not reuse the dynamic Sidebar icon/content. Sidebar speed and VPN records use distinct explicit notification group keys, while Android/OEM UI remains free to regroup or collapse them.
- Preserve existing VPN enforcement, fail-closed traffic blocking, recovery retries and WireGuard health-state semantics.
- Android/OEM notification shade may still group/collapse app notifications. Unique notification IDs prevent record replacement; they do not guarantee permanently separate visual entries.

## Implementation

- `DailyDataUsageHelper.kt`: added exact correction snapshot application for the receiving process; reset reports commit success.
- `HandleService.kt`: added package-scoped correction-sync broadcast handling, asynchronous completion-driven notification refresh, pending refresh coalescing, and lifecycle guard.
- `NetSpeedSettingsScreen.kt`: sends the correction snapshot after successful save/reset and reports persistence failures rather than silently closing the dialog.
- `ShieldNotificationFactory.java`: defines VPN foreground ID 1002, builds VPN-owned notifications, and keeps WireGuard-unavailable content independent from Sidebar.
- `ServiceSinkhole.java`: uses the dedicated VPN ID for foreground states, removes only its own foreground notification, and preserves the specific WireGuard failure presentation while the fail-closed state is active.
- Added `DailyUsageAndNotificationOwnershipTest.kt` for correction snapshot persistence, ID separation, and WireGuard notification content isolation.

## Scope exclusions

- No packet-filtering, DNS, VPN establishment, or WireGuard recovery-policy changes.
- No speed-sampling interval, rate arithmetic, or dynamic icon generation changes.
- No guarantee or attempt to force Android/OEM notification shade grouping behavior.
- No merge to `main`.

## Automated verification

Pending GitHub Actions. Record the exact run, test tasks, debug APK artifact and SHA-256 in Receipt 120 after CI completes.

## Physical-device QA — pending

1. Enable Internet Speed Monitor and confirm the current daily total is visible.
2. Save a different manual daily total. Confirm the notification updates after the background usage query completes, without waiting for another speed sample.
3. Reset the correction and confirm the notification returns to the uncorrected total.
4. Repeat save/reset while a usage query is already in flight; confirm a follow-up refresh wins and the final value is correct.
5. Revoke/deny usage access and confirm no crash, no main-thread query, and the existing unavailable marker remains honest.
6. Confirm normal speed samples, dynamic icon updates, upload/download figures, screen-off behavior and day rollover remain unchanged.
7. With Firewall and WireGuard enabled, disconnect the phone's underlying internet path. Confirm the Sidebar dynamic speed notification retains its dynamic icon and the VPN foreground notification at ID `1002` carries the WireGuard failure detail. Confirm the legacy ID `12` warning is not duplicated.
8. Restore connectivity and verify the existing WireGuard recovery completes, fail-closed state clears only under its existing health criteria, and the VPN foreground notification returns to its normal Shield state.
9. Inspect collapsed and expanded notification shade behavior. Record whether the OEM visually groups entries; do not treat grouping as a code failure if the three notification records remain distinct.
10. Verify turning the speed monitor off/on and stopping/restarting either service does not cancel or overwrite the other service's notification.

CI does not establish OEM notification presentation or on-device VPN recovery behavior.
