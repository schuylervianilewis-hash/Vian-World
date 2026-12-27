# RECEIPTS_139 — Branch 038 Reader TTS Earphone Media Buttons

**Date:** 27 December 2026  
**Branch:** `feature/038-reader-tts-earphone-media-buttons-20261227`  
**Base commit:** `a99ecfba868173c2be8054b1ef375213f1dad4b1`

## Approved scope

Implement single-press earphone/headset play-pause for Reader TTS, whether Reader is folded or unfolded. No double-press or skip actions. No coding outside the Reader TTS playback service and focused tests/documentation.

## Source findings

- Reader TTS already runs in `ReaderTtsPlaybackService` in `:heavy`, independent of Reader fold/unfold lifecycle.
- The service already runs as a media-playback foreground service and uses media audio attributes.
- It had no Android MediaSession, so Android had no explicit Reader playback session to receive headset media-button commands.
- Existing service pause/resume preserves a character offset and resumes from that chunk/offset.

## Changes

- Add Android framework MediaSession to `ReaderTtsPlaybackService`.
- Expose active/paused/playing state and current book/chapter metadata.
- Route single media play/pause and headset-hook presses to the existing pause/resume methods.
- Consume key-up/repeat events and deliberately ignore next/previous keys.
- Deactivate the session when TTS stops and release it when the service is destroyed.
- Prevent a pause during asynchronous chapter loading from being overwritten by the initial play request.
- Add focused unit tests for media-button mapping.
- No manifest permission or new library required.

## Files

- `app/src/main/java/com/example/feature/reader/ReaderTtsPlaybackService.kt`
- `app/src/test/java/com/example/feature/reader/ReaderTtsMediaButtonPolicyTest.kt`
- `README.md`
- `docs/implementation/BRANCH_038_PLAN.md`
- `receipts/RECEIPTS_139.md`

## Verification

Pending GitHub Actions after commit. No local build or physical-device test has been performed from this workflow.

## Device QA required

1. Start TTS, fold Reader, single-press earphone button; confirm pause.
2. Press again; confirm resume from near the paused spoken position, not paragraph/chapter start.
3. Repeat unfolded and with screen off.
4. Test both wired and Bluetooth headsets where available.
5. Confirm double-press does not skip text or chapter.
6. Stop TTS and confirm the media session releases so normal music-player controls work again.
7. Test when another music app has an active session; note Android/OEM routing and audio-focus behaviour.

Do not merge into `main` until CI and device QA pass.
