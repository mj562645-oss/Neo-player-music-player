# Minimal Neo Replay — ten-slide story

## Entry and ownership

Stats → Replay → Highlight Reel opens the new local story, including when listening is empty or below the legacy unlock thresholds. No Now Playing source/layout changes. The older cinematic reel/Stage implementation is preserved in source, but is no longer the Highlight Reel entrypoint; no extra screens or settings are added by this implementation.

The app minimum SDK is now **29** as explicitly requested. This raises the next build's install floor; existing API 26–28 installs cannot update to this version. No existing release was changed.

## Modules

- `ui/replaystory/ReplayTokens.kt`: Neo accent palette, type/spacing/corner/touch tokens and motion durations.
- `ReplayData.kt`: contract, snapshot `ReplayRepository`, `LocalReplayRepository`, `SampleReplayRepository`, and real-history adapter. Backend-free; real history is aggregated off the main thread before presentation. Samples are never silently substituted for actual history.
- `ReplayStoryViewModel.kt`: immutable UiState + StateFlow, conditional slide ordering, 7s progress, hold/preview pause, bounded previous/next, static intro until Start and persistent finale.
- `ReplayStoryScreen.kt`: ten composable slide branches, horizontal swipe/tap navigation plus labelled 48dp buttons, fade/scale transitions, count-up, decorative vinyl, genre reveal, monthly bars, finale-only confetti, dynamic Remove Animations observer, RTL direction support, gradient image placeholders using the shared Coil cache.
- `playback/ReplayStoryPreview.kt`: owned Media3 preview player with 15s clipping/deadline, calls/recording/voice-note focus safeguards through existing CallAwareAudioFocus, lifecycle cleanup and library-session handoff. No protected-media integration. Cached offline/local previews work; HTTPS play buttons require validated connectivity. Sample data deliberately has no audio URLs rather than broken or invented previews.
- `ReplayExport.kt`: 1080×1920 GraphicsLayer summary capture, FileProvider `content://` share, and MediaStore pending-row insertion/publish/rollback on API 29+. Uses existing `${applicationId}.fileprovider`; no storage permission is requested for export. Controls are outside the recorded image.

## Data truth and edge behavior

Intro/finale always exist. Empty history shows a friendly message, not fake totals. List slide hides with fewer than three ranked songs; other absent categories hide. A single top artist remains meaningful and is shown if present; no additional artist slides are manufactured. Percentiles are null unless provided by a trusted source: local history cannot infer global fan rank. The adapter uses first **retained** song, not an assertion that pruned history is complete. Unknown personality/session facts are not manufactured. Monthly totals in All Time combine each calendar month across years and retain the All-Time label; year view uses only its eligible year's events. Older period selection remains available on the Replay dashboard.

Share card is exactly 1080×1920. Visible content remains scrollable for large fonts; capture fits and centres the entire summary at its measured aspect ratio instead of cropping text. Export never includes preview controls or confetti.

Example JSON: [`samples/neo-replay.json`](samples/neo-replay.json). It matches `SampleReplayRepository`; month totals sum to 48,213. This is fictional demonstration data, not a profile or global-ranking claim.

## Validation

Four ViewModel tests cover ten-slide samples, empty state, sparse data and timer pause/progression. One Compose test exercises Start → Next → Previous against the same ViewModel. Both suites are registered in the CI manifest. Exact-source [Actions run 52640107655](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52640107655) at `27c3667f7958a753a9945e77c7e7add38e3cb1eb` succeeded: **840 tests, zero failures/errors/skips**, Android lint, Room schema checkpoint, debug assembly/signature boundary, production-signed APK/AAB assembly and independent R8 verification. Local CI-tool suite: **84 passing**. No publication jobs were enabled. This supersedes intermediate test failures; assertions were retained, paused frame loops now stop, and navigation tests scroll to the actual visible Start button before clicking it.

Lint passes; no blanket compiler/toolchain warnings-free claim is made. Physical API 29 device performance, 60fps, actual audio-focus interruptions, TalkBack reading order, extreme font scaling, RTL gestures, share sheet receivers and gallery acceptance still require hardware testing. No login, backend, ads or analytics added. No release publication authorized by this request.


Sample Compose harness: `SampleReplayStoryPreview` in Android Studio. It uses fictional local data and disables the auto-advance clock for interactive inspection. Screen readers also receive manual navigation pacing in production rather than a seven-second cutoff. No Now Playing or waveform source differs from the preceding release.
