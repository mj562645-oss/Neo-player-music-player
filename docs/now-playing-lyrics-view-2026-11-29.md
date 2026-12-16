# Integrated Now Playing Lyrics View — 2026-11-29

## Scope

The Lyrics pill now toggles a reading mode **inside** Now Playing rather than opening the
standalone Lyrics Studio. The existing artwork-derived AmbientChromaticCanvas, fallback artwork,
Liquid Glass helpers, playback state/callbacks, Heart and Magic Wand are reused. No database,
scanner, permissions, service/controller or queue changes. Magic Wand remains tap-to-fix and
long-press-to-undo/search. Lyrics Studio is still available by long-pressing Lyrics, or via the
empty/plain lyrics tools actions.

## Implementation

- `MorphingPlayerStage`: one artwork node interpolates from centered hero to a 48dp rounded
  thumbnail, metadata moves beside it under the existing top chrome, four glass pills remain.
  Controls overlay the reading viewport; their disappearance does not resize/re-anchor lyrics.
  Short windows constrain the overlay below the sticky header; the transport container scrolls
  if needed, so volume and transport remain reachable.
- `LyricsControlsVisibility`: three seconds of idle **playing** hides transport/scrubber/volume.
  Touch reveals, pause/buffering/new song reveals, and holding any gesture prevents timeout.
  Pointer observation never consumes lyric scrolling, taps or slider gestures. An accessibility
  action also reveals playback controls. Reduced motion removes timed morph/fade animation.
- `NowPlayingLyricsViewport`: timestamp parsing is keyed to the current track's stored lyrics,
  preventing stale lines/seeks during track changes. Real LRC line timing only; no fabricated word
  timing. Plain text has no fake seek actions. Fetch/loading/empty states keep management access.
- `SyncedLyricsList`: keeps existing follow/browse/resume/scrub ownership; line taps seek the real
  timestamp and focus that line. Active text is white/bold; inactive text dims, with small bounded
  0.6/1.2dp per-visible-line blur on Android 12+. Android 10/11 and reduced motion use opacity only.
- `MainAppShell`: Lyrics dock action opens the integrated mode; pill/back/chevron return to album
  mode. Existing studio search/import/edit callbacks are unchanged. Required old test tags survive,
  including a compatibility wrapper for `now_playing_more_button` around Magic Wand.

## Verification

New `LyricsViewTest` contains 14 regressions: timeout, held gestures, pause/buffer/normal overrides,
track change, pointer passthrough, 48dp/single artwork, stable viewport/pills, short geometry,
real timestamp seeking, stale-song rejection, plain text and fetch/studio actions, plus full-player pill/surface/control integration.
CI required manifest: 414 tests in 37 suites. Python CI tooling: 37 passed locally; `git diff --check`
clean. Android build, Robolectric, lint, schema/permissions and R8 verification run **only in CI**;
see the final handoff for exact pushed SHA/run evidence (baseline results do not validate this change).

## Device acceptance still required

Check on Android 10 and a modern phone: dark artwork background continuity, sticky header,
active-line readability/seek, browse/resume, three-second hide, pause/reveal, horizontal scrub and
volume holds, line tap while hidden, system back, studio import/edit, long titles/large text,
landscape, tablet and navigation bars. Smooth 60fps is a design target, not a measured result;
frame-time profiling and visual/OEM behavior require a real device.
