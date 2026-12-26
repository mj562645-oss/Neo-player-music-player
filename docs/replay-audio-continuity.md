# Replay: stateful audio, pager and MediaSession handoff

## Ownership

`CrossfadeStoryAudioController` is remembered once by `HighlightReelScreen` in `ReplayReel.kt`, outside HorizontalPager page content. It owns two Media3 decks, a cancellable child scope, one call-aware focus owner, and an active track ID. It never replaces the primary player queue, writes listening history or changes the library player's volume. The previous preview implementation is now a compatibility typealias, not another audio engine.

Each audio `ReplaySlide` has a stable slide ID, library track ID, local URI, precomputed hook offset and optional duration. The visual/statistical slide remains separate; the current preview title/artist is labelled explicitly when audio variety differs from the ranked statistic.

## Transitions

- Both decks use REPEAT_MODE_ONE over up-to-15-second clipped hooks.
- Same track ID: no setMediaItem, prepare, seek or fade. An already running crossfade is allowed to finish. Visual slide progress does not attenuate a continuing track.
- First track: load the clipped item, prepare and play without a fade (or remain silent/prepared if muted/held).
- Different track: cancel any old ramp, clear only the old outgoing deck, prepare the next hook on standby and swap control ownership immediately. Keep the outgoing audio while the incoming decoder buffers (bounded two-second readiness wait), then ramp for 500ms, with 20 intervals of 25ms. Incoming = sin(t*pi/2); outgoing = cos(t*pi/2). Pause and clear outgoing once done.
- Rapid swipes cannot leave an old fade coroutine running against reused decks. Cancellation settles to the latest active deck before another swap. This deterministic settling may produce a gain step during interrupted fades; ordinary complete fades use the exact equal-power envelope.
- Pause/hold/mute cancels the ramp, silences both decks, and retains the active item's playback position. Unmute/resume never seeks/re-prepares. Focus ducking multiplies both gains; calls, recording, noisy routing and decoder errors retain the conservative interruption policy.

Equal-power gains preserve the sum of squared gains, not a guarantee of constant measured loudness for arbitrary correlated recordings. Loop boundaries depend on codec/encoder padding; audible quality still requires device acceptance.

## Storyboard

Per-opening weighted artist randomization and offline hook detection remain. `deduplicateReplayTracks` allows at most two consecutive occurrences of one ID; the third uses the next eligible ranked same-artist track, then album/genre, then another ranked library track. Unavailable/excluded/nonlocal items are rejected. Artist-slot exclusions for the Top Song remain. If no alternative exists, use a silent slot instead of inventing a track. A silent slot resets the consecutive run.

## Pager and lifecycle

HorizontalPager.currentPage drives audio selection independently of hold/mute state. Press/release and lifecycle controls pause/resume without rebuilding audio. ON_PAUSE synchronously pauses both decks; ON_RESUME resumes only when the current hold/mute/share/finished conditions permit. The mute toggle is in the top bar. Leaving the app no longer automatically destroys the reel; the mounted reel can resume on foreground return.

Before previews can start, the existing `PlaybackController.pauseForReplay` callback pauses the main MediaController and captures whether it was actually playing. Playback checkpoints, sleep timer, queue identity and call/focus guards remain. `ReplaySessionHandoff` handles disposal racing controller connection, and invokes the restore callback at most once. DisposableEffect always releases both preview decks before restoration. Background disposal or an interrupted/changed main session does not force a resume. This intentionally avoids unconditional replaying after calls or queue changes.

## Verification

Added 15 controller/handoff regression tests with virtual-time Player doubles and seven storyboard tests; required-suite manifest now expects 778 tests in 84 suites. Tests cover initial clipping/looping, same-track command-free continuity, equal-power midpoint, rapid A/B/C swaps, hold/mute, buffering, silence, release, late handoff and ranking/exclusion behavior. Existing 77 Python CI-tool tests run locally. The local environment still lacks Gradle/JDK/Android SDK: new Kotlin tests, Compose compilation, lint, APK assembly, audible ramps and real focus/lifecycle behavior are NOT yet verified. The accepted 6a917cc remote run predates these changes and must not be reported as verification of this revision. No commit/push/remote dispatch is performed by this change.
