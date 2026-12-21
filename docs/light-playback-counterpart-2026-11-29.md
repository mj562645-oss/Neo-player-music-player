# Light Now Playing: counterpart of the dark reference

## Updated user direction
Make Light Mode a light version of the dark Now Playing UI, retaining the artwork-adaptive foreground idea. This supersedes keeping ordinary Now Playing dark in both appearances and the separate uniformly frosted Light Lyrics background.

## Changes
- `ArtworkColors.playback` now follows appearance. Both ordinary Now Playing and lyrics use the same palette selection; switching lyrics mode does not change the background style or ink.
- Light playback uses the exact existing layout, full-resolution artwork, 1.02x crop and saturation, without the separate 80px blur or desaturation. Dark playback is unchanged.
- The light gradient mirrors every dark reference stop, including the reading-mode treatment, reversing black shading to warm light shading. Its middle keeps 28% of the cover visible; its lower control area settles to a near-white 96% shade. There is no opaque bottom plate.
- Gradient opacity is at least 72%, so even black cover pixels provide enough luminance for a saturated dark ink to achieve 7:1 contrast without pure black. Recompute the same hue-locked foreground recipe against this new worst-case bound, not the former 96% uniform frost. Monochrome/missing-cover fallback remains #1C1C1E.
- Light glass now matches the dark glass's 16%/24% top/bottom translucency instead of the heavier 70%/55% frost. Real backdrop sampling, subtle light rims, pale Play/Pause discs with tinted glyphs, existing progress controls and static waveform geometry remain intact.
- Existing alpha contrast floors for upcoming/sung lyrics, metadata, inactive tracks and remaining time remain in force. Low requested alphas still cannot override accessibility bounds.
- Browse backgrounds and audio/session behavior are untouched.

## Validation
Updated the superseded dark-in-both-appearances tests, plus tests for matched gradient anchors, >=7:1 at every light gradient stop over black/white/saturated art, and native-canvas sharp cover edges with a smooth brighter control zone. The real route test checks regular/lyrics ink cohesion and identical artwork/header/control/scrubber bounds when changing appearance. The existing dark reference rendering, layout, waveform, lyric interaction and audio-focus suites remain required.

Android tests, lint, APK signature and R8 verification run in exact-SHA GitHub Actions. Physical-device visual/performance review is not available in this workspace.
