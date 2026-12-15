# Library Intelligence upgrade — pre-implementation assessment

## Status and baseline

Inspection only; no application implementation in this assessment.

Baseline: `5dcb4ebb661a8b7596bec96f4f37861999d9eea4`, branch
`arena/645014e1-neo-player-music-player`.

The workspace initially presented the branch's base commit as HEAD with the already
completed work as working files. Every file in the fetched current branch was
verified byte-for-byte identical to the workspace before restoring the local Git
index/HEAD with a mixed reset. No working file was overwritten. The unrelated
`docs/engineering-audit-2026-11-29.md` remains untouched.

## Existing architecture to retain

| Area | Existing implementation | Assessment |
| --- | --- | --- |
| Composition root | `NeoPlayerApplication.kt`, `AppContainer` | Already constructs one database, scanner, playback controller, queue manager and repositories. Extend this ownership rather than creating competing instances. |
| Library acquisition | `data/media/MediaStoreScanner.kt` | ContentObserver, debouncing, MediaStore queries, directory hints, SAF import, embedded artwork/lyrics, M3U import and album/artist projections exist. Not a complete reconciliation engine. |
| Persistence | `data/local/Entities.kt`, `Daos.kt`, `NeoPlayerDatabase.kt` | One Room database, `neo_player.db`, schema v3, explicit 1→2 and 2→3 migrations, exported schemas and migration tests. Preserve track primary keys and reference tables. |
| Track identity | `TrackEntity` | Room ID, MediaStore ID, unique content URI, optional path and file names exist. Scanner currently reads the merged external collection but constructs generic external URIs, without per-volume identity or a provider-reset recovery record. |
| Playback | `playback/PlaybackService.kt`, `PlaybackController.kt` | Media3 session/service is authoritative; controller supplies commands. Retain crossfade, normalization, effects, notifications and widgets. Local URI readability is not checked before queue start/restore. |
| Queue | `QueueManager.kt`, `QueueDao`, `QueueItemEntity` | Ordered persisted queue plus Media3 timeline. Both need reconciliation when files disappear; changing Room alone does not invalidate the active timeline. |
| Playlists | `PlaylistEntity`, `PlaylistTrackCrossRef`, `PlaylistDao` | Existing memberships and positions are reusable. Inner joins hide missing records, while reference counts can still include them. Stable identity and unavailable-item semantics need explicit handling. |
| Listening data | `ListeningHistoryEntity`, track counters, `PlaybackService.kt`, `StatsScreen.kt` | Counts, favourite status, timestamps and history exist. Actual listened duration, skips, completion and replay events are not reliably captured. |
| Local mixes | `data/media/NeoSonicCurator.kt`, `EnrichmentRepository.kt` | Existing metadata/lyrics/genre/time-of-day rules and local mix models can be extended. Current daylist has a random fallback and lacks the requested full recommendation pipeline. Do not market the fallback as AI understanding. |
| UI/navigation | Compose `MainAppShell.kt`, `NeoRoutes.kt`, `LibraryScreen.kt`, `DetailScreens.kt`, `ArtworkComposables.kt`, `TrackOptionsSheet.kt` | Reuse navigation, shared track rows, sheets and existing selection state. Selection is not yet a shared collection-wide action system. Current sharing in TrackOptionsSheet sends text, not the selected audio files. |
| Visual system | `ui/theme/LiquidGlass.kt`, `Theme.kt`, `ThemeModels.kt`, `Type.kt` | Existing glass cards/buttons/chips, adaptive metrics, light/dark themes, Figtree typography and floating-dock measurement remain authoritative. |
| Permissions/OS | Manifest and permission launchers in `MainAppShell.kt` | READ_MEDIA_AUDIO on API 33+, READ_EXTERNAL_STORAGE through API 32, notification permission and SAF grants already exist. minSdk is 26; targetSdk is 36. Preserve existing older support while explicitly testing Android 10+. |

## Confirmed gaps and safety risks

1. **Silent file deletion in automatic scanning.**
   `pruneDuplicateAndGhostTracks()` groups by title/artist and may physically delete
   surplus files in NeoPlayer folders. A normal changed-library scan calls it.
   Metadata equality is not file identity. Phase 1 must make reconciliation
   non-destructive; physical deletion belongs exclusively to a confirmed Phase 2 flow.
2. **No authoritative snapshot boundary.** The current MediaStore query is wrapped
   in `runCatching`, and null/failed/partial queries are not distinguished from
   successful enumeration. Permission loss, unavailable storage, cancellation or a
   provider error must never be interpreted as proof that files were deleted.
3. **Incomplete lifecycle synchronization.** There is no WorkManager dependency,
   durable reconciliation worker, generation/version tracking or per-volume state.
   Current observer callbacks and launch/resume scans can overlap, and callbacks
   primarily report additions rather than the full change set.
4. **Weak recovery identity.** No explicit volume field or conservative changed-ID
   recovery exists. The current scanner fast path can also miss externally changed
   metadata or paths when size/duration/display name remain unchanged.
5. **Library absence and historical identity are conflated.** Hard-deleting track
   rows can detach playlists, lyrics and queue/history references. A retained
   historical identity must be separated from playable-library membership.
6. **Remove from Neo is not durable.** The current row deletion has no exclusion
   record, so a later automatic scan can re-import the same physical file.
7. **Deletion outcomes are unsafe.** `deleteAudioFileFor()` treats any nonthrowing
   resolver delete as success without checking its affected-row count. Outside the
   consent branch, `deleteTracks()` removes requested Room rows even for failed file
   deletions. Android 11 consent exists, but the Android 10 recoverable deletion
   path and trash flow need implementation. The tag editor's recoverable-write
   handling must not be mistaken for a completed recoverable-delete flow.
8. **Playback retains stale files.** The service's error listener cancels crossfade
   but does not reconcile unavailable queue items. Start/restore and active
   playback require coordinated availability checks, preserving valid queue order.
9. **History overstates listening.** `onMediaItemTransition()` logs
   `durationListenedMs = track.durationMs` at transition time. Do not derive actual
   completion or skip frequency from those legacy events.
10. **Destructive downgrade fallback remains.** Upgrades already fail closed, but
    the database builder still permits destructive downgrade. Remove this policy
    as part of the data-preservation work, without introducing an untested downgrade
    migration.

## Proposed implementation boundaries

### Phase 1 — synchronization and stale-file handling

- Keep `MediaStoreScanner` as the sole MediaStore reader/reconciler. Route observer,
  foreground, manual and WorkManager requests through one serialized coordinator.
- Introduce explicit enumeration outcomes: complete, permission denied, volume
  unavailable, provider failure and cancelled. Only a complete authoritative volume
  snapshot may establish absence; never hard-delete historical data on these errors.
- Enumerate concrete mounted external volumes on supported APIs. Store volume/row
  identity and canonical content URI, and compare provider version/generation on
  Android 11+. Full enumeration is mandatory after provider resets and where
  deletion cannot be inferred from incremental updates.
- Keep the Room track ID stable across renames/moves whenever MediaStore identity
  survives. Recover changed identifiers only with unambiguous corroborating evidence;
  do not merge recordings on title/artist alone. Preserve ambiguity instead of
  transferring another file's favourites, playlist membership or listening history.
- Separate playable membership from retained historical identity. Unavailable
  records disappear from playable library queries and recommendations, while
  playlist membership/history can survive and reconnect when the file returns.
- Add durable per-volume synchronization checkpoints and availability state through
  an additive v3→v4 migration; preserve existing keys, playlists, lyrics and history.
  Exact schema/index design is part of Phase 1 implementation and migration tests.
- Remove filesystem deletion from automatic duplicate pruning. Do not delete artwork,
  lyrics or history merely because storage is temporarily unavailable.
- Verify local content URI access off the main thread before starting/restoring
  playback. Reconcile the Media3 timeline and persisted queue on disappearance or
  access revocation, cancelling crossfade safely and retaining valid item order.
- Retain automatic indexing after permission grant. Add clearly named **Rescan Music
  Library** using the existing controls and preserving testTags; it is a recovery
  option, never a prerequisite for songs to appear.
- WorkManager provides eventual background reconciliation, not a promise of instant
  callbacks after force-stop. Foreground observers provide prompt updates while alive.

**Expected existing files affected:**

- `app/build.gradle.kts`, `gradle/libs.versions.toml`, potentially the manifest.
- `NeoPlayerApplication.kt`.
- `data/media/MediaStoreScanner.kt`.
- `data/local/Entities.kt`, `Daos.kt`, `NeoPlayerDatabase.kt` and exported Room schemas.
- `playback/PlaybackController.kt`, `PlaybackService.kt`, queue integration as needed.
- `ui/viewmodel/LibraryViewModel.kt`.
- `ui/screens/MainAppShell.kt`, `LibraryScreen.kt`, `SettingsScreen.kt` for status,
  permission transitions and the existing rescan entry points only.
- Migration tests, new synchronization/availability/queue tests, and the CI required
  test-suite manifest.

**Expected new components, not competing architectures:** a synchronization
coordinator/WorkManager worker using the existing scanner; a testable reconciliation
planner and MediaStore snapshot boundary; availability/volume checkpoint persistence
in the existing Room database. No second scanner, database or MediaController.

**Permissions:** no new dangerous storage permission is expected. WorkManager may
merge normal scheduling/boot permissions through its manifest. Review the merged
manifest and report the actual result; do not request broad all-files access.

### Phase 2 — deliberate file operations

Extend the same persistence/reconciliation path with durable library exclusions,
separate Remove from Neo and Delete from Device intents, explicit confirmations,
Android 10 recoverable consent, Android 11+ batch delete/trash requests, per-item
outcomes and process-recreation-safe pending actions. Commit library removal only
after verified device-operation success. Preserve failed/denied items.

Primary integration points: `LibraryViewModel.kt`, `MainAppShell.kt`, Room
entities/DAOs/migrations and a dedicated storage-operation repository. Reuse the
resolver and application context, not direct-path deletion as a scoped-storage bypass.

### Phase 3 — contextual actions and selection

Create one shared glass song-action sheet and ID-based selection state used by the
existing library/search/detail/home song rows. Wire every action to the existing
controller, playlist, metadata and navigation paths or the Phase 2 operation layer.
Batch actions operate on a stable, deduplicated selection snapshot with deterministic
ordering. File sharing uses content URIs, ClipData and temporary read grants rather
than leaking paths. Keep Now Playing's existing tap-to-fix/long-press-fix behavior.

Primary integration points: `ArtworkComposables.kt`, `LibraryScreen.kt`,
`DetailScreens.kt`, `SearchScreen.kt`, `HomeScreen.kt`, `TrackOptionsSheet.kt`,
`MainAppShell.kt`, viewmodels and playback/playlist command entry points.

### Phase 4 — Neo Intelligence

Extend the local curator with measured listening events, feature extraction,
deterministic ranking/diversity, freshness, offline generation and faithful
explanations. Capture real listened intervals, playback termination reasons and
explicit skip/replay events before using them; mark legacy event quality so old
full-duration records are not treated as observed completion.

Reuse existing playlists, adding generation provenance/history, recommendation
features and explanations through additive migrations. Exclude unavailable/hidden
tracks. Discover Weekly means unfamiliar **available local tracks**, not invented
or silently downloaded songs. Natural-language requests map to supported local
constraints and clearly explain insufficient metadata. Optional cloud inference
sits behind a provider abstraction, disabled by default; no keys or uploads implied.
Song radio evolves through the existing queue owner, without a second player.

### Phase 5 — integration, performance and UI

Test the complete lifecycle; batch Room writes, debounce/coalesce scan requests,
move expensive reads off the main thread, cap feature work, exercise large-library
and tablet layouts, accessibility, empty/error/offline states and destructive-action
copy. Refine the existing Liquid Glass system, not an unrelated redesign.

## Verification and delivery gates

Each implementation phase gets its own scoped commit, exact-pushed-SHA CI run,
changed-file/migration/permission report, limitations and a stop for review. Never
merge automatically. Keep the unrelated audit out of commits.

Phase 1 tests must cover complete vs failed enumeration, external add/delete,
move/rename, changed-ID recovery ambiguity, SD-card unmount/remount, revoked/granted
permission, concurrent scan coalescing, generation/version reset, local-vs-network
URI handling, active/queued file disappearance, playlist/history retention and
v1/v2/v3→new-schema migration preservation. Add WorkManager tests for worker outcomes.

Android tests/builds remain CI-only in this workspace. Robolectric and mocks do not
certify real OEM MediaStore timing, consent dialogs, removable media or force-stop
behavior. Actual Android 10/11/13+ device/emulator tests must be reported separately,
with no claim that unavailable device coverage passed.
