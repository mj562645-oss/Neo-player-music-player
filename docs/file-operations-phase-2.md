# Phase 2 — file operations

## Pre-implementation assessment

Inspected Phase 1 at 9c54084c563c8f81f4c36861a8b86d1c60925528, including the scanner mutex, reconciliation planner, Room v4 queries/migrations, playback preflight/service availability observer, LibraryViewModel deletion, library/detail dialogs and shell activity-result wiring.

Defects: removal hard-deletes identity and is undone by automatic indexing; resolver.delete(0) is counted as success; failed/denied rows are deleted anyway; Android 10 RecoverableSecurityException is not handled; Android 11 result blindly retries deletion instead of verifying system completion; raw-path fallback can bypass the intended content-URI boundary. Pending consent lives only in Compose memory. No trash action.

## Approved implementation boundary

Reuse Room, scanner and player. Add v4→v5 exclusion flag and durable file-operation ledger. Exclusion is independent of physical availability so scans/preflight cannot undo a deliberate removal. Preserve historical references. Provide explicit restore-removed control. Android 11+ uses system batch delete/trash requests; Android 10 retries a recoverable operation only after grant; SAF uses DocumentsContract capability flags; raw file deletion is restricted to app-private file URIs, never a content-URI path fallback. Update library state only for verified successful operations and retain failures/denials. Serialize operations and scanner commits; do not hold a lock while a consent dialog is open. Persist pending work and require a deliberate Continue after interrupted/lost consent, never automatically repeat destructive work on startup.

Affected: Entities.kt, Daos.kt, NeoPlayerDatabase.kt, schema 5; MediaStoreScanner.kt, LocalPlaybackValidator.kt, PlaybackService.kt and eligible queue helper; new LibraryFileOperations.kt/AndroidAudioFileAccess.kt; AppContainer; LibraryViewModel; MainAppShell, LibraryScreen, existing shared destructive confirmation; CI schema/evidence gates; migration, provider and operation tests. No dangerous permission additions. minSdk 26 unchanged. Phase 3 selection/contextual redesign and phases 4–5 remain out of scope.

## Verification

Pending implementation and exact-SHA CI. Android execution is CI-only; no real-device consent, SD-card, OEM provider or reboot claim.
