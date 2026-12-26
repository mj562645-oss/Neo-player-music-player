# Replay: randomized artist excerpts and offline hook estimates

Supersedes the structural-only preview selection and six-second timing in the earlier Replay specification. Native UI, ranking/poster statistics, call-aware focus and conditional library-playback restoration are unchanged. No cloud model, backend, microphone/Visualizer permission or paid API is used.

## Storyboard

Each reel opening snapshots the current Room-backed library. The artist slide selects from the featured artist's available local tracks, excluding the Top Song by both ID and URI. Square-root play-count weighting favours familiar songs while keeping unplayed library tracks eligible. Selection stays fixed while navigating the open reel and is redrawn when reopened; randomness can legitimately select the same track on consecutive launches. An artist with no eligible alternative gets a silent slide, not a duplicate Top Song or another artist's track. Statistical rankings are never randomized.

## Detection and caching

1. Use the nullable `tracks.catchyStartMs` cache when valid.
2. Synced LRC (including sidecars/embedded lyrics already normalized by the existing importer), then a bounded direct ID3v2.3/v2.4 millisecond SYLT read when no usable cached timed lyrics exist: prioritize repeated multi-word phrases/adjacent repeated lines in the middle 25–75%, otherwise the densest 15-second lyrical cluster. Lead in by 1.5 seconds.
3. Local MediaExtractor/MediaCodec decode: analyze 20–80% of the song, aggregate roughly 4k sampled frames/second into 250ms mono-energy RMS bins, select the strongest complete 15-second window with a positive-energy-delta transient bonus. Stereo channel energy is combined without phase cancellation. PCM16 and float outputs are supported. Codec resources are released on all exit paths. Compressed audio still has to be decoded; sampling reduces analysis work, not decoder work. The decode loop has an eight-second wall-time budget, cancellation checks and a 20-minute maximum source duration; slow/unsupported providers and codecs fall back safely. Provider opening itself remains platform-controlled.
4. If analysis cannot return a candidate: zero for tracks shorter than 45s, otherwise 32% clamped to leave 15s. Failure fallbacks are not persisted, so a later playback can retry.

Room v7 has a non-destructive 6→7 migration adding nullable `catchyStartMs`. The cache update is guarded by URI, duration, size and modification time; rescans preserve it for unchanged audio and invalidate it when those audio attributes/fingerprint change. Playlist, history, favourites and queue records survive migration. The decoder never writes queue/history.

## Playback

The active slide awaits its offline estimate without advancing its progress, then prepares a pre-clipped local MediaItem (up to 15 seconds) at that offset. The next slide's hook is precomputed in the background. Decoder preparation remains asynchronous. The stateful controller now loops clipped hooks on two preview decks. Matching track IDs retain their position without reloads or visual-boundary tails; actual track changes use a 500ms equal-power crossfade. See `replay-audio-continuity.md`. Slides now last 15 seconds; an actual file shorter than that naturally ends sooner. Holding, mute, sharing, foreground and interruption rules remain in force, and closing releases preview decks before any permitted library restoration.

## Limits and verification

These are useful heuristics, not guaranteed chorus/drop identification: loud verses, repeated bridges, instrumental solos and heavily limited masters can win. No “most accurate” claim is made. Unit/Robolectric coverage includes lyric priority, density/repetition, energy windows/silence/invalid data, caching/cancellation/identity, weighted pools/exclusions, fade boundaries, scan invalidation and upgrade preservation. Actual MediaCodec output, provider timing, audible ramps and lifecycle/call behavior still require on-device tests across representative MP3/AAC/FLAC/WAV files and Android versions. CI success must be tied to the exact final schema-bearing commit.
