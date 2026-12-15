# Phase 3 — song actions and selection

## Pre-implementation assessment

Inspected Phase 2 ff61b735cda418557370b68ee513b977e775ac5f: shared TrackListRow dropdown, Library list/grid selection, Home song tiles, Search local results, CollectionDetailScreen (album/artist/playlist), QueueSheet, Now Playing options, shell dialogs, playback enqueue methods and playlist cross references. Preserve existing Liquid Glass, fix/undo gesture, testTags and Phase 2 consent coordinator.

Findings: no row long press; incomplete dropdown; library-only selection without all/none or batch queue/share; stale IDs not reconciled; playlist REPLACE appends move existing members; looping enqueue calls can race/reverse a selected batch. Playlist-specific removal is misleadingly attached to the library-delete callback.

## Implementation boundary

One shell-owned action sheet with source-aware selection and existing callbacks. Shared row/tile gestures across local collections and queue. Accessible ordered selected IDs reconciled against current library; confirmations with frozen target lists; batch playlist/queue/share and distinct playlist removal vs Neo exclusion vs device deletion. Actual content URI sharing with temporary read grants; file URIs use the existing FileProvider, no raw file:// exposure. Local deterministic metadata-based song radio only, labelled honestly; evolving adaptive intelligence remains Phase 4.

Affected: shared ArtworkComposables, new song action/selection components; Library/Home/Search/Detail/Queue entry points; MainAppShell; playlist DAO/ViewModel and playback controller/PlayerViewModel; new pure action policies, share helper and regression tests; CI test manifest and this report. No new Room schema, controller, scanner, dangerous permission or physical file-operation path.

## Verification plan

Execute Python checks, workflow syntax, whitespace checks, then push scoped commits and verify the exact SHA in Android CI (all unit/Robolectric tests, lint, debug APK, schema parity, permissions, R8 and catalogue regression). Physical-device gesture/share-target and adaptive layout acceptance remain explicit limitations. Stop before Phase 4.

## Implemented

### Shared sheet and entry points

- `SongActions.kt`: one shell-owned, scrollable ModalBottomSheet with Liquid Glass
  treatment, theme-aware destructive styling, 48dp action targets, keyboard and
  navigation-bar insets, and bounded 680dp width for larger screens.
- TrackListRow overflow and long press use the same action host. Source IDs and
  playlist identity accompany Library songs/favourites/recent, Search local
  results, album/artist/playlist detail rows and browsable local mixes. Library
  grids and Home hero/jump-back/recent/rediscovery tiles have the same gesture.
- Queue long press closes the queue overlay before opening actions; intentional
  duplicate queue occurrences remain intact. Selection there is song-ID based,
  not an ambiguous destructive operation on queue occurrence indices. Existing
  queue reorder/remove controls remain available.
- Home and Library generated/smart mix cards retain tap-to-play. Long press
  opens a local collection route containing accessible source songs, so individual
  actions and partial/all selection are available without saving a throwaway playlist.
- Now Playing's local-song overflow opens the shared sheet. The established fix
  tap/long-press undo/search behavior is unchanged. Existing transport/speed/sleep,
  artwork, follow and audio-output options remain reachable as **Current playback
  settings & sleep timer**. Online/discography streams retain their existing remote
  play/download controls; local-file deletion is not offered for invented tracks.

### Functional single-song actions

Play now; play next; append to queue; add/create playlist; basic local song radio;
go to artist/album; edit tags/art; existing auto-fix flow; favourite/unfavourite;
share actual audio; select/select all source songs; remove from this playlist
(where applicable); Remove from Neo; Delete from device. The latter two open the
existing Phase 2 confirmation, which also offers supported device trash. No new
physical-deletion implementation or consent path is added.

The album route now constrains artist/albumArtist as well as album title, avoiding
combining different artists' identically named albums when using Go to album.

### Selection and integrity

- `SongSelection` stores stable source order, selected IDs, source key and optional
  playlist ID. It filters non-local IDs, deduplicates batch input and reconciles
  availability/exclusions. Source-list changes refresh its order/counts; navigation
  changes exit selection. A saveable representation retains it through state
  restoration. Selection is highlighted with checkbox support in lists/grid/queue;
  selection tint and toolbar animations honor reduced-motion configuration.
- A shared toolbar is in Scaffold's measured top area, not an overlay over song rows
  or forms. It shows selected/total, Select all, Deselect all, Done, playlist, next,
  queue, share, Remove from Neo, Delete from device, and contextual playlist removal.
  Empty selections disable batch actions. Back exits selection first.
- Action targets are in current source order, never set iteration/tap order. File
  and playlist-removal confirmations freeze their IDs when opened. Cancellation
  does not modify membership/files or silently drop the user's selection.
- Playlist append is a Room transaction: check destination, fetch raw memberships
  including unavailable/excluded members, filter eligible IDs, append only new IDs
  after max position. Repeating an add cannot reorder existing songs or create
  duplicate membership. Concurrent append requests serialize. Batch playlist removal
  changes only cross references and is separate from Neo exclusion/device deletion.
- Playlist-creation from the picker now keeps selected IDs when the picker dismisses
  before opening New Playlist. Eligibility lookups/removals use bounded 500-ID
  chunks to avoid oversized SQLite bind lists.
- The existing controller serializes play/queue mutations with one mutex. Batch
  enqueue validates each distinct input once and inserts the ordered batch in one
  timeline operation, after the current occurrence or at the end. Existing repeated
  songs already in the queue are not deduplicated. No second player/controller.

### Sharing and radio boundaries

`AudioSharing` builds ACTION_SEND or ACTION_SEND_MULTIPLE for actual local audio,
with matching EXTRA_STREAM/ClipData order and temporary read-only grants. It checks
readability, filters exclusions/missing/remote tracks and duplicate URI aliases,
and maps supported file URIs through the existing FileProvider. It does not expose
raw file:// paths, grant writes or share the metadata-export JSON by mistake.

Share requests are capped at **250 audio URIs** to bound Binder payloads; skipped
items (including sharing-limit/duplicate/unavailable cases) are reported. Unsupported
file-provider mappings fail safely rather than copying entire libraries into cache.
The receiving app is outside Neo's control, and its URI-grant support needs device
acceptance. No network or new storage permission is required for local sharing.

Phase 3 radio is deliberately modest: seed first, then at most 49 accessible songs
with a shared artist, album or non-generic genre, with deterministic ties. The UI
explains these relationships and says it is not cloud/AI ranking. It does not pad
an empty match set with a random playlist. Behavioral learning, evolving sessions,
feature extraction and explainable Neo Intelligence remain Phase 4.

## Files

- New `data/media/SongActionPolicy.kt`, `AudioSharing.kt`
- New `ui/components/SongActions.kt`; modified `ArtworkComposables.kt`
- Modified `ui/screens/MainAppShell.kt`, `LibraryScreen.kt`, `HomeScreen.kt`,
  `SearchScreen.kt`, `DetailScreens.kt`, `QueueSheet.kt`, `PlaylistsScreen.kt`
- Modified `ui/navigation/NeoRoutes.kt`
- Modified `data/local/Daos.kt`, `ui/viewmodel/LibraryViewModel.kt`,
  `PlayerViewModel.kt`, `playback/PlaybackController.kt`
- New `SongActionPolicyTest.kt`, `PlaylistActionTest.kt`, `AudioSharingTest.kt`,
  `ui/components/SongActionsUiTest.kt`; updated `ci/required-test-suites.json`
- This pre-implementation assessment/delivery report. No schema/manifest changes;
  Room remains v5, with all existing migrations and Phase 1/2 behavior retained.

## Executed evidence and acceptance limits

- Initial exact-SHA run 49521135944 on 439ebfe compiled and passed **267 tests**,
  zero failures/errors/skips, including 7 Compose interaction tests, Android lint,
  debug APK, schema parity, permission boundary and the Apple catalogue regression.
  Its R8 minification/signature verification also passed. Subsequent refinements add
  browsable generated collections, state-restore/navigation/limit tests, reduced
  motion and same-title album disambiguation.
- Final required minimum: **272 Android/JVM tests**. New coverage totals: 14 pure
  selection/queue/radio tests, 9 Room playlist/album tests, 8 sharing tests and 10
  Compose UI/state/navigation cases, on top of the 231 Phase 2 regressions.
- **37 Python CI-tool tests passed locally**, including the existing 32-literal-tag
  contract. Workflow YAML, run-step bash syntax and whitespace checks executed.
- Final handoff must cite the exact pushed SHA and final actual CI outcomes; no
  local JDK/Gradle/device execution claim. Any intermediate red/cancelled runs are
  not evidence of a fully passing final revision.
- Compose checks run under Robolectric SDK 36; they are not physical-device screen
  recordings, full end-to-end Media3 playback, Android permission UI, actual share
  receivers or a tablet/font-scale screenshot matrix. Physical Android 10/11/13+
  gesture/accessibility/share/Media3/crossfade/widget regression acceptance remains.
- Selection captures a source collection, not an unbounded live query. Membership
  changes on supported source screens refresh counts/order while inaccessible
  identities are dropped globally; newly generated mixes do not mutate a route's
  saved source IDs underneath the user. A very large selected source also adds
  saved-instance-state/URI payload overhead; large-library benchmarks remain Phase 5.
- The old now_playing_more_button replacement concern predates the preserved baseline;
  no new replacement of any required baseline testTag is introduced here.
- Phase 4 intelligence, Phase 5 performance/device/UI acceptance, production signing
  and release publication remain out of scope. No automatic merge.
