# Playback start corrective follow-up

User report: nothing plays after the audit update. Baseline: `465e24f09ca6aa9184e8edfc643e0c64bf178422`.

## Findings before changes

The audit inserted a suspending Room queue write between `MediaController.setMediaItems` and `prepare`/`play`. A slow write delays both transport commands; a write exception escapes the Main coroutine and prevents them entirely. Reading a controller timeline for this write also unnecessarily relies on its optimistic timeline before session acknowledgement.

Separately, startup `restoreSavedQueuePaused` performs multiple asynchronous reads and local-file checks, then unconditionally installs its saved timeline and sets `playWhenReady=false`. It can complete after a user playback request. The radio lookup added in the audit widens this existing race. These are confirmed source-level defects; without the affected device's error/logs they are not proof of the sole cause of the user's report.

## Changes

- `playback/PlaybackStart.kt`: send set/prepare/play contiguously before any queue persistence; persist the requested local-ID projection (including duplicate occurrences), not a controller snapshot. Report persistence exceptions without stopping audio or crashing the coroutine; preserve cancellation.
- `playback/PlaybackController.kt`: use this start sequence, preserve stream-only durable-queue clearing, and surface other startup failures instead of allowing an uncaught command-coroutine exception.
- `playback/PlaybackService.kt`: startup restoration is allowed only for an untouched empty paused player. Recheck a main-thread mutation revision after the final asynchronous read; timeline or play/pause changes invalidate pending restoration, including a fresh queue subsequently cleared.
- `PlaybackStartTest`: eight regressions exercise Player transport calls using a recording Player test double, blocked/failed persistence, requested-ID persistence, streams, cancellation, transport failures and delayed restore ownership. These are command/policy regressions, not real decoder or device playback tests.

## Verification

Required test manifest: **372 tests / 33 suites**, including all 364 prior tests. Android test/build/lint and R8 checks run in CI only, pinned to the final pushed SHA; final results are provided in the handoff. No Room/entity/schema/migration/manifest/permission changes, no library clearing or user-data reset. No merge/release. Unrelated engineering audit left untouched.

Physical-device audio output, actual MediaController/service Binder connection, OEM/SD/SAF permissions and decoder behavior remain unverified here. If the issue persists, capture the displayed playback error and device/Android/build details before further changes; do not ask the user to clear app data or reinstall as a substitute for diagnosis.
