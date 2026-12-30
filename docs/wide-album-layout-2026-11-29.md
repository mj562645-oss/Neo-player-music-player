# Standard landscape / tablet Now Playing — 2026-11-29

## Change scope

Extends the existing single five-slot `MorphingPlayerStage` rather than introducing a second player,
background or control set. Standard wide mode now uses equal halves: large centered artwork left,
metadata/Heart/Magic Wand/seek/transport/volume and four glass pills right. Artwork has a 24dp corner
radius and fits within its own half with comfortable height/width margins. The right header clears
the floating options button. Metadata and transport form a vertically centered group, with pills
anchored at the bottom of the right pane.

The responsive window policy (renamed `useWidePlayerLayout`) is shared by both modes: >=840dp width,
or >=600dp landscape width. Narrow multi-window/portrait retains the original centered presentation.
Wide chrome floats in both modes, the top-center label is hidden from rendering and accessibility,
and portrait keeps its label. Existing Chameleon background/palette/glass rendering is retained.

The existing lyric-mode progress now interpolates between the standard 50/50 geometry and lyric
42/58 geometry while one independent window-width animation handles resizing. Artwork, metadata,
transport and pills keep the same composition nodes, callbacks and state; artwork shrinks/moves and
controls/pills shift left while the right lyric pane fades in. The heavier existing lyric-background
blur setting still applies only to wide Lyrics View. Reduced motion settles immediately.

Wide standard mode always exposes the existing volume row, uses white ink for the custom sliders
and solid primary disc (dark glyph), shows elapsed/remaining times, and keeps Lyrics/EQ/Queue/More.
No new playback/controller/scanner/database/permission logic. Heart and Magic Wand keep their
existing semantics (tap fix, long press undo/search). Extreme short windows/large text can scroll
the transport area; artwork and pills remain in their columns.

## Files and verification

- `NowPlayingScreen.kt`: share wide chrome/control styling, maintain portrait and callback behavior.
- `MorphingPlayerStage.kt`: add standard-wide endpoint geometry; reuse existing lyric endpoint.
- `WideAlbumLayoutTest.kt`: 10 new tests for 50/50 geometry, centering, chrome, controls/callbacks,
  elapsed/remaining, short height, tablet portrait, large text, idle, resizing and animated toggles.
- `WideLyricsLayoutTest.kt`: update its exit-to-standard expectation to the new requested layout.
- CI required suite manifest: 443 tests / 40 suites, with source parity enforced.

Python CI tooling tests and diff whitespace checks run locally. Android compile, Robolectric, lint,
APK, schema/permission parity and R8 run only in GitHub CI; exact final SHA/run evidence is in the
handoff. No previous revision's passing results should be treated as proof for this change.

## Outstanding physical-device acceptance

Check Android 10 and a modern phone/tablet: rotation in both modes, transitions while playing,
artwork and safe-area/cutout spacing, volume and seek gestures, long titles and large fonts, white
disc contrast and Chameleon background continuity. Smooth frame pacing/60fps requires device
profiling and is not claimed from the layout tests. Existing playback continues through the same
service/controller; no device playback result was measured in this work.
