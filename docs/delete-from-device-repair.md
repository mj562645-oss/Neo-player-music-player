# Delete from Device repair

## Pre-change investigation
Trace: existing SongFile/selection confirmation in MainAppShell → LibraryViewModel.deleteTracks(deleteFiles=true) → AppContainer.fileOperations → LibraryFileOperations persisted ledger → AndroidAudioFileAccess → ContentResolver / MediaStore PendingIntent → rememberAudioDeleter activity result → token-bound consentResult → verified completion → playback eviction + Room cleanup + scanner projections.

Inspected NeoPlayerDatabase (v8, explicit non-destructive migrations), Track/Playlist/Queue/Lyrics/FileOperation DAOs and entities, MediaStoreScanner, MediaStoreSnapshotReader, AndroidAudioFileAccess, LibraryFileOperations, MainAppShell, AudioDeleter, SongActions, LibraryViewModel and their existing tests.

The old path already invokes physical deletion and Android consent; it is NOT a database-only delete. Confirmed gaps: URI classification accepts only content://media/<volume>/audio/media/<id>, rejecting file/download collections; no platform MediaStore resolution for imported document aliases/shared file URIs; alias rows are not grouped/cleaned after deleting the same underlying item; no immediate ViewModel request guard or general progress indicator; an unreadable pre-query prevents even requesting system authorization; direct deletion success trusts the provider count without a post-delete presence check. Cancellation/failed native deletion generally already retains rows. The exact failing URI/vendor on the user's device is not available, so these are confirmed code-path defects, not a claimed device reproduction.

Implementation and verification results will be recorded below. No schema change, destructive migration, raw shared-file deletion fallback, or UI redesign is planned.
