# Track-bound Neo Replay soundtrack

## Ownership and integration

`playback/ReplayAudioController.kt` owns two ephemeral Media3 decks for a real 250ms equal-power overlap. There is only one `CallAwareAudioFocus` owner for both; the main library session is paused/restored through existing `ReplaySessionHandoff`, never inserted into the Replay queue. The old Stage/reel audio engine and Now Playing are unchanged.

The current ten-slide `MinimalReplayScreen` now uses this controller instead of its stop-on-slide preview player. `ReplayStoryCanvas` uses a real Foundation `HorizontalPager`; `LaunchedEffect(pagerState.currentPage)` synchronizes user gestures with ViewModel state, while buttons/timers synchronize the pager from `state.index`. Audio selection observes the resulting slide, not animation frames. Same-track page events are strict no-ops, including while a crossfade is running. Preview selection uses the same decks, not a competing third player.

`ReplayCard` carries `trackId: String?`, `trackUri: String?`, `startOffsetMs: Long = 0L`, `previewDurationMs: Long = 25_000L`. A nonblank ID is preferred; URI is the fallback identity. Same ID intentionally retains the current timeline even if another card supplies a new offset. Null/unsupported audio clears both decks. Allowed sources: content/file/HTTPS. The production adapter uses real local preview URIs, no fabricated hooks or external services. Related recap cards reuse the leading song; artist/album cards prefer a ranked song by their artist when available. Arbitrary offsets are supported by the controller; local history does not invent chorus timestamps.

## Fade, loop, and cancellation

A changed identity cancels both pending jobs, retains the louder audible deck on a rapid swipe, prepares the other deck at its clipped hook window, and begins the ramp when decoding is READY. The overlap is 250ms; old decks are paused and cleared afterward. A two-second decode timeout clears overlap and pauses audio rather than leaving a hidden old deck playing indefinitely. Missing files/decoder errors clear audio without closing the story.

The loop monitor uses the clipped timeline's relative position. Near its end it fades down over at most 80ms, seeks to relative zero (the hook offset), then fades back up. Early source-end also triggers a loop. This softens loop boundaries; it is not sample-accurate gapless or beat-matched looping and codec seek latency remains device-dependent. Preview windows are bounded to 1–120,000ms to avoid invalid/overflowed media clipping. Known short tracks in the adapter use their actual duration.

The controller exposes `isMuted: StateFlow<Boolean>` and `currentlyPlayingTrackId`. Mute/foreground pause retain the prepared item and position but cancel ramps; unmute/resume does not reload or seek. The frosted 48dp speaker button has an explicit action and state label. `LifecycleEventEffect(ON_PAUSE/ON_STOP)` pauses immediately; ON_RESUME allows playback only after the main-session handoff is ready. Dismissal disposes/releases both players, listeners, focus owner and child coroutine scope; the main session is restored at most once only when safe. Focus ducking is applied as a multiplier, so fades cannot override it. Calls/recording/focus events still use Neo's shared safeguards.

## Verification

New virtual-time deck tests cover strict same-track no-op, same-track during fade, 250ms envelope, rapid changes, pause/mute position continuity, soft preview looping, cancellation during loop, decoder readiness, missing audio and idempotent release. Compose coverage exercises pager swipes and mute action semantics. Hardware audio quality, real calls/recording interruptions, codec-specific seek boundaries and low-end frame pacing remain device acceptance items. No release publication is authorized by this task.

## Exact-source combined acceptance

The soundtrack and editorial story/dashboard integration passed [CI 52666545676](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52666545676) at `d886f27f631ee3c9c861ef04a244fa7f53f00004`: **864 tests, zero failures/errors/skips**, lint, schema, debug/signature, independent R8 and production-signed APK/AAB assembly. The nine controller tests and three story interaction tests are registered in the required suite manifest. Publication disabled/skipped. Audio quality and real interruption behavior still require hardware acceptance.
