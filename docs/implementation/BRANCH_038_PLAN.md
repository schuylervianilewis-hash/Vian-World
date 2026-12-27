# Branch 038 — Reader TTS Earphone Media Buttons

**Branch number:** `038`  
**Branch:** `feature/038-reader-tts-earphone-media-buttons-20261227`  
**Base:** Branch 037, `a99ecfba868173c2be8054b1ef375213f1dad4b1`  
**Scope:** Single-press headset/media-button pause and resume for Reader TTS.

## User-approved behaviour

- A single earphone/headset play-pause press toggles Reader TTS pause/resume.
- Resume continues from the current spoken character offset using the existing pause/resume implementation.
- Works independently of the Reader visual state: folded, unfolded, background and screen-off while the TTS foreground service is active.
- No double-press action, track/paragraph skipping, next/previous behaviour or new UI.
- No change to folded/unfolded Reader controls or notification appearance.

## Implementation

1. Add a framework `MediaSession` to the existing `ReaderTtsPlaybackService` in `:heavy`.
2. Activate the session only while Reader TTS playback is active, including its paused state, so Android can route media buttons to Reader.
3. Publish play/pause/buffering/stopped state and book/chapter metadata to the session.
4. Handle headset hook and media play/pause keys; consume key-up/repeat events to prevent a single physical press toggling twice.
5. Do not handle next/previous keys.
6. Release the active session when playback stops and release its resources when the service is destroyed.
7. Guard the existing asynchronous chapter-load path so a pause received while a chapter is loading is not overwritten by the stale initial `shouldPlay` value.

## Compatibility and safety boundaries

- Uses Android framework `android.media.session.MediaSession`; no new library or manifest permission.
- Retains the existing TTS service, `:heavy` process, foreground-service lifecycle, TextToSpeech engine, Reader UI, folded behaviour, state broadcasts, notification ownership and current character-offset resume.
- No audio-focus policy change; this work only routes media buttons. It does not deliberately pause other players or mix/duck their audio.
- The active Reader media session may become the system's preferred media-button target while TTS is active. When TTS stops, the session is deactivated so normal media routing can resume.
- Bluetooth OEM behaviour varies; physical-device testing is required.

## Tests and validation

- Unit tests cover headset hook, media play/pause, repeat/key-up consumption and ignoring next/previous.
- Run the existing Reader test suite and full GitHub Actions workflow.
- Device QA: wired and Bluetooth headset, folded/unfolded Reader, screen off, pause/resume position, other media app before/after Reader, and stopping TTS releases routing.
- CI cannot prove OEM headset event routing; do not mark complete until physical-device QA.

## Explicitly out of scope

No double press, skip paragraph/chapter, seek, notification control redesign, media browse service, Media3 migration, audio focus changes, Reader UI changes, or unrelated Reader repairs.
