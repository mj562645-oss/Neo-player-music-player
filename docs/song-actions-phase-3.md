# Phase 3 — song actions and selection

## Pre-implementation assessment

Inspected Phase 2 ff61b735cda418557370b68ee513b977e775ac5f: shared TrackListRow dropdown, Library list/grid selection, Home song tiles, Search local results, CollectionDetailScreen (album/artist/playlist), QueueSheet, Now Playing options, shell dialogs, playback enqueue methods and playlist cross references. Preserve existing Liquid Glass, fix/undo gesture, testTags and Phase 2 consent coordinator.

Findings: no row long press; incomplete dropdown; library-only selection without all/none or batch queue/share; stale IDs not reconciled; playlist REPLACE appends move existing members; looping enqueue calls can race/reverse a selected batch. Playlist-specific removal is misleadingly attached to the library-delete callback.

## Implementation boundary

One shell-owned action sheet with source-aware selection and existing callbacks. Shared row/tile gestures across local collections and queue. Accessible ordered selected IDs reconciled against current library; confirmations with frozen target lists; batch playlist/queue/share and distinct playlist removal vs Neo exclusion vs device deletion. Actual content URI sharing with temporary read grants; file URIs use the existing FileProvider, no raw file:// exposure. Local deterministic metadata-based song radio only, labelled honestly; evolving adaptive intelligence remains Phase 4.

Affected: shared ArtworkComposables, new song action/selection components; Library/Home/Search/Detail/Queue entry points; MainAppShell; playlist DAO/ViewModel and playback controller/PlayerViewModel; new pure action policies, share helper and regression tests; CI test manifest and this report. No new Room schema, controller, scanner, dangerous permission or physical file-operation path.

## Verification plan

Execute Python checks, workflow syntax, whitespace checks, then push scoped commits and verify the exact SHA in Android CI (all unit/Robolectric tests, lint, debug APK, schema parity, permissions, R8 and catalogue regression). Physical-device gesture/share-target and adaptive layout acceptance remain explicit limitations. Stop before Phase 4.
