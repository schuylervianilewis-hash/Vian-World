# Vian World — Branch 038

**Branch number:** `038`  
**Branch role:** Single-press earphone/media-button pause and resume for Reader TTS.  
**Based on:** Branch 037, `a99ecfba868173c2be8054b1ef375213f1dad4b1`  
**Default branch:** `main` (`000`)

See [Branch 038 plan](docs/implementation/BRANCH_038_PLAN.md) for scope and validation gates.

## Scope

- Add an Android framework MediaSession to the existing Reader TTS playback service.
- Route single headset-hook and media play/pause presses to Reader TTS pause/resume.
- Keep the session active while TTS is playing or paused; deactivate it when playback stops.
- Consume key-up/repeat events and do not implement next/previous or double-press actions.
- Keep folded/unfolded UI, notification appearance, service process and existing resume-position logic unchanged.
- Protect pause/resume commands received while a chapter is still loading.

## Boundaries

No Media3 dependency, new manifest permission, audio-focus policy change, UI change, notification redesign, paragraph/chapter skip, or unrelated Reader changes.

## Status

Implementation pushed for CI validation. Physical-device headset testing is required because OEM Bluetooth/wired headset routing cannot be fully verified in unit tests.
