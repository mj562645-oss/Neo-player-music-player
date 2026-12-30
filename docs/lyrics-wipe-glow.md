# Synced lyrics — word wipe and glow

## Implementation

- `data/media/SyncedLyricModels.kt`: `LyricWord(text, startTimeMs, endTimeMs)` and `LyricLine(startTimeMs, endTimeMs, words, isSecondaryVocal, text)`, Enhanced LRC interval conversion, clamped position-based progress and API-tier glow radius.
- `data/media/LrcParser.kt`: retains the compatible `LrcLine` / `LrcWord` APIs, adds optional explicit terminal timing and secondary-vocal identity. Validates seconds, monotonic markers and next distinct line boundaries.
- `ui/components/SyncedLyricWord.kt`: feathered horizontal-gradient text wipe; active word graphics-layer scale 1.04 / -6px vertical lift with NoBouncy / Low springs. White text-shadow halo uses 18px on API 31+ and 6px below. FlowRow wraps tokens and places secondary vocals at the physical right edge. No full-screen blur layer, Visualizer permission or new player is needed.
- `playback/LyricPlaybackSample.kt`, `PlaybackController.readLyricPlayback`, `PlayerViewModel.readLyricPlayback`: read-only, identity-checked sample of the existing Media3 controller's currentPosition. No wall-clock interpolation or 60Hz publication to the global playback StateFlow.
- `ui/components/LyricPlaybackClock.kt`: one 16ms polling coroutine per composed enhanced-lyrics view, lifecycle RESUMED only, cancelled on disposal/track change/pause. Paused position follows explicit player/UI updates. Standard-only LRC never starts this clock.
- `SyncedLyricsList.kt`: uses bounded word intervals for enhanced rows, preserves standard line text/typography/seek/follow/manual-browse behavior, and highlights simultaneous primary/secondary lines sharing a timestamp. Existing legacy annotated-text helper remains for compatibility tests; it is not the new wipe renderer.
- `NowPlayingLyricsViewport.kt`, `NowPlayingScreen.kt`, `LyricsSheet.kt`: forward real track duration and position so the final line can be bounded, including Lyrics Studio. `MainAppShell.kt` supplies the AppContainer-backed reader.

Reduced Effects / reduced motion preserves the media-position wipe but disables the spring lift/scale and word shadow. Light lyrics retain artwork-adaptive readable ink; white is the soft halo, not a forced white text fill. The playback waveform is unchanged.

## Timing contract

Example:

```lrc
[00:01.00]<00:01.20>Hello <00:01.75>world<00:03.00>
[00:03.50]Standard line highlighting
[00:06.00][v2]<00:06.00>Secondary <00:06.80>vocal<00:08.00>
```

Each following onset is the previous token's end. A trailing empty enhanced marker is an explicit final endpoint. Otherwise use the next distinct line time or known track duration (whichever is earlier). If the final endpoint is unknown, use whole-line highlighting rather than inventing a final word duration. Invalid/backward/out-of-line timestamps and nonblank untimed prefixes also fall back to clean line text.

Enhanced LRC has no universal duet tag. The importer accepts explicit `[v2]` or `v2:` immediately after the line timestamp; `[v1]` / `v1:` denotes primary. Programmatic callers may set `isSecondaryVocal` directly. No singer classification is guessed from ordinary LRC.

Progress is calculated directly from media position. Forward/backward seeking immediately fills/rewinds the wipe; pause/buffering does not advance it. The glow/lift identifies the current interval and can remain held while paused; finite spring settling is not fabricated playback progress.

## Launch / use

Play a local track, open **Now Playing → Lyrics** (the existing lyrics mode), or open **Lyrics Studio**. Import Enhanced LRC with real word tags to see the wipe. Standard LRC remains line synced automatically; no new setup or toggle is required.

## Validation status

Added **15 parser/progress/tier JUnit tests** and **5 Compose tests** covering interval endpoints, invalid timing, standard fallback, Unicode, duet flags, seek progress, zero-duration safety, tier glow, word styling, wrapping, duet alignment and no high-frequency reader for standard LRC. Registered both suites in `ci/required-test-suites.json`.

The workspace has no local Java/Gradle/Android SDK; remote Actions now compiles the Android app and executes the Kotlin/Compose suites. The current follow-up enables native glyph metrics for the wrapping visual test; see `replay-playlist-completion.md` for the final verification record. Local CI-tool/SQLite suite: 84 passing; `git diff --check` passes. Automated checks do not establish device frame rate. API 29/30 and 31+ device rendering, 60fps performance, lifecycle/seek/speed/buffering behavior, very large text, RTL wrapping and talkback remain device/build acceptance work. Room v8 has now been exported by the real compiler, committed, and passes schema verification. Full-app release still requires the remaining test/lint/signing gates.
