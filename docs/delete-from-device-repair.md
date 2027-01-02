# Delete from Device repair

## Pre-change investigation
Trace: existing SongFile/selection confirmation in MainAppShell → LibraryViewModel.deleteTracks(deleteFiles=true) → AppContainer.fileOperations → LibraryFileOperations persisted ledger → AndroidAudioFileAccess → ContentResolver / MediaStore PendingIntent → rememberAudioDeleter activity result → token-bound consentResult → verified completion → playback eviction + Room cleanup + scanner projections.

Inspected NeoPlayerDatabase (v8, explicit non-destructive migrations), Track/Playlist/Queue/Lyrics/FileOperation DAOs and entities, MediaStoreScanner, MediaStoreSnapshotReader, AndroidAudioFileAccess, LibraryFileOperations, MainAppShell, AudioDeleter, SongActions, LibraryViewModel and their existing tests.

The old path already invokes physical deletion and Android consent; it is NOT a database-only delete. Confirmed gaps: URI classification accepts only content://media/<volume>/audio/media/<id>, rejecting file/download collections; no platform MediaStore resolution for imported document aliases/shared file URIs; alias rows are not grouped/cleaned after deleting the same underlying item; no immediate ViewModel request guard or general progress indicator; an unreadable pre-query prevents even requesting system authorization; direct deletion success trusts the provider count without a post-delete presence check. Cancellation/failed native deletion generally already retains rows. The exact failing URI/vendor on the user's device is not available, so these are confirmed code-path defects, not a claimed device reproduction.

Implementation and verification results will be recorded below. An additive v8→v9 migration pins the exact resolved target in the existing operation ledger before consent; the original source URI remains the stale-identity guard. This is necessary to verify deletion after document aliases disappear or after process death. No destructive migration, raw shared-file deletion fallback, or UI redesign is used.

## Repair implemented
- AndroidAudioFileAccess resolves document URIs using Android's official `MediaStore.getMediaUri`, accepts item-level Audio/Files/Downloads MediaStore collections, resolves merged-volume aliases using the provider volume, and resolves legacy shared file imports only by an exact indexed DATA match. It never guesses by title/display name and never unlinks a shared filesystem path. App-private files and granted SAF document deletion remain supported.
- Android 10 retains direct ContentResolver deletion with RecoverableSecurityException consent and one post-approval retry. Android 11+ retains `MediaStore.createDeleteRequest` and StartIntentSenderForResult; it verifies actual absence rather than deleting a second time on approval. Unknown read inventory no longer prevents asking Android for authorization. Missing items are reported and retained rather than claimed as a successful delete.
- A new default-empty `targetUri` on the EXISTING file-operation ledger pins the resolved provider target before showing consent. The original source URI remains the identity-change guard. The v8→v9 migration is a single ALTER TABLE ADD COLUMN; no destructive migration or library rebuild. Older pending operations and their tokens remain intact. The actual KSP-generated v9 schema is committed, and the CI schema gate now checks the declared database version instead of hardcoding v8.
- Only aliases proven to refer to the same volume/MediaStore row join the operation; identical fingerprints at different URIs are NOT evidence that two copies are the same physical file. Native requests are bounded to 500 physical identities. Duplicate selection IDs and aliases do not cause duplicate direct deletes.
- Only after confirmed physical absence: evict playback occurrences; remove playlist links, lyrics, feature cache and the track row; prune queue references; detach completed local download records from the deleted file; rebuild albums/artists. Retain listening history and artwork referenced by history or another track. Only orphaned artwork files directly owned by the scanner's extraction directory are eligible for removal. A playback-controller disconnection cannot leave a successfully deleted file permanently blocked in the operation ledger.
- The scanner's existing mutation mutex serializes reconciliation and Room updates with deletion. The file is gone from MediaStore, so a new authoritative scan cannot import it again. No library-wide clearing or suppression of real, newly created audio is used.
- Existing confirmations and Remove from Neo behaviour are preserved. Destructive actions are disabled while an operation is active; a synchronous ViewModel busy guard supplements the durable coordinator lock. An indeterminate progress indicator describes processing/waiting for authorization. Existing snackbars report per-batch success/failure/cancellation; launch exceptions are no longer silently disguised as user denial. Settings retains existing Continue/Cancel recovery controls.

## Exact changed files
Production:
- `app/src/main/java/com/neoplayer/app/data/media/AndroidAudioFileAccess.kt`
- `app/src/main/java/com/neoplayer/app/data/media/LibraryFileOperations.kt`
- `app/src/main/java/com/neoplayer/app/data/media/MediaStoreScanner.kt`
- `app/src/main/java/com/neoplayer/app/data/local/Entities.kt`
- `app/src/main/java/com/neoplayer/app/data/local/Daos.kt`
- `app/src/main/java/com/neoplayer/app/data/local/NeoPlayerDatabase.kt`
- `app/src/main/java/com/neoplayer/app/ui/viewmodel/LibraryViewModel.kt`
- `app/src/main/java/com/neoplayer/app/ui/screens/MainAppShell.kt`
- `app/src/main/java/com/neoplayer/app/ui/components/AudioDeleter.kt`
- `app/src/main/java/com/neoplayer/app/ui/components/FileOperationDialog.kt`
- `app/src/main/java/com/neoplayer/app/ui/components/NativeOverlays.kt` (default-enabled action now supports disabled semantics; visuals unchanged)

Tests, schema and evidence:
- `app/src/test/java/com/neoplayer/app/data/media/AndroidAudioFileAccessTest.kt`
- `app/src/test/java/com/neoplayer/app/data/media/LibraryFileOperationsTest.kt`
- `app/src/test/java/com/neoplayer/app/data/local/NeoPlayerDatabaseMigrationTest.kt`
- `app/src/test/java/com/neoplayer/app/ui/components/SongActionsUiTest.kt`
- `app/src/test/resources/schema-v8.json` (unaltered historical schema fixture)
- `app/schemas/com.neoplayer.app.data.local.NeoPlayerDatabase/9.json` (generated by Room KSP)
- `.github/workflows/android-ci.yml` (schema verification follows declared Room version)
- `ci/required-test-suites.json` (increased minimum coverage, no weakened gates)
- `docs/delete-from-device-repair.md`

## Verification scope
- Local CI-tool tests: **84 passed**; `git diff --check` passed.
- Final code revision: **`50081781316a930a79fc5d6752c5a59d5e165c62`**.
- **958 Android unit/Robolectric tests, 0 failures, 0 errors, 0 skipped**, including 44 file-operation, 22 native-boundary, 12 migration and 17 song-action UI tests.
- Android lint, declared-version Room schema comparison, debug APK build, permission boundary and debug identity checks passed.
- Exact-source release/R8/signing/publication evidence: [workflow 53286122998](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/53286122998). Publication is gated on successful signed/minified APK/AAB builds, R8 verification, permanent production certificate validation and matching test-source evidence. Refer to that run for the final release-job result; no failed or unverified job is treated as passing.
- PR checks independently passed for the same code. A subsequent documentation-only commit records these results; production source is unchanged.
- Intermediate validation caught a missing Compose layout import, two provider/schema test-harness assumptions, and an exact-query assertion that was overwritten by the later volume lookup. All were corrected; no failing assertion or required suite was removed. The mandatory suite minima increased from the baseline.

Added regressions exercise: item-level MediaStore Audio/Files/Downloads URIs; merged volume and exact indexed-path resolution; native PendingIntent creation; unknown/denied inventory; document alias grouping and persisted target survival after source resolution disappears; same-fingerprint distinct copies kept; Android10 approval retry and alias cleanup; Android11/12/13/newer policy cancellation; direct provider success with unverified absence rejected; callback failure recovery; actual sandbox filesystem unlink + Room removal + rescan for `.mp3`, `.flac`, `.wav`, `.m4a` extension fixtures; cached feature/download/artwork cleanup and retained history artwork; additive migration of pending requests; disabled confirmation actions. Existing tests cover mixed batches, >500 selections, stale/duplicate callbacks, missing files, denied consent, relationship/queue order preservation, exclusion/rescan and scanner reconciliation.

### Honest device coverage and remaining manual checks
Robolectric uses the pinned SDK36 runtime. Injected policy SDKs cover API29,30,31,32,33,36; these are NOT separate Android OS/device runs. File-format extension fixtures test deletion, not audio decoder support. Music/Download/Podcasts/Recordings paths and other-app ownership/consent are represented by controlled providers, not a real other-app UID on a phone.

Before claiming device certification, run the following on actual Android10,11,12,13 and a current release: MP3/FLAC/WAV/M4A in Music, Downloads, another indexed folder and removable storage where supported; files created by another app; single/batch confirmation approve/cancel/deny; missing/revoked files; rotate/recreate/process loss during consent; active playback and duplicate aliases. Check the system Files app and a fresh MediaStore query to confirm physical absence, then rescan Neo and confirm no row returns. Confirm unrelated playlist/favourite/history/artwork entries remain. No connected device/emulator or cross-UID physical storage test has been run in this workspace; passing Robolectric and a signed build do not substitute for that matrix.
