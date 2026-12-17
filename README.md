# Vian World — Branch 024

**Branch number:** `024`  
**Branch role:** Shield return-to-caller task isolation  
**Based on:** `feature/sidebar-folder-element-editing` (`023`)  
**Base commit:** `5f36366096b1c96ac35749c8d7415aef5a948bcc`  
**Implementation scope:** Correct Shield ActivityMain task affinity so opening Shield from Vian Settings or another app creates/reuses a Shield task without clearing the caller's or Vian Launcher's task; add manifest/task-affinity regression coverage  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

Made on a low-end phone using GitHub, ChatGPT and Android tooling.

## Branch 024 purpose

Fix the Shield navigation regression where opening Shield and then returning can land in Vian World's launcher app drawer instead of the app that initiated the navigation.

### Approved scope

1. Give the integrated Shield `ActivityMain` a dedicated task affinity distinct from Vian World's launcher task.
2. Preserve the existing explicit Shield-entry extra and intent flags unless test/source analysis proves a narrowly scoped change is required.
3. Add regression coverage verifying the merged `ActivityMain` task affinity resolves to the dedicated Shield affinity (`<applicationId>.shield`).
4. Run the Firewall/Shield unit tests and the complete Android pipeline where possible.

### Explicit boundaries

- Do not change Launcher task affinity or launcher back-stack behavior.
- Do not change Shield Settings UI, firewall rules, VPN state, or service lifecycle.
- Do not modify the Reader corrections or Branch 023 Sidebar Folder/element editing.
- Do not refactor generic task/navigation helpers.
- Do not merge to `main` without approval.

## Verification gates

- Verify the merged manifest declares `ActivityMain` with `android:taskAffinity="${applicationId}.shield"`.
- Unit test that PackageManager resolves the dedicated affinity for `ActivityMain`.
- Run Firewall/Shield unit tests.
- Run full Launcher, Firewall and Reader test suites and assemble/upload the debug APK.
- Physical-device QA: open Shield from Vian Settings and from another app; open Shield Settings; press Back through Shield; confirm the original caller app is revealed and the Vian launcher app drawer is not surfaced unexpectedly.
- CI does not replace physical-device task/back-stack verification.

## Branch status

Branch `024` is the current numbered development line for the isolated Shield return-navigation fix. Branch `023` remains unchanged as the Sidebar Folder/element editing line. Branch `023`'s CI run is still reported in progress at APK assembly; its 719 unit tests passed.

## Implementation and verification receipt

- Implemented in `external/tracker-control-android/app/src/main/AndroidManifest.xml`: Shield `ActivityMain` now uses the dedicated `${applicationId}.shield` task affinity. Existing `NEW_TASK | CLEAR_TOP | SINGLE_TOP` Shield entry intent is preserved, so Shield opens/reuses its own task rather than clearing the Vian Launcher task.
- Added `ActivityMainNavigationTest.shieldActivityUsesDedicatedTaskAffinityInsteadOfLauncherTask` to assert the resolved affinity is distinct from the app/Launcher default affinity.
- Commits: `25cb21d` (manifest), `14143ae` (regression test), `990b519` (README package correction).
- Branch 024 workflow [#1666](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/50020846411) completed successfully on `f503e43047ea491c2d3c044f81c3815cc4b9f697`: Launcher, Firewall and Reader test suites passed; debug APK assembly and artifact upload succeeded. This is CI evidence only; physical-device Back/task-stack QA remains pending.
- Branch 023 workflow #1659 remains stuck/reported in progress at APK assembly after all 719 unit tests passed. Its logs are not currently available while the job is active.
- Physical-device back-stack verification remains pending.
