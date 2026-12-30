# Light lyrics: artwork-adaptive ink

> Background/scope updated by the subsequent user request in `light-playback-counterpart-2026-11-29.md`: light regular playback now follows the same style too, with a continuous light gradient and unblurred artwork instead of a uniform frost. The ink idea and contrast gates remain.

## Scope
Explicit light appearance + lyrics only (both the dedicated Lyrics view and Now Playing's lyrics mode). Ordinary Now Playing and dark lyrics retain their reference palette. Browse backgrounds and the static waveform geometry are unchanged.

## Palette and background
- Retain primary/secondary artwork accents before the existing bright-cover averaging/ambient normalization. Neutral/grayscale and missing artwork use #1C1C1E.
- Lock the primary HSL hue, boost saturation (0.55–0.90), and binary-search lightness up to 0.30 against the darkest possible frosted background, targeting >=7.1:1 with rounding margin. Never generate pure black. A coloured secondary can supply the hue if the primary is neutral.
- Blur/desaturate artwork behind a bounded #F8F7FA 96% frost. Even an all-black cover stays within the tested light background bounds. Light glass, system-bar polarity and the progressive lyrics control scrim use light surfaces, not the dark reference scrim.

## Hierarchy and accessibility tradeoff
The requested 25–45% text opacity and 30–35% secondary-label opacity cannot meet AA on a light background, even with black ink. The implementation therefore treats those values as starting preferences and raises alpha after compositing:
- Active: primary ink, full opacity, >=7:1, 1.07x visual scale, ExtraBold, crisp 1px ambient shadow rather than a 12px dark glow.
- Upcoming: same ink, >=4.5:1, SemiBold.
- Sung: same ink, >=3:1 for >=24sp large text; >=4.5:1 below that threshold.
- Inactive progress tracks: >=3:1; remaining time: >=4.5:1. Elapsed time and active progress use the solid primary ink.
- Scale, alpha and a very restrained 0.35dp inactive focus blur interpolate over 240ms; reduced motion disables these transitions/blur. Light lyrics omit the viewport edge opacity mask, which would otherwise defeat the contrast floor. Enhanced-LRC word timing keeps its real timestamps and uses a crisp light elevation.
- Play/Pause is primary ink on a pale disc; Skip, other transport glyphs and active waveform fill share the same ink. Waveform bars remain static.

These are composited colour-contrast guarantees against the bounded background, not a claim of a complete WCAG conformance audit (e.g. pixel-level antialiasing/blur or every app dialog). Device visual/performance and accessibility QA is still needed.

## Regression coverage
Nine palette/contrast tests cover a 72-hue sweep, neutral extraction, secondary hues, missing art, composited hierarchy, inaccessible requested opacity, worst-case backgrounds and unchanged dark playback and non-darkening light glass. Five UI/native-canvas tests cover theme opt-in, lyric typography/tap seeking, scrubber timestamp cohesion, and actual frost rendering over black art, plus the real light lyrics route and return to ordinary dark playback. Existing waveform, lyric-follow, word timing, small/wide layout, focus and browse suites remain in the exact-SHA CI gate.
