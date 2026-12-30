# Phase 2 — file operations

## Pre-implementation assessment

Inspected Phase 1 at 9c54084c563c8f81f4c36861a8b86d1c60925528, including the scanner mutex, reconciliation planner, Room v4 queries/migrations, playback preflight/service availability observer, LibraryViewModel deletion, library/detail dialogs and shell activity-result wiring.

Defects: removal hard-deletes identity and is undone by automatic indexing; resolver.delete(0) is counted as success; failed/denied rows are deleted anyway; Android 10 RecoverableSecurityException is not handled; Android 11 result blindly retries deletion instead of verifying system completion; raw-path fallback can bypass the intended content-URI boundary. Pending consent lives only in Compose memory. No trash action.

## Approved implementation boundary

Reuse Room, scanner and player. Add v4→v5 exclusion flag and durable file-operation ledger. Exclusion is independent of physical availability so scans/preflight cannot undo a deliberate removal. Preserve historical references. Provide explicit restore-removed control. Android 11+ uses system batch delete/trash requests; Android 10 retries a recoverable operation only after grant; SAF uses DocumentsContract capability flags; raw file deletion is restricted to app-private file URIs, never a content-URI path fallback. Update library state only for verified successful operations and retain failures/denials. Serialize operations and scanner commits; do not hold a lock while a consent dialog is open. Persist pending work and require a deliberate Continue after interrupted/lost consent, never automatically repeat destructive work on startup.

Affected: Entities.kt, Daos.kt, NeoPlayerDatabase.kt, schema 5; MediaStoreScanner.kt, LocalPlaybackValidator.kt, PlaybackService.kt and eligible queue helper; new LibraryFileOperations.kt/AndroidAudioFileAccess.kt; AppContainer; LibraryViewModel; MainAppShell, LibraryScreen, existing shared destructive confirmation; CI schema/evidence gates; migration, provider and operation tests. No dangerous permission additions. minSdk 26 unchanged. Phase 3 selection/contextual redesign and phases 4–5 remain out of scope.

## Verification

Pending implementation and exact-SHA CI. Android execution is CI-only; no real-device consent, SD-card, OEM provider or reboot claim.

## Implemented behavior

- `isExcluded` is independent of availability. All playable library/search/favourite,
  playlist and queue queries filter it. Reconciliation preserves it on stable URI
  updates and unique fingerprint recovery. Metadata updates preserve a newer
  exclusion even when a writer holds an older TrackEntity. Playback preflight and
  the service's existing timeline observer reject excluded songs.
- Remove from Neo performs no file operation. It retains track identity, lyrics,
  statistics, history and playlist references; evicts queued occurrences without
  reordering survivors; rebuilds existing album/artist projections. Settings has an
  explicit confirmation to restore all removed songs, rechecking accessibility.
- New `file_operations` table records each operation's selection order, URI, action,
  state and result. IDs are deduplicated while retaining first-occurrence order.
  The application-owned coordinator shares the scanner mutation mutex, permits
  only one active operation, and never holds that lock across a system dialog.
- Android 11+ MediaStore audio uses `createDeleteRequest` or opt-in
  `createTrashRequest`, bounded to 500 URIs per request. A system RESULT_OK is not
  enough: delete requires a successful empty query; trash requires IS_TRASHED.
  Queries explicitly include trashed rows. Null/denied/failed inventory is UNKNOWN,
  never deletion. System deletion is verified, not repeated. Denying one request
  cancels its unprocessed remainder without touching those files.
- Android 10 uses resolver deletion and handles RecoverableSecurityException's
  action intent. A grant retries the affected item once; a second permission
  failure is terminal rather than a consent loop. Ordinary security failures and
  zero deleted rows are failures. Partial successes commit only successful items.
- SAF documents require FLAG_SUPPORTS_DELETE and use DocumentsContract.deleteDocument.
  Non-document content providers and streams are not silently treated as files.
  Direct file-URI deletion is restricted to app-private canonical paths; a denied
  content URI NEVER falls back to TrackEntity.filePath. Legacy shared file:// URIs
  without a MediaStore/document identity are deliberately refused, with a file-manager
  fallback message rather than all-files/write-storage permission escalation.
- Pending items and per-request consent tokens survive coordinator/process
  recreation. The shell saves the callback operation/token through saved-instance
  state. Duplicate/stale consent results cannot consume a newer request. Settings
  offers Continue (recheck already-completed system changes, then ask again only on
  deliberate user action) and Cancel. Interrupted direct deletion has an unknown
  result and is never automatically repeated. A missing file before an operation
  is not reported as a successful deletion by Neo.
- Successful physical operations retain historical Room identities/references but
  mark them unavailable; the existing player observer removes them from active
  playback/queue. Externally restored trash can reconnect through Phase 1 scanning.
  Neo does not automatically play restored items or repopulate an evicted queue.
- One shared, scrollable confirmation is used by existing library single/batch and
  detail-screen entry points. It explains each action and displays counts/titles;
  permanent deletion uses the theme's destructive color. No destructive action runs
  on dismissal. Existing 32 baseline literal UI testTags are retained.

## Database and permissions

Additive Room **v4 → v5**: tracks.isExcluded INTEGER NOT NULL DEFAULT 0, plus the
file_operations ledger with composite operationId/trackId key. Earlier migrations
remain registered, and no destructive upgrade/downgrade fallback is introduced.
`5.json` is actual KSP output retrieved from CI run 49511663986, not hand-authored.
The historical v4 SQL fixture is extracted from the committed v4 schema. Migration
coverage opens the old schemas, preserves references/statistics, then closes and
reopens the v5 database with an exclusion and pending operation intact.

No manifest/runtime-permission additions; no MANAGE_EXTERNAL_STORAGE or
WRITE_EXTERNAL_STORAGE. Existing read/media permissions and persistable SAF grants
remain the access boundary. No new scanner, database or playback controller.

## Test coverage and executed evidence

- `LibraryFileOperationsTest`: 30 synthetic policy/Room/integration cases, including
  501-item batching, duplicate IDs/results, stale request tokens, denial, partial
  success, zero rows, unknown inventory, changed URI, interrupted direct work,
  coordinator recreation, exclusions and projection/queue/reference preservation.
- `AndroidAudioFileAccessTest`: 16 resolver/provider/private-file cases, including
  the Android-10 recoverable branch (injected policy SDK), SAF delete capabilities,
  unsupported schemes, zero rows, null/denied inventory and explicit trash state.
- Migration suite: 8 cases (all historical versions, v4→v5 and fail-closed paths).
- Required Android/JVM test minimum: **231**, including all 184 Phase 1 regressions.
- **37 Python CI-tool tests passed locally**; workflow YAML and run-step shell syntax
  checks and `git diff --check` executed locally.
- First Android run 49510980203: 227 executed, 2 failures (the migration-chain guard
  still expected v4; SAF fixture attached its own null context because Kotlin's
  receiver shadowed the test context). Second run 49511663986: 227 executed, only
  the SAF fixture failure remained. Both defects are corrected rather than skipped.
  The schema gate intentionally stayed red until actual generated v5 JSON was committed.
  A subsequent SDK-36 SAF test exposed DocumentsProvider rejecting the legacy
  query overload; file operations now use the Android-O+ Bundle query contract
  (minSdk 26). The fixture also uses Android's test attachment because resolver
  shadows do not provide Binder calling-attribution metadata. No failing case was
  disabled or skipped.
- Final exact pushed-SHA Android/lint/debug/schema/permissions/catalogue/R8 results
  must be read from the final CI run and are reported in the handoff, not inferred
  from these intermediate runs. No local Android/JDK/device execution claim.

## Remaining acceptance and limits

- Robolectric uses SDK 36. Android 10's recoverable branch is tested through the
  injected SDK policy, not a physical Android 10 OS or its actual consent UI.
  Device testing on Android 10/11/13+, real SAF providers, OEM Files apps, SD cards,
  permission revocation, activity recreation and force-stop remains necessary.
- Filesystem/provider operations and Room are not one atomic external transaction.
  URI checks, consent tokens, durable states and conservative unknown handling
  reduce races; external replacement of the same URI during a system dialog cannot
  be made atomic by this app. Never claim unconfirmed physical changes succeeded.
- Crash between a successful direct deletion and its Room commit leaves an
  EXECUTING item. Continue marks it unknown/failed rather than retrying deletion;
  Phase 1 reconciliation can subsequently hide the externally missing file.
- Trash support is Android 11+ MediaStore only. No automatic permanent-delete
  fallback. Retention/restore UI belongs to the device; Neo does not empty trash.
- A cancelled/denied request performs no further file operations. Already confirmed
  successes in earlier batch segments are not undone, and summary counts say so.
- Settings restoration unhides all excluded identities after a confirmation, not
  per-song management. New selection UX/contextual sheets remain Phase 3.
- Production signing/publication, real-device performance/UI acceptance and phases
  3–5 are not included; no automatic merge.
