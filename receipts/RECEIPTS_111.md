# Receipt 111 — Reader Resume Persistence Test Determinism

**Date:** 2026-12-04  
**Repository:** schuylervianilewis-hash/Vian-World  
**Branch:** feature/knitting-photo-recorder-20261204  
**Base:** 5c663278ad755fb0e2dda2e9461eba4b1b89a08a  
**Implementation commits:** 1d7d7e428f375242e55db371e27476ae6197f7d7; 605e56cc544d52ad2392434fbb976270e4298351

## Diagnosis

Run #887 failed in `ReaderArchitectureAndBackupTest.testPreventFalseNextProgressShortChapterCompletionAndResumeSeparation`: expected `lastReadScrollY = 420`, observed 0. The test's helper launched `saveReadingProgressAsync()` on `LibraryRepository.persistentIoScope`, a repository-owned IO scope independent of the Reader view's `awaitPendingJobsForTesting()`. The test then polled the fake DAO with a two-second timeout. This was an asynchronous test race; the failure did not establish a production persistence defect.

## Correction

- Changed `ReaderReadingView.simulateUserScrollForTesting` to a suspend helper.
- The helper still simulates meaningful user activity and high-water progress.
- It now writes the same crash-safe SharedPreferences resume checkpoint used by the real scroll listener, then awaits `LibraryRepository.saveResumePosition()` directly.
- Removed the test's wall-clock polling and `Thread.sleep`; the database assertion now follows completion of the persistence operation.
- No production scroll listener, repository persistence implementation, resume policy, or Tracker high-water logic was changed. Only the test-only simulation helper and its test were changed.
- No blueprint change was warranted: this is a test synchronization correction, not a feature or architecture change. No Log Keeper code or logging was changed.

## Files changed

- `app/src/main/java/com/example/feature/reader/ReaderReadingView.kt`
- `app/src/test/java/com/example/feature/reader/ReaderArchitectureAndBackupTest.kt`

## Validation

- Re-fetched both files from the live branch after committing and verified the suspend helper, checkpoint + awaited database write, and removal of the polling loop.
- Branch HEAD verified as `605e56cc544d52ad2392434fbb976270e4298351`.
- GitHub Actions run #889 (ID `47386658857`) was triggered for that exact HEAD. At receipt creation, setup/checkout/JDK/Android SDK/Gradle cache had passed and the Firewall Rust toolchain installation was still in progress. Unit tests and APK assembly had not yet run. Do not claim CI success or an APK until the run completes.
- No local Gradle execution was available.
- No on-device QA performed.

## Remaining verification

- Confirm run #889 completes all launcher, Firewall and app unit tests.
- Confirm debug APK assembly and artifact upload complete.
- If CI fails, inspect the exact failure before making further changes.
- Physical-device QA remains outstanding.
