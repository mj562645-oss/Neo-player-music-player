# Android music registration and Open with

## What is registered

MainActivity remains exported/singleTop and adds APP_MUSIC/DEFAULT music discovery alongside its launcher. A separate local ACTION_VIEW filter accepts content:// and file:// with audio/*, application/ogg, application/x-flac and application/itunes. It does not register for arbitrary web links, all file types, or silently change defaults. Android/OEMs decide whether a separate default Music category exists; many devices expose only per-file-type Open with/Always selection.

## Cold/warm delivery

- onCreate (new launch) and onNewIntent (running task) feed the same ViewModel-owned coordinator. Every real delivery gets a token; pending recreation redeliveries reuse it. Latest request wins; stale/cancelled provider work cannot replace newer playback or its errors. Already-completed requests are not replayed on rotation/process recreation.
- Only local schemes and supported declared MIME types are accepted. Own FileProvider references (including user-qualified authority forms), private/non-shared filesystem paths and arbitrary schemes are rejected at the exported boundary. Broad storage permission is not requested just to read a sender-granted document.
- Only offered persistable **read** access is attempted. No write grant is requested. Providers may issue temporary grants only; background playback normally works while the grant remains valid, but reopening after it expires requires selecting the file again. This is not advertised as a guaranteed durable import/copy.
- The existing scanner reads ContentResolver/MediaMetadataRetriever title/artist/album/duration/cover on IO, reuses URI identities and existing user metadata, and starts a one-track queue through the normal PlaybackController/MediaSession. External open skips embedded-lyrics scanning on the import critical path; ordinary lyric hydration remains available. Unavailable/excluded songs remain blocked.
- Providers without query() and file:// fall back to the URI filename instead of failing metadata lookup. Embedded cover writes are limited to 8 MiB. No full audio copy, network lookup, auto-enrichment or second player is created by the external-open path.
- Now Playing opens immediately with an Opening audio file status; onboarding/intro overlays are bypassed for this external task without creating a profile or changing saved onboarding settings. Replay previews/common playback sheets are dismissed before external playback. Errors are visible/dismissible and do not include private URI paths/tokens.

## System playback

The existing Media3 MediaSessionService already runs as foregroundServiceType=mediaPlayback with required foreground permissions, a system media notification and call/recording/focus gates. This work reuses that session and lockscreen/Bluetooth controls; no duplicate foreground service or focus owner is added. Signature, application IDs and persistent signing keys are unchanged.

## Validation and device checklist

Local: 77 Python tooling tests; manifest XML parse and diff whitespace checks. Ten added Robolectric/coroutine tests cover MIME/scheme resolution, APP_MUSIC discovery, existing media service registration, input/grant validation, own-provider/private-path rejection, latest-open ownership, stale failures, redelivery deduplication and actionable error isolation. Android CI must compile and execute them for the exact SHA. Real metadata/decoder/URI-grant behavior still needs device checks.

On a phone, tap MP3/FLAC/WAV/OGG/M4A/AAC from Files or a messaging app; choose Neo (Always if desired). Test both cold start and while music/Reel/Equalizer is active. Verify embedded artwork, fallback filenames, lockscreen/notification/headset controls, two rapidly opened files, rotation, revoked provider grants, deleted/unsupported files and playback after the screen locks. Devices may hide the chooser if another player already has a default: clear only that previous player's Open by default association if you want to change it. Do not uninstall Neo, clear its data, or clear unrelated defaults.
