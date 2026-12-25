# Permanent device audio deletion

“Delete from device” uses the application-owned persisted LibraryFileOperations coordinator. The reusable Compose rememberAudioDeleter hosts its IntentSender consent UI; it deliberately does not perform a second resolver.delete or treat a permission grant as verified deletion.

- Android 11+: bounded MediaStore.createDeleteRequest batches; verify absence after RESULT_OK.
- Android 10: direct delete, recoverable consent and one permission-granted retry.
- Older Android: direct provider deletion; positive result required.
- Denial, unknown provider inventory and failure retain the library record.
- Confirmed DELETE evicts matching playback URI/media IDs (including duplicates), then physically removes the track, playlist membership, cached lyrics and durable queue occurrences. Trash and Remove from Neo retain their previous semantics. Historical listening records and the operation ledger remain audit history.
- Scanner serialization, identity checks, consent request tokens and pending-operation recovery remain in force. A subsequent accurate MediaStore scan cannot rediscover the deleted file. If another app later creates a new audio file, it is intentionally importable.
- Player extension supports ExoPlayer and MediaController, preserves paused state, transitions before removal and clears/stops an entirely deleted queue. Service availability observation also uses it for background/recovered removals. Empty playback dismisses Now Playing/Lyrics and resets progress.

Device checks still required: Android 10 recoverable permission, Android 11+ acceptance/cancellation, duplicate/current/final queue items with repeat and shuffle, process recreation during consent, rescanning and storage-provider failures. Unit/CI tests do not replace these OEM/provider checks.
