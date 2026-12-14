# Phase 2: local-track crossfade

## Scope and architecture

- The existing ExoPlayer remains the MediaSession player and sole audio-focus owner.
  Its queue, shuffle traversal, repeat mode, notifications, widgets, metadata updates,
  checkpointing and history remain in place.
- A private second ExoPlayer prepares the resolved next local item, muted, up to two
  media seconds before the fade window. The saved 0–12 second setting now controls
  complementary linear volume ramps. Off creates no second player.
- The fade uses decoded media position rather than a wall-clock timer. Both decoders
  use the same playback parameters and EQ/bass/loudness settings. Short tracks cap the
  window to half their duration; a late decoder preparation shortens the overlap.
- At the normal automatic boundary, the primary seeks to the position already heard
  on the incoming decoder. The incoming decoder remains audible until the primary
  is ready and within 150 ms, with a two-second maximum handoff/retry window. The
  primary queue is never cleared or reconstructed for a fade.
- This is **not a sample-accurate software mixer**. Decoder scheduling and seek precision
  can produce a small discontinuity at handoff. CI cannot establish audible gaplessness.

## Safety and fallback

- Local content/file/resource URIs only. Remote streams and unknown-duration outgoing
  tracks retain the normal Media3 transition. Repeat-one and absent/same-index next
  items do not overlap. Shuffle/repeat-all use Media3's resolved next index.
- Pause, seek, skip, queue source/order changes, shuffle/repeat/speed changes, focus
  suppression, decoder errors, turning the setting off and service destruction release
  the preview and restore the primary volume. Metadata-only replacements are excluded
  from the queue identity, so artwork/tag refreshes do not restart either decoder.
- Preview errors/buffering fall back to normal playback and do not retry repeatedly
  for the same source/queue identity.
- End-of-track sleep explicitly suppresses crossfade through a MediaSession custom
  command. Timed sleep pauses the primary and therefore cancels any active overlap.
- No database, schema, credentials, app identity, release configuration or existing
  test tags are changed in this phase.

## Verification

`CrossfadeEngineTest` uses deterministic fake transports to exercise preparation,
complementary gains, normal and timed-out handoff, synchronous/deferred internal
seek events, manual cancellation, pause/off/sleep, queue edits versus metadata-only
updates, shuffle/repeat traversal, errors/buffering, short tracks, unknown durations,
stream exclusion, late preparation and factory failures. These tests prove policy
and lifecycle behavior, not Android decoder/audio-focus or audible quality.

Run the full Android CI unit/Robolectric suite, lint and debug assembly against the
exact pushed phase commit. CI evidence and SHA are reported in the phase handoff.

## Required device checks (not run in the sandbox)

1. Off versus 2/6/12 seconds on local MP3/AAC/FLAC tracks; listen for gain behavior
   and clicks/gaps/repeated audio at the decoder handoff, including short songs.
2. Pause/resume, scrub, next/previous, queue edits, repeat-one/all and shuffle during
   preparation, overlap and handoff; check notification/widget/lock-screen controls.
3. Incoming unreadable/deleted file, unsupported codec and slow storage: no orphan
   playback, no persistent attenuation, normal transition/error fallback.
4. Headphone unplug, Bluetooth routing, calls, navigation ducking and focus loss:
   confirm neither decoder continues audibly after the primary is suppressed.
5. End-of-track and timed sleep, service destruction, EQ on/off and playback speed.
6. Now Playing Fix/artwork updates during an overlap: no queue reset or playback restart.
