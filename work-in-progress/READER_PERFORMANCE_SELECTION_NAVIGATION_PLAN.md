# Reader Performance, Selection, Navigation and Backup Plan — Branch 019

**Status:** Source implementation completed; GitHub Actions verification in progress; physical-device QA pending.
**Branch:** `feature/reader-performance-selection-navigation-20261213` (`019`)
**Base:** `feature/firewall-settings-appbar-repair-20261212` (`018`), commit `47978b946c25c75a13824a0633ac67186bca9af6`.
**Date:** 13 December 2026.

This plan consolidates the Reader tasks gathered from the project checklist and prior Reader audits. GitHub is the implementation source of truth. This branch is a targeted continuation of Branch 018; it does not import an older branch wholesale, alter Google AI Studio, change unrelated Firewall/Sidebar/Map behavior, or merge into `main`.

## A. Startup, loading and lifecycle

- [x] **1. Faster startup:** construct only the screen needed. When a last-book auto-open is pending, show a lightweight loading state and avoid creating/loading the unused Library tree. Fall back to Library if no usable last book is found.
- [x] **2. Fast fold/unfold:** retain warm Reader view instances; compare preference snapshots before refreshing; suspend TTS highlight/scroll work while the host is paused or hidden, then restore the current highlight when visible.
- [x] **3. Lazy initialization:** Library only when required; Reading view when a book opens; embedded and full File Browser on first use; TTS engine on first speech; TOC, Bookmarks and Search-in-Book panels on first open; auto-scroll work only after the user starts it.
- [x] **4. Library and File Browser loading:** preserve Recent/All Books; keep stale-aware refresh instead of rescanning on every return; defer File Browser construction; preserve SAF/DocumentFile permissions and IO-dispatched directory listing.
- [x] **5. Resource management:** stop auto-scroll callbacks on pause/release; stop and shut down TTS on Reader release; cancel selection popup retries; dismiss transient popups; release only views that were actually created.

## B. Reading, selection and navigation

- [x] **6. Text selection and context menu:** retain selectable TextView and custom ActionMode; retry popup presentation briefly after Android updates selection; preserve Bookmark, Share, Dictionary and Close actions; clamp popup placement to the screen.
- [x] **7. Chapter boundaries:** next chapter opens at fraction `0`; a previous-chapter edge transition from the start of the current chapter opens the previous chapter at fraction `1`. Previous arrow-button semantics remain independent. Reset the scroll container at load start and retain chapter-load generation guards against stale restore jobs.
- [x] **8. Edge gesture reliability:** preserve the one-second hold, direction-aware progress ring, release/reversal/edge-departure cancellation and first/last chapter limits.
- [x] **9. Progress display:** preserve the one-line chapter count and percentage label and keep seekbar touch/preview behavior.
- [x] **10. Rolling chapter cache:** preserve the existing 21-chapter rolling cache; no parser/cache redesign in this branch.
- [x] **11. Bookmarks:** defer overlay creation; preserve bookmark CRUD, selected-text bookmark flow and chapter navigation.
- [x] **12. Table of Contents:** defer panel creation; preserve chapter selection/navigation. Keep Chapter List separate from Book Info.
- [x] **13. Search in Book:** defer panel creation; preserve existing search/results and navigation behavior.
- [x] **14. Undo and progress:** preserve undo state and Tracker high-water progress; chapter load reset is programmatic and does not count as user reading activity.

## C. TTS and auto-scroll

- [x] **15. On-demand TTS:** create Android TextToSpeech only when playback starts; apply the existing speech-rate preference; stop/shutdown the engine on Reader release.
- [x] **16. Compact controls:** symbol-only Play/Pause and Stop controls with accessible content descriptions; preserve speech-rate configuration.
- [x] **17. Highlighting:** use `UtteranceProgressListener.onRangeStart` for word highlighting where supported; use paragraph highlighting as fallback; reveal the current word only when it leaves the viewport; advance on actual utterance completion rather than guessed durations.
- [x] **18. Folded playback:** TTS continues while the host is paused/folded; skip hidden highlight churn and scrolling; retain the latest word/paragraph offsets and restore the current highlight when visible again.
- [x] **19. Auto-scroll:** retain on-demand scheduling only; stop scheduled work on pause/release; no idle polling added.

## D. UI and progress

- [x] **20. Separate Book Info:** add a distinct Book Info action; rename the chapter control to Chapter List; keep Book Info out of the TOC action.
- [x] **21. Toolbar density:** preserve the compact existing action row and touch targets; the new Book Info target is 40dp and does not shrink existing controls.
- [x] **22. Progress area:** preserve the compact progress area adjacent to the seekbar.

## E. Recovery and backup

- [x] **23. Last-book recovery:** preserve existing last-book recovery across close/reopen, sleep/wake and process restart; optimize cold auto-open to skip the unused Library tree.
- [x] **24. CLOSED vs SLEEPING:** preserve the existing distinct lifecycle states and warm/cold recovery decision.
- [x] **25. Reader backup:** include Book Tracker records in the modular Reader backup; persist a UUID-backed per-record origin key so repeated exports/imports remain idempotent.
- [x] **26. Backup boundaries:** preserve Tracker progress, finished state, metadata, ratings, comments and timestamps; merge progress monotonically and apply imported metadata only when its edit timestamp is newer. Preserve existing local EPUB links during normal import; ignore foreign DB-local EPUB IDs. Exact rollback restores a link only if that local EPUB row still exists. Keep EPUB binaries, library rows, Reader resume positions and SAF grants excluded. Continue accepting schema-v1 settings-only archives.

## F. Regression and verification gates

- [x] **27. Feature/data preservation:** no wholesale older-branch import; preserve existing Reader bookmarks, search, TOC, progress/undo, recovery, warm-instance and SAF behavior.
- [ ] **28. Performance and automated verification:** complete GitHub Actions build/test workflow; the workflow now runs launcher, Firewall and `:app:testDebugUnitTest` as separate timed steps, uploads reports, and still attempts APK assembly even if tests fail. Review all test reports and compare cold/repeat startup, Library, File Browser, TTS, fold/unfold, memory pressure and process restart. Record workflow URL and outcomes in receipt 125. Do not claim a speedup without measured timings.
- [ ] **29. Physical-device QA:** verify selection handles/context popup and each menu action; both chapter edge directions and arrows; cold/repeat Reader startup; File Browser permission flow; TTS start/pause/stop, range fallback, folded playback and unfold highlight; auto-scroll pause/resume; recovery after process death; backup export/import repeat idempotence, existing local links and safe unlinked imports.

## Build and verification commands

Repository CI is the authority. The documented test command is:

```bash
./gradlew :launcher:testDebugUnitTest :firewall:testGithubDebugUnitTest :app:testDebugUnitTest --no-daemon --stacktrace
```

Debug APK assembly, if the workflow does not already perform it:

```bash
./gradlew :app:assembleDebug --no-daemon --stacktrace
```

Inspect failures and fix only failures caused by Branch 019. Existing Branch 018 failures must be identified separately. A successful CI run does not replace physical-device QA.

## Log Keeper and privacy boundaries

- Log only meaningful lifecycle decisions, load failures, TTS engine errors and backup record counts.
- Do not log book titles, comments, selected text, EPUB paths, SAF URIs, tracker content or other reading data.
- Do not add per-word, per-frame, per-scroll or per-touch log spam.
- No credentials, keystores or build artifacts are to be committed.

## Completion checkpoint

- Branch 019 remains separate from `main`; only the required branch-directory metadata was updated on `main`.
- No Google AI Studio work was performed.
- Automated CI result and device QA remain separate gates; final state is recorded in `receipts/RECEIPTS_125.md`.