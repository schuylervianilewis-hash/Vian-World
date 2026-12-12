# Receipt 125 — Branch 019 Reader performance, selection, navigation and Tracker backup

**Date:** 13 December 2026  
**Repository:** `schuylervianilewis-hash/Vian-World`  
**Branch:** `feature/reader-performance-selection-navigation-20261213` (`019`)  
**Base:** Branch 018, `47978b946c25c75a13824a0633ac67186bca9af6`  
**Head at receipt creation:** `0cfa563c4394f4cacf015c986370f23e5a82758b`  
**CI run:** [GitHub Actions run 49019957332](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49019957332)

## Scope

Consolidated and implemented the 29-item Reader worklist: startup/performance, lazy screen and panel construction, selection menu reliability, chapter-boundary navigation, TTS/auto-scroll behavior, compact UI, recovery preservation, Tracker backup hardening, regression tests and device QA planning.

All implementation was done directly in GitHub. No Google AI Studio changes were made. Branch 019 is separate from `main`; no merge was performed. The only `main` change was the required README branch-directory entry recording Branch 019 and the next number 020.

## Targeted implementation

- Deferred Library, Reading view, embedded/full File Browser, TOC, Bookmarks and Search-in-Book construction until needed. Cold last-book auto-open uses a lightweight placeholder and avoids building the unused Library tree; it falls back to Library when no usable book is found.
- Preserved warm Reader instances, stale-aware Library refresh, SAF/DocumentFile behavior, IO-dispatched folder listing, the 21-chapter rolling cache, single-line chapter/percentage progress, seekbar behavior, undo/high-water progress and CLOSED-vs-SLEEPING recovery.
- Improved custom text-selection popup timing with delayed retries and bounded placement; retained Bookmark, Share, Dictionary and Close actions. Lite Reader was used as a behavior reference, not copied as a filesystem implementation.
- Made chapter-edge landing explicit: next chapter starts at the beginning; previous chapter from the beginning edge lands at the end of the previous chapter. Preserved the one-second hold, progress ring, cancellation and generation guards.
- Added a distinct Book Info action beside Chapter List; existing touch target sizes were not reduced.
- Deferred Android TextToSpeech initialization until playback; preserved speech-rate preferences; added word-range highlighting with paragraph fallback, actual utterance-completion progression, reveal-only-when-needed scrolling and hidden/folded visual suppression. TTS playback is not stopped merely because the Reader host is folded/paused; the engine is shut down on Reader release.
- Kept auto-scroll on-demand and stop scheduled work on pause/release.
- Hardened Tracker backup with persisted UUID origin keys, idempotent import matching, monotonic progress/finished-state merging, metadata-edit timestamp precedence and safe local EPUB link resolution. Normal imports ignore foreign database-local EPUB IDs; exact rollback restores a link only when the local EPUB row still exists. Schema-v1 settings-only archives remain supported.
- Backup boundaries remain: Tracker progress, finished state, metadata, ratings, comments and timestamps included; EPUB binaries, library rows, Reader resume position and SAF grants excluded.

## Files changed

- `app/src/main/java/com/example/feature/reader/ReaderMiniAppInstance.kt`
- `app/src/main/java/com/example/feature/reader/ReaderLibraryView.kt`
- `app/src/main/java/com/example/feature/reader/ReaderReadingView.kt`
- `app/src/main/java/com/example/feature/backup/ReaderSettingsBackupModule.kt`
- `app/src/test/java/com/example/feature/reader/ReaderMiniAppTest.kt`
- `app/src/test/java/com/example/feature/reader/ReaderArchitectureAndBackupTest.kt`
- `app/src/test/java/com/example/feature/backup/ReaderSettingsBackupModuleTest.kt`
- `.github/workflows/build-debug-apk.yml` (independent timed test steps; continue to APK assembly/report upload; final status still fails if any suite fails)
- `blueprint/BLUEPRINT.md`
- `work-in-progress/READER_PERFORMANCE_SELECTION_NAVIGATION_PLAN.md`
- Branch 019 `README.md`; `main` `README.md` branch directory only.

## Regression coverage

- Lazy Reader screen and panel creation, full File Browser deferred construction, separate Book Info and Chapter List, symbol-only TTS controls.
- Chapter-edge navigation target resolution for next-at-start and previous-at-end, including boundary behavior.
- Tracker merge semantics and safe EPUB link resolution for normal import versus exact rollback.
- Cold auto-open fallback tests updated to await the auto-open job before checking the Library fallback.

## CI status at receipt creation

- Launcher unit tests: **passed** in run `49019957332`.
- Firewall unit tests: **in progress** in run `49019957332`.
- Reader app unit tests: **pending**.
- Debug APK assembly/artifact: **pending**.
- The Branch 018 baseline run at commit `47978b946c25c75a13824a0633ac67186bca9af6` showed three existing `ActivitySettingsTest` failures caused by an AppCompat theme requirement. No Firewall product code was changed in Branch 019.
- The workflow was separated into launcher, Firewall and Reader test steps so an upstream test failure cannot prevent the Reader suite from being attempted. APK assembly and report upload are attempted independently; the final step returns failure if any suite fails.
- No local Gradle build was run. No APK or build artifact was committed.

## Follow-up — APK pipeline test fixes (13 December 2026)

After CI run [49020504821](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49020504821) exposed test compilation/setup failures, two targeted test-only fixes were committed:

- `a0274a6098d84971ae35ba4d7842949edb16489b` — Reader test now checks the resolved chapter index/fraction without constructing the nested companion-object type, and wraps both pairs of suspend test-helper calls in `runBlocking`.
- `82580d6bc9b6a6ea9103795ac3b6c9e1d75e5812` — Firewall `ActivitySettingsTest` applies `R.style.AppThemeRed_NoActionBar` to the Robolectric application context, matching the Activity theme. No Firewall production code changed.

The current Branch 019 head is `82580d6bc9b6a6ea9103795ac3b6c9e1d75e5812`. Follow-up CI run [49027122665](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49027122665) was still running its Launcher unit-test step when this receipt update was prepared. Firewall tests, Reader tests, APK assembly and artifact upload are not yet verified for this commit. Do not mark the pipeline fixed until the run completes and its logs confirm all suites and artifact steps.

## Follow-up — KSP resolution repair and CI run 49033670078 (13 December 2026)

- KSP plugin resolution now succeeds after the targeted Gradle repository-filter and duplicate-classpath corrections. The final commit tested was `acd04e063eff87df321bdbf21de380fb63b32530`.
- Launcher unit tests: **passed**.
- Firewall unit-test task: **failed before tests could execute** because Maven Central returned HTTP 429 Too Many Requests downloading `org.robolectric:nativeruntime-dist-compat:1.0.19`.
- Reader unit-test task: **failed before tests could execute** because Maven Central returned HTTP 429 Too Many Requests downloading `org.robolectric:nativeruntime-dist-compat:1.0.20`.
- Debug APK assembly: **passed** (`BUILD SUCCESSFUL`). APK artifact `vian-world-debug` uploaded successfully; artifact ID `16641364940`, ZIP size 53,305,705 bytes, retention through 26 December 2026.
- Workflow run [49033670078](https://github.com/schuylervianilewis-hash/Vian-World/actions/runs/49033670078) ended **failure** because the workflow correctly gates success on all three test suites. The two affected suites have unknown test outcomes; this run is an external dependency rate-limit failure, not proof of test assertion failures.
- No further source changes were made after this run. Retry the workflow when Maven Central rate limiting has cleared; do not skip tests or treat the APK artifact as a green pipeline. Physical-device QA remains pending; Branch 019 remains unmerged.

## Verification limits and device QA

Automated CI does not replace physical-device QA. Still required:

1. Verify text-selection handles and Bookmark/Share/Dictionary/Close menu actions on-device.
2. Verify edge hold and arrow navigation at both chapter boundaries; confirm next starts at the beginning and previous-from-start lands at the end.
3. Compare cold/repeat Reader startup, Library, File Browser and fold/unfold timings. Do not claim a speedup until timings are measured.
4. Verify SAF permission flow for embedded and full File Browser.
5. Verify TTS start/pause/stop, word-range callback support and paragraph fallback, folded playback and highlight restoration on unfold.
6. Verify auto-scroll pause/resume and cleanup.
7. Verify recovery after sleep/wake and process death.
8. Verify Tracker backup repeat-import idempotence, metadata precedence, high-water progress and safe EPUB link behavior with real local EPUB rows.

## Safety and scope

- No credentials, keystores or secrets were accessed or committed.
- No build artifacts were committed.
- No product changes were made to Firewall, Sidebar or Map; only the Branch 019 CI workflow was adjusted to isolate test suites and preserve APK diagnostics.
- No per-word, per-frame, per-scroll or per-touch log spam was added; no reading content, book titles, comments, selected text, EPUB paths or SAF URIs should be logged.
- Branch 019 remains unmerged and awaits CI completion and physical-device QA.