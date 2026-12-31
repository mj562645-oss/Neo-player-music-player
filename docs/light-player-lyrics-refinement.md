# Light playback and synced lyrics refinement

## Implemented

- Existing artwork extraction supplies four dominant/vibrant-derived pastel mesh colors. HSL lightness is bounded to 84–92% and saturation to 22–36%, over white. Android 12+ uses a 65dp Gaussian mesh blur. Android 10/11 rasterizes a 120×120 mesh and performs separable Gaussian convolution on Dispatchers.Default when palette/viewport changes. Only the finished texture drifts per frame; reduced motion disables drift. No measured or guaranteed 60fps claim is made.
- The existing 50dp upper-artwork transition remains. The extractor now measures the bottom quarter's luminance; unusually dark edges request 86%-opacity frosted white instead of the normal protective frost. This is an opaque source-over dissolve into the ambient canvas, not displacement of the image.
- Both top chrome buttons have 36dp visual circles in 48dp targets. Light appearance uses white 68% frost, a hairline white 90% rim and charcoal glyphs; dark retains its glass treatment. Root statusBarsPadding precedes the backdrop, consuming the inset before child safe-area layout.
- Light metadata: 22sp SemiBold title, 16sp Medium secondary text at 58% charcoal, 20dp borderless favorite/fix symbols, coral favorite. Borderless transport and the existing dual scrubber remain. Light shuffle/repeat inactive opacity is 55%; footer icons are 58% charcoal, coral when active. Timestamps are 12sp and 52% charcoal. No MP3 badge is added.
- Light Lyrics no longer composes the full-bleed album background. The existing single morph-owned mini cover/title/artist header is retained, with a 40dp miniature in the narrow lyric layout; wide layouts retain the adaptive stage arrangement. Timed lyrics use 30sp Bold, 1.03x spring active emphasis, 34% adjacent-line alpha, and 22% distant alpha. Distant lines blur by 2.5dp on Android 12+, clearing with animated focus. Reduced motion disables scaling/blur transitions. Android 10/11 retains crisp distant text because Compose's text RenderEffect blur is unavailable there.
- Existing 3-second controls inactivity/reveal/seek behavior is retained. Light control scrim now fades from transparent white to 88% white and fully clears when controls hide; dark scrim is unchanged.

## Intentional limits and validation requirements

Lossless/Sing text is not fabricated: the player has no verified capability/status owner for those labels. Dark playback tokens, static waveform geometry, audio routing, queue and persistence behavior are not intentionally changed. The requested translucent inactive lyric and timestamp tiers are decorative emphasis levels, not a claim that those tiers meet normal-text WCAG contrast. Active text retains solid charcoal and the existing contrast checks.

Physical-device checks for status bars, tablet/landscape/large text, actual scrolling, GPU blur, thermal behavior and 60fps remain necessary. The legacy mesh work is bounded and off-main but has not been profiled on physical Android 10/11 hardware. Exact-source CI and publication are gated by tests, schema, lint, permanent production signing and R8. Publication is authorized for this change; merging is not.
