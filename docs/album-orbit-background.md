# Background-only album orbit / artwork glimpse

## Scope

Only the non-lyrics Now Playing backdrop is replaced. NowPlayingScreen, MorphingPlayerStage, foreground artwork/card, headers, icons, scrubber, timestamps, transport, capsule volume and footer are not edited. Existing root statusBarsPadding continues to bound the canvas. Lyrics keeps the separately verified immersive white-glow background and controls.

## Layers

1. Coil decodes a bounded cover copy. A cache-keyed worker transformation crops to a 120×120 texture, applies a separable 48dp-equivalent Gaussian (mapped through the viewport's crop scale), and bounds ambient input luminance. ContentScale.Crop draws the texture at 1.20× scale, clipped strictly inside the status-padded player surface. The prior cached texture is supplied as the next request's placeholder and Coil crossfades over 450ms; reduced motion disables the fade. Missing/failed artwork leaves the dark base and generated mesh, not a fake cover. The foreground cover uses its own unchanged sharp image request.
2. Palette extraction retains explicit Vibrant, DarkVibrant, Muted and Dominant swatches. Monochromatic covers receive deterministic complementary HSL hues. Each of four tint colors transitions over 600ms with FastOutSlowInEasing. The four large radial alpha masks are Gaussian-blurred to a 65dp-equivalent radius off-thread at 120×120, once per viewport size, for all API levels. Only tint and transform change per frame: 48% opacity, independent phased orbits. Warm saturated covers (>55% HSL saturation) use 10 seconds / 1.12–1.24 scale / ±16dp pan / ±4° rotation; muted or cool covers use 18 seconds / 1.10–1.16 / ±8dp / no rotation. Reduced motion fixes transforms and disables tint transitions.
3. The existing full-window contrast shade/vignette is retained over all background layers. White foreground and playback behavior remain unchanged.

## Luminance distinction

26–36% *relative luminance* cannot also be the final background for normal-sized white text: contrast is only approximately 2.4–3.4:1. The implementation uses ColorUtils.calculateLuminance to bound ambient swatches and blurred cover pixels to that range *before* the protective contrast shade. It does not claim a per-frame combined framebuffer luminance measurement or clamp. The final text zones are intentionally darker, preserving the existing white-cover contrast floor. No render-thread bitmap readbacks are introduced.

## Verification and remaining device checks

Regression coverage includes complementary/ambient palette bounds, motion range selection, actual native-Canvas blurred cover output and source ownership, and identical foreground bounds across palette/motion changes. Existing static waveform/seek/transport tests remain. A 60fps target is not a hardware guarantee; Android 10–15+ physical-device optics, thermals, image-load/crossfade timing, large font/foldable rotations and frame profiling still need acceptance. A prior image not yet in Coil's cache may fall back to the dark base during rapid skips. No new dependencies, network services, permissions, publication or merge are introduced by this implementation.

## Card integration and status-bar correction

The later request to draw behind a transparent status bar was explicitly reversed. Both background and foreground stay strictly below the existing solid adaptive status boundary. No MainActivity, shell, window transparency or foreground padding changes are made. The foreground card keeps the same measured bounds and crisp 16dp clip. Its former black shadow is replaced with cover-derived dark dominant tint at 65% opacity / 28dp elevation, plus an additional 28dp Gaussian ambient glow on Android 12+ and a 1px-equivalent 14%-white inner hairline. The outer card slot no longer clips off its own ambient shadow; the cover itself remains clipped. Android 10/11 retains the tinted native ambient/spot shadow without claiming RenderEffect Gaussian support.

## Exact-source acceptance

Implementation `bb50650d32b4df927b74ba9aa7252f3abf9e49cc` passed https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52833092651 : 894 Android tests, zero failures/errors/skips, lint, Room schema, debug signing, signed release APK/AAB and R8. New regression asserts exact foreground bounds across palette/motion changes and that the orbit backdrop matches the status-padded player surface. Local CI tooling: 84 tests passed; whitespace checks clean. Production publication and merging were skipped. This later documentation-only commit does not change verified runtime source. Physical rendering/performance acceptance remains pending.
