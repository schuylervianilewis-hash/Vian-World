# Vian World — Branch 028

**Branch number:** `028`  
**Branch role:** Reader retained folding/TTS continuity, Sidebar editor reliability, Add Element capability correction, launcher cache stability, Shield/backup/symbol-picker crash fixes, and preservation/regression verification.  
**Based on:** `feature/027-internet-pause-respects-trackercontrol-bypass-20261220` (`027`)  
**Base commit:** `4a4c9c33fde1f724d97ee56fdd4378b25f7709a1`  
**Implementation plan:** `docs/implementation/BRANCH_028_PLAN.md`  
**Default branch:** `main` (`000`)  
**Series:** Viabhron  
**Creator:** Lewis  
**Package:** `shura.el.viabhronicat`

## Purpose

A staged reliability and regression branch. Changes are isolated by phase and checked before the next phase begins. Existing Vian-World Reader TTS, text selection, chapter navigation/recovery, floating mini-app, Shield, and Internet Pause behavior must be preserved. RHVoice TTS/STT, Autofill, Security Vault Favorites, and local bookmarks are implemented in the separate Vianboard repository and are not part of this branch.

## Scope and boundaries

See [the phase plan](docs/implementation/BRANCH_028_PLAN.md) for exact implementation gates. No merge to `main`, no historical branch renumbering, and no credentials/signing material.

## Verification

Verification status is maintained in the phase plan and a numbered receipt. CI results do not substitute for physical-device QA.
