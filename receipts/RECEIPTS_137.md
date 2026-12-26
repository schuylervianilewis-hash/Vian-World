# Receipt 137 — Branch 036 folder previews and handle long-press diagnostics

Date: 2026-12-27
Branch: `feature/036-sidebar-fast-grid-diagnostics-20261227`

## Scope implemented

- Restore folder miniature previews without blocking the parent grid.
- Draw immediately from cached child icons.
- Load missing icons for the first nine children asynchronously on IO.
- Limit simultaneous folder-preview jobs to two.
- Update the folder ImageView only when its binding token still matches, preventing recycled cells from receiving another folder's icons.
- Preserve the existing folder popup loading and all click/long-press interaction paths.
- Add privacy-safe Log Keeper events for the loaded long-press action, recognized long-press action, and recognized long-press with no configured action.

## Handle finding and limitation

The source shows that `configureGesture` writes the gesture preference key, `getHandle` reads it, and `HandleService` dispatches the configured action. It also contains a special conversion of `move_handle` to `none`; that is a handle-movement sentinel and was not changed because the reported problem is the configured action, not repositioning.

The new logs distinguish:
1. `HANDLE_CONFIG_LOADED`: which long-press action reached the attached runtime view.
2. `LONG_PRESS_RECOGNIZED`: whether Android's recognizer fired and which action it saw.
3. `LONG_PRESS_NO_ACTION`: recognizer fired but the loaded action was `none`.

Existing `DETECTED`, `ACTION_RESOLVE`, `CONTAINER_DISPATCH` and `ACTION_BROADCAST_SENT` events show subsequent dispatch. The configured action's failure is not declared fixed without device evidence; if a non-none action is loaded but recognition/dispatch still fails, the next Log Keeper export will isolate the failing stage.

## Validation status

- Source changes and branch documentation pushed.
- GitHub Actions validation, tests, APK artifact and Redmi A5 device QA pending.
- No ADB required for device checking; use Log Keeper export.
