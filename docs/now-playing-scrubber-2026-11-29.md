# Now Playing reference layout and scrubber choice

- Classic Linear Bar is the default for missing/unknown preferences; Dynamic Waveform is opt-in.
- `scrubber_style` persists through DataStore and repository recreation, independent of the browse appearance. Reset Appearance restores Classic.
- Personalisation exposes both choices. Now Playing More exposes a direct switch for local tracks and both choices in Playback Options for all tracks, including streams.
- One Canvas/gesture owner and timestamp row render both styles with a 220 ms crossfade (instant with Reduced Motion). Changing style never sends a seek, changes track, or shifts the transport/pill layout. A style change during a drag cancels that preview.
- Classic uses a 4 dp track and 13 dp thumb. Waveform uses 52 decorative, deterministic rounded bars (2.5 dp wide, 2 dp apart, centered; compresses on unusually narrow panels), 6–26 dp nominal height. This is **not decoded audio analysis**. It pulses near the playhead only during playback, respects Reduced Motion/Haptics, magnifies the touched bar, and commits one seek on release.
- Elapsed/remaining stay below the scrubber; the source/album heading remains visible in wide layouts and the fourth utility pill is always labelled More. Existing portrait/landscape safe-area, square-cover, five-transport, volume and four-pill arrangement remains intact.
- The Now Playing ambient canvas now includes the actual zoomed cover behind the Chameleon mesh colors, regardless of browse background preferences. Saturation is 150%, RenderEffect blur is 80 physical px on API 31+. API 29/30 use a cached, bounded CPU blur on Coil's worker thread instead of showing an unblurred cover. Foreground cover is separate and never blurred/recycled by this transformation. Fallback has approximate rather than identical native blur radii.
- Playback glass uses album tint, dark white 9%/light white 72%, existing directional rims and 28 px sampled blur. Color mesh remains when artwork is absent/unreadable.

## Runtime-check investigation

The previously reproduced API 29 `ByteBuffer.put` empty-buffer self-copy fix remains installed, with its existing four processor/pipeline regression cases. See `playback-empty-buffer-fix-2026-11-29.md` for the failing-before/fixed-after evidence. No evidence supplied with this request establishes a *new* renderer cause; `ERROR_CODE_FAILED_RUNTIME_CHECK` alone cannot distinguish PCM buffer assertions, decoder state, or stalled loading. Media3 1.5.1 DefaultAudioSink assertion sites were inspected; no speculative dependency change or automatic retry loop was introduced.

Retry previously called Play/Pause. It now explicitly prepares a failed/idle existing timeline and resumes; an asynchronously recovered player cannot be paused by Retry. It does not replace media items, reset position, or destroy duplicate queue occurrences. Service-side original exception capture across MediaSession IPC remains intact. This is a retry-behavior correction, **not evidence that every possible runtime-check error has been fixed**. If it recurs on the affected phone, the full banner's exception type/method and installed APK SHA are needed.

## Validation

Required suite manifest: 608 Android tests (14 additional), including preference round trips/fallback/reset, classic seeking, style-switch bounds/timestamps/no-seek/cancel behavior, fixed bar geometry, API-independent CPU blur behavior/source ownership, and idempotent runtime-error retry transport. CI-tool suite: 50 tests. Android execution uses the pinned API 36 Robolectric runtime; no API 29 emulator or hardware-audio certification is claimed. Exact-SHA remote CI results are reported at delivery.
