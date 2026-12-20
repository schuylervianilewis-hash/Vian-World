# RECEIPTS_130 — Branch 025 Reader, Handle, Icon Picker & Recording Reliability Fixes

**Date:** 20 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/025-sidebar-reader-shield-fixes`  
**Base audited commit:** `7c829f0524800635d07a3e61351cb10c402ed670`

## Scope implemented

### Reader fold responsiveness
- Removed the progress checkpoint from the Reader's visual fold transition.
- Kept the retained Reader instance and view tree; fold still pauses Reader auto-scroll and suppresses visual updates.
- Normal debounced reading-progress persistence and explicit durable sleep/save paths remain intact.
- This reduces work on fold but is not a physical-device timing result.

### Shared icon picker theme compatibility
- Replaced the shared top-level choice dialog's Fossify AppCompat builder dependency with a platform AlertDialog builder.
- Updated the installed-app and symbol chooser dialogs to create AppCompat dialogs using an AppCompat DayNight dialog context, rather than requiring the hosting Activity itself to inherit Theme.AppCompat.
- Kept the same four choices and existing caller-owned icon persistence.

### Landscape handle navigation insets
- Side handles now reserve the corresponding stable left/right navigation inset in landscape as well as portrait.
- Updated the helper regression assertions for left- and right-side landscape navigation bars.
- Stable insets are used so gesture/immersive visibility changes do not cause the handle to drift into the navigation strip.

### Call Recorder
- Changed the default audio source to MIC in settings and engine fallback only when no saved preference exists. Existing saved source selections are preserved.
- Updated the settings label to identify Microphone as the recommended default.
- Added a narrow FileProvider mapping for `Music/.Records/`, matching the app-private default recording directory used by the recorder. SAF/custom-folder URIs continue to be shared directly.

### Privacy & Security picker
- Kept the toolbar fixed and moved the option rows into a vertically scrollable region with bottom content padding.

## Code commits

- `6048a655e299e035195848701ab47b817f1f2853` — FileProvider mapping for private recordings.
- `4aacbbd28c9f23e3519233b2bb398ccd6d58aec9` — MIC default in recorder settings.
- `042284941d6c847140c7aa5fdf774f546ada8891` — MIC default in recorder engine.
- `236d372448ad61925d66d3dca8a31c67dcf1bcee` — remove fold checkpoint from Reader presentation transition.
- `107ab6ea614ef91cfb7e61ad9a5f66791db84147` — platform-compatible shared icon choice dialog.
- `df0e53f33169e91b86f3d36bee600133fa08414d` — scrollable Privacy & Security picker.
- `842a246cffba625446f894ae3258507a2f54e8ec` — stable navigation inset handling for landscape handles.
- `411a24da6cb384071d892233187bfb86d44e9019` — landscape handle inset regression assertions.
- `8b7936955b264c1dbd218087d67f830a035f35b1` — AppCompat context for installed-app icon chooser.
- `88b7afbcfeefa4b34b887b49027310efd64873a2` — AppCompat context for symbol icon chooser.

## Verification

- GitHub Actions workflow #1719 was triggered for source commit `88b7afbcfeefa4b34b887b49027310efd64873a2`.
- At receipt creation, workflow status was still in progress; test results, APK assembly, and artifact upload are not yet verified.
- No local Gradle build was possible in this environment because direct GitHub network access from the local container was unavailable.
- Physical-device QA has not been performed.

## Required device QA

1. Fold/unfold Reader repeatedly in Library, Folder Browser, and Reading. Confirm the same content and position remain and compare response time with LiteReader.
2. Confirm TTS continues while folded and controls return correctly on unfold.
3. Open Change Icon from Launcher, Sidebar mini-app editing, and Sidebar folder editing. Exercise Gallery, Apps, Symbols, and Reset under the Sidebar Activity theme.
4. In landscape, test left and right handle positions with gesture navigation, three-button navigation, and immersive/hidden navigation; rotate both directions and confirm the handle avoids the navigation strip.
5. Share a recording from the default `.Records` directory to at least two receiver apps. Repeat with a SAF/custom folder and confirm the receiving app can read the file.
6. On a clean preference state, confirm MIC is selected by default. Confirm a manually selected alternate source remains selected after restart. Verify actual recording input; MIC does not bypass Android/OEM call-audio capture restrictions.
7. Open Privacy & Security on a short display and with large font scaling; confirm all options remain reachable while the toolbar stays fixed.

## Boundaries

- No merge to `main`.
- No new branch created; Branch 025 numbering and identity are unchanged.
- No blueprint or Master Plan changes.
- No credentials, signing keys, or keystores were added.
