# Receipt 124 — Branch 018 Firewall Settings AppBar crash repair

**Date:** 12 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/firewall-settings-appbar-repair-20261212` (`018`)  
**Baseline:** Branch 017, `8e9a38c7f06dedb210d6b1928aa35370631e208c`

## Reported failure

The reported Settings crash is a null dereference in `ActivitySettings.onCreate()` when reading `appBar.getPaddingTop()`. The current layout source includes `@+id/appbar`, but the activity's ID lookup can still return null in the reported runtime. Branch 012's prior toolbar fallback does not address this dereference; it leaves the same unguarded AppBar lookup.

## Targeted implementation

- Resolve the top-inset target in this order:
  1. The explicit `R.id.appbar` view.
  2. The MaterialToolbar's parent when that parent is an `AppBarLayout`.
  3. The MaterialToolbar itself.
- Never dereference the missing AppBar lookup.
- Emit a warning when the expected AppBar ID is absent, while preserving top system-bar inset handling on the resolved view.
- Leave the Settings preference fragment, Firewall policy, VPN/WireGuard logic, notification ownership, and other activities unchanged.

## Files changed

- `external/tracker-control-android/app/src/main/java/eu/faircode/netguard/ActivitySettings.java`
- `external/tracker-control-android/app/src/test/java/eu/faircode/netguard/ActivitySettingsTest.java`
- `README.md` (Branch 018 purpose and inherited feature record)
- `blueprint/BLUEPRINT.md`
- `receipts/RECEIPTS_124.md`

Main `README.md` was updated separately to add Branch 018 to the directory and set the next branch number to 019.

## Regression coverage added

- Launch the Settings Activity under Robolectric and assert toolbar, AppBar, and settings container exist.
- Verify explicit AppBar lookup takes precedence.
- Verify a missing AppBar ID resolves to the toolbar's AppBarLayout parent.
- Verify a standalone toolbar is a final safe fallback.

## Commits

- Production repair: `b8bd12546e48386770c0c90994f91c53e01555c7`
- Regression tests: `5c3017e11848d06146f2059f210dd7fc1f5fcdc1`
- Branch README: `42c97fe1cef77985e00c0d41f70c304012b6ab4b`
- Blueprint: `d9a8aba3c77c0b71dc5cef3dafa5cc5c9f9bdb0c`
- Main README directory: `950ba2e13066fff287b767f685fc97064dbb53ea`

## Validation status

- GitHub Actions: pending.
- APK assembly and artifact: pending.
- Physical-device QA: pending.
- No local Gradle build was run in this session.

## Device QA required

1. Open Shield Settings from the Vian World entry point.
2. Confirm the Settings screen opens without a crash and the toolbar remains visible.
3. Navigate into nested preference screens and return using toolbar Back and Android Back.
4. Rotate the device and verify status-bar and navigation-bar insets do not overlap the toolbar or final settings content.
5. Confirm Firewall enable/disable, blocklists, DNS, and WireGuard settings still load and persist normally.

CI does not replace device QA.
