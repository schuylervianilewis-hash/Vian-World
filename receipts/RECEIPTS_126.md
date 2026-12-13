# Receipt 126 — Branch 020 Reader background TTS

**Date:** 13 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/reader-background-tts-20261213` (`020`)  
**Base:** Branch 019, `22d4ef4358ebb2480d120d2c6e151e8806f91a72`  
**Tested commit:** `66ebf1830aa75913f532f9531235c59de0b67997`  
**CI:** [Workflow run 49089986359 / run 1488](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359)

## Scope

Implement Reader TTS starting at the current visible scroll position and continuing as audio-only while the floating Reader is folded or hidden. Unfolding reconnects the Reader view to the same playback session and current spoken position. Branch 019 remains unchanged. No blueprint files were changed.

## Implementation

- Added `ReaderTtsPlaybackService`, a media-playback foreground service in the existing `:heavy` process. It owns Android TextToSpeech, chapter loading, utterance progression, chapter continuation, pause/resume, stop, speech-rate updates, manual chapter seeking and current playback state.
- Added `ReaderTtsTextNavigator` to split text into bounded utterances and preserve exact source character offsets.
- `ReaderReadingView.startTts()` now resolves the first visible text line from the current scroll position and starts the playback service at that source offset.
- Replaced Reader-view-owned TTS engine lifecycle with service commands and a playback-state listener. Explicit Reader release stops playback; folding/pausing no longer shuts down the engine.
- Added folded/hidden visual suppression and state reconnection on unfold. If speech advances to another chapter while folded, the Reader loads the current playback chapter when it becomes visible.
- Updated `FloatingMiniAppWindow.onFold()` and `ReaderMiniAppInstance.onPause()` / `onResume()` to suppress and restore visual updates without pausing the service.
- Tracker high-water progress is recorded after a speech range actually starts, or at chapter completion; starting from a later chunk does not prematurely mark a chapter read.
- Added the private playback notification with Pause/Resume and Stop controls, a monochrome notification icon, and the Android media-playback foreground-service permissions/declaration. Removed the duplicate service declaration.

## Files changed

- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/feature/floating/FloatingMiniAppWindow.kt`
- `app/src/main/java/com/example/feature/reader/ReaderMiniAppInstance.kt`
- `app/src/main/java/com/example/feature/reader/ReaderReadingView.kt`
- `app/src/main/java/com/example/feature/reader/ReaderTtsPlaybackService.kt` (new)
- `app/src/main/java/com/example/feature/reader/ReaderTtsTextNavigator.kt` (new)
- `app/src/main/res/drawable/ic_reader_tts_notification.xml` (new)
- `app/src/test/java/com/example/feature/reader/ReaderTtsTextNavigatorTest.kt` (new)
- Branch 020 `README.md`
- `main` `README.md` branch directory only

## Tests and CI

- Launcher unit tests: passed.
- Firewall unit tests: passed.
- Reader app report: 707 tests, 704 passed, 3 failed. The new `ReaderTtsTextNavigatorTest` passed all 6 tests, including the visible-scroll-position case.
- The three `ReaderMiniAppTest` failures match the previously recorded Branch 019 failures:
  1. `testBringToFrontSkipsRefreshWhenOnlyHiddenOrDetachedWindowsAbove`: `OverlayAccessPolicy.getPrefs()` returns null in the test fixture, causing an NPE.
  2. `readerScreensAndSecondaryPanelsAreCreatedOnlyWhenRequested`: expected TTS button label `▶`, actual empty text. Branch 019 and Branch 020 both construct the button using `createCompactToolButton("▶")`; this remains an unresolved pre-existing test failure.
  3. `testReadingViewMinimalHeaderAndBottomToolbarOrderAndTitle`: expected content description `Chapter List`, actual `Book details and chapters`; this is the known Branch 019 label mismatch.
- The workflow's final gate correctly ended **failure** because the Reader test suite had failures. No test was skipped or weakened.
- Debug APK assembly: passed. Debug APK artifact upload: passed.
- APK artifact: [vian-world-debug](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359/artifacts/16666103964), ID `16666103964`, archive size 53,323,714 bytes, archive SHA-256 `bf97b8a6796b0dac49228e8c9be6ca1b4b455ee6913c8607cd952130b3406c5b`.
- APK extracted from the artifact: 60,477,544 bytes, SHA-256 `16a12a6c083c710b01880ec62cfedca02442b70fe2f2655680d99eea4f19d965`.
- Test reports artifact: [vian-world-unit-test-reports](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49089986359/artifacts/16666415746), ID `16666415746`.
- No local Gradle build or physical-device QA was performed.

## Documentation and branch numbering

- Branch 020 was created from Branch 019 at `22d4ef4358ebb2480d120d2c6e151e8806f91a72`.
- Branch 020 README records its number, purpose, base and TTS scope.
- Main README directory records Branch 020 and identifies Branch 021 as next.
- No blueprint was changed.

## Device QA still required

1. Open a book, scroll well into a chapter, start TTS and confirm speech begins at the first visible line.
2. Fold the Reader during speech and confirm audio continues with the foreground notification available.
3. Unfold and confirm the same session, chapter, spoken word, highlight and scroll position are restored.
4. Test pause/resume, stop, speech-rate changes, manual chapter seek and automatic chapter continuation.
5. Test screen-off playback, notification permission states and multiple installed TTS engines.
6. Close the Reader explicitly and confirm playback stops; folding alone must not stop it.

## Boundaries and separate backlog

- The unresolved floating-handle positioning/visibility issue when Android's bottom navigation bar is absent was added to the Notion backlog; it is not implemented in Branch 020.
- Daily Usage correction refresh, Launcher refresh policy, Force Stop whitelist archive round-trip QA, Notes seventh white swatch, Reader toolbar/progress placement and fold/unfold performance profiling remain separate backlog items.
- Pomodoro, per-Note multi-colour assignment, chapter-edge scroll/navigation correction and landscape side-handle behavior remain user-confirmed done.
- Broader Sidebar/VPN/WireGuard notification ownership consolidation remains deferred.
- No credentials, keystores or secrets were accessed or committed. No APK/build artifacts were committed.