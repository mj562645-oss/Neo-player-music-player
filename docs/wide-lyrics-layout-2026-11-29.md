# Landscape / wide Lyrics View — 2026-11-29

**Follow-up:** standard wide mode now has a 50/50 split too; see
`wide-album-layout-2026-11-29.md`. Its layout supersedes the original centered-standard exit
expectation described below. The responsive policy is now named `useWidePlayerLayout`.

## Scope and layout

- Responsive to the actual Now Playing window: width >= 840dp, or landscape width >= 600dp.
  Narrow multi-window retains the phone presentation. Only Lyrics View enables the split.
- The same five stage slots (artwork, metadata, lyric viewport, transport, pills) interpolate into
  a roughly 42/58 split with a 28dp gutter. The left column has 280dp minimum/500dp maximum budgets;
  ratios adapt at the smallest widths and on very large screens. Overall content caps at 1400dp.
- Left: rounded artwork scales into the available height, then title/subtitle/format, original
  Heart and Magic Wand, original seek/transport/white primary disc/volume, four glass pills.
  Controls stay visible during playback in wide mode. Dense landscape reduces spacing, not the
  custom control shapes or callbacks. At extreme short heights/large fonts only transport can
  scroll within its reserved area; artwork/metadata/pills and the separate lyric pane do not scroll.
- Right: full safe-area height under the floating top bar, independent scrolling, bounded edge fade mask,
  white bold active line, 35% white inactive lines and existing 0.6/1.2dp supported-device blur.
  Android 10/11 and reduced motion keep the opacity fallback. Active/tapped lines center vertically;
  first/last line padding permits the same center anchor. Manual browsing and resume sync survive
  in-place window resizing and saved-instance restoration. No duplicate player/controller or screenshot/crossfade artwork copies.
- Wide-only top title fades to zero and is removed from accessibility semantics. The wide chrome overlays rather than consumes a row of height; its inset animates with
  the layout. The drag handle,
  chevron and options button remain. Portrait keeps the title, per the user's earlier correction.
- Existing Chameleon artwork/palette/glass renderer is reused, with its existing heavier artwork
  blur setting in wide Lyrics View. Display cutout padding protects landscape controls.

## Timing

`LrcParser` accepts optional Enhanced LRC `<mm:ss.xxx>` word onsets. It strips those tags for clean
line display and exposes real word offsets/timestamps; ordinary LRC has no synthesized words.
Only active enhanced lines progressively illuminate words as those timestamps are reached.
Invalid/nonmonotonic/out-of-line word times degrade to clean line-level lyrics. Stored lyric text,
Room schema, entities/DAOs, playback engine and permission declarations are unchanged.

## Changed code

`NowPlayingScreen`, `MorphingPlayerStage`/window policy, `NowPlayingLyricsViewport`,
`SyncedLyricsList`, `LrcParser`, `MainAppShell` (save expanded player across recreation); new `WideLyricsLayoutTest` and `LrcWordTimingTest`; CI suite manifest.
Existing required test tags, studio search/import/edit, Magic Wand fix/undo and playback callbacks
are preserved. Standard album mode stays centered rather than using the split.

## Verification and limitations

Initial required manifest: 433 tests / 39 suites (19 new tests). Python CI-tool tests: 37 passing;
Android verification is CI-only, with exact pushed SHA evidence recorded in the final handoff.
The tests cover window policy, split geometry, chrome, controls/actions, standard-mode exit,
short landscape, centered seek, resizing/browse state, animation, real word timing and fallbacks.

60fps is a target, not a benchmark result. Physical Android 10/modern device checks remain for
frame timing, blur/edge-mask quality, landscape cutouts/system bars, very large fonts, tablet
portrait/landscape, rotation while scrubbing/browsing, and real imported word-timed lyrics.
