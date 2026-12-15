# Phase 1 — live library synchronization and availability

## Scope

Extends the existing scanner, database and Media3 owners. No separate database,
competing scanner, new playback controller, physical deletion workflow or
recommendation engine. Phases 2–5 remain separate approvals.

## Implemented

- Application-owned observer on the MediaStore authority plus the existing external
  audio collection; concrete-volume additions and removals are not restricted to
  the merged `external` URI. Storage mount/unmount/eject broadcasts also schedule
  reconciliation. Foreground callbacks are debounced; background requests use
  unique WorkManager work plus a 15-minute periodic reconciliation.
- All reconciliation reads/commits serialize through the existing scanner's mutex;
  SAF imports share that mutex. The existing bounded directory hints remain only
  to ask MediaScannerConnection to index files it has not seen, with a bounded wait.
- Concrete external-volume content URIs on Android 10+, with legacy compatibility
  below that. Android 11+ provider version/generation checkpoints avoid unchanged
  inventory work. Manual and periodic reconciliation force a full check. A
  generation/version mutation during enumeration invalidates that volume snapshot.
- Null cursors, exceptions, incomplete cursors, cancelled work and unknown volume
  lists are not empty successful inventories. No absence inference or checkpoint
  advance is permitted for failed volumes. Permission denial and unmounted storage
  have distinct availability states, not deletion semantics.
- Full-content SHA-256 recovery when a provider changes identifiers. Reuse an old
  Room ID only when there is one matching unmatched identity on each side, from
  successfully enumerated volumes. Ambiguous copies and disconnected source
  volumes cannot donate their identities. Normal stable-ID renames/moves update
  location/name without changing favourites, statistics or reference keys.
- Conservative bootstrap of historical generic-external URIs using provider ID,
  size/duration/name and an unambiguous concrete-volume match. Provider-reset URI
  reuse cannot overwrite a historical track: historical identities remain retained
  but unavailable, and URI swaps commit atomically without REPLACE deleting rows.
- Playable library, favourites, search, album/artist, playlist and queue queries
  exclude unavailable tracks. Historical track rows, playlist memberships, lyrics
  and listening events are retained for reconnection. Physical files are never
  deleted by reconciliation or duplicate pruning.
- Local URI preflight before starting, restoring or enqueueing playback. The
  existing service observes availability, cancels crossfade when invalidating an
  item, removes unavailable timeline entries and persists valid queue order. It
  also preflights automatic transitions and checks access after local playback
  failures. Transient network streams remain separate and do not require Room IDs.
- Queue filtering retains repeated-track occurrence order and the selected
  occurrence. Persisted unavailable entries are pruned without reordering survivors.
- Album/artist projections hide empty collections while preserving artist follows,
  biographies and profiles for returning storage. Settled scans do not rewrite all
  projections; mismatched counts after playback preflight are repaired.
- Automatic permission-grant indexing is retained. Existing controls now say
  **Rescan Music Library**, with the same testTags. A Liquid Glass notice distinguishes
  permission, storage, incomplete-check and unavailable-file states. No extra tap
  is required for normal automatic library population.

## Database and permissions

Room **v3 → v4**, additive `MIGRATION_3_4`:

- Track columns: `availability`, `mediaVolume`, `mediaVersion`, `relativePath`,
  `dateModifiedSeconds`, `mediaGeneration`, `audioFingerprint`.
- `library_sync_checkpoints`: volume primary key, provider version and generation.
- Existing track IDs, content-URI uniqueness, playlist references, queue/history,
  downloads and lyrics are preserved. Unavailable identities are retained rather
  than erasing information needed for recovery.
- Existing v1→v2→v3 migrations remain registered. Unsupported downgrades now fail
  closed too; no destructive migration fallback remains in the production builder.
- `4.json` is actual KSP output retrieved from CI, not a hand-invented schema. CI
  requires that the checked-in schema match newly generated output.

No new dangerous runtime/storage permission. Existing READ_MEDIA_AUDIO and legacy
READ_EXTERNAL_STORAGE behavior stays in place. WorkManager uses normal background
scheduling/boot permissions; CI inspects the merged manifest, requires boot
rescheduling support, and rejects MANAGE_EXTERNAL_STORAGE/WRITE_EXTERNAL_STORAGE.
No all-files access, battery-optimization exemption or network requirement is added
for synchronization. minSdk remains 26 (existing support), including Android 10+.

## Changed files

Application/data:

- `NeoPlayerApplication.kt`
- `data/local/Entities.kt`, `Daos.kt`, `NeoPlayerDatabase.kt`
- `data/media/MediaStoreScanner.kt`
- New `LibraryReconciliation.kt`, `MediaStoreSnapshotReader.kt`,
  `LibrarySyncWorker.kt`, `LocalAudioAccess.kt`
- `app/schemas/com.neoplayer.app.data.local.NeoPlayerDatabase/4.json`

Playback and presentation:

- `playback/PlaybackController.kt`, `PlaybackService.kt`
- New `playback/LocalPlaybackValidator.kt`
- `ui/viewmodel/LibraryViewModel.kt`
- `ui/screens/MainAppShell.kt`, `LibraryScreen.kt`, `SettingsScreen.kt`

Build, evidence and documentation:

- `app/build.gradle.kts`, `gradle/libs.versions.toml`, `.gitignore`
- `.github/workflows/android-ci.yml`, `ci/report_tests.py`,
  `ci/required-test-suites.json`, new `ci/required-test-tags.json`
- `ci/tests/test_ci_tools.py`
- Pre-implementation `docs/library-intelligence-architecture.md` and this report

Tests:

- Existing `NeoPlayerDatabaseMigrationTest.kt` extended to seven cases
- New `LibraryReconciliationTest.kt` (18), `MediaStoreSnapshotReaderTest.kt` (14),
  `LibrarySyncIntegrationTest.kt` (11), `LibrarySyncWorkerTest.kt` (4),
  `QueueAvailabilityTest.kt` (3)
- Historical v3 fixture `app/src/test/resources/schema-v3.sql`, extracted from the
  committed v3 schema. Existing v1/v2 fixtures remain intact.

## Executed verification and handoff contract

All Android execution is CI-only. The first Phase 1 run (49449392614 on `0959686`)
compiled and ran 178 tests, with three failures: two newly added migration fixtures
omitted required v2 columns when seeding a fresh v3 schema; the reader fixture had
not registered its bytes with Robolectric's resolver shadow. These were corrected,
not skipped or removed. The actual generated v4 schema was captured from that run.

Run 49450040040 on `3c6a97d` passed **181 Android/JVM tests**, with zero failures,
errors or skips, plus lint, debug APK, schema parity and the live Apple catalogue
regression check. Subsequent refinements add availability notices, projection repair,
three additional regression cases, the merged-permission gate and a 32-literal-tag
contract. The final manifest requires **184 Android/JVM tests**.

**37 Python CI-tool tests** have executed locally and passed, including the tag
contract. YAML parsing, workflow shell syntax and whitespace checks also execute
locally. Final success must be checked against the exact pushed SHA after all
refinements; the handoff must provide its actual run results, not infer them from
an earlier passing revision.

## Limitations and remaining device acceptance

- Tests use Robolectric SDK 36, synthetic snapshots/providers and real temporary
  fixture files. No physical Android 10/11/13+ device, OEM MediaStore, SD-card hardware,
  actual permission UI or force-stop/reboot exercise has been performed here.
- WorkManager is eventual, subject to OS scheduling/Doze. Force-stopped apps cannot
  promise immediate observation until Android allows them to run again. Foreground
  observers and permission/resume checks provide the prompt path while alive.
- SHA-256 reads file contents on first inventory and when provider metadata/version
  changes. Existing fingerprints and generation checkpoints reduce subsequent I/O;
  initial very large libraries still incur disk work. Large-library benchmarks
  belong to Phase 5, not an unmeasured speed claim.
- A file changed while absent, multiple identical copies, or legacy identity without
  enough evidence may require a new playable identity. Historical associations are
  retained rather than guessed. Distinct SAF document-provider aliases are not
  automatically merged solely because names/metadata match.
- Retained unavailable rows are intentional historical identities, not playable
  stale entries. Removing historical identity permanently is not part of Phase 1.
- Volume reappearance restores playlist membership, but previously evicted queue
  entries are not silently re-added or automatically played.
- Permission checks close and reopen local descriptors at playback boundaries;
  deletion can race a successful preflight. Service error handling and observed
  availability provide the second line of defense, not a claim that filesystem
  access can be made atomic across external applications.
- Phase 2 still owns durable Remove from Neo exclusions, verified per-file deletion,
  Android 10 recoverable consent, Android 11+ batch trash/delete and their pending
  operation UX. Existing manual deletion behavior has not been certified by this work.
- Phase 3 contextual actions/selection, Phase 4 intelligence/real listening analytics,
  Phase 5 integration/performance/device/UI acceptance, and production signing remain
  separate work. No automatic merge or APK release publication.
