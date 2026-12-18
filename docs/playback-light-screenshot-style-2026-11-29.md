# Playback screenshot-style light-mode refinement

This supersedes the light-mode formulas in `playback-adaptive-foreground-2026-11-29.md`; dark playback and the screenshot's layout/control geometry are unchanged.

- Chromatic artwork: preserve the extracted vibrant hue, cap saturation at 65%, and set HSL lightness to 17%. Neutral covers use #1C1C1E. Primary title, primary icons, elapsed progress, waveform bars, play disc and volume fill share that high-contrast ink.
- Metadata uses the same ink at 68%; inactive shuffle/repeat at 18% black; remaining progress at 15% black. Inactive lyric treatment and current-word glow remain in place. Secondary text and light scrubbers use bounded Multiply compositing, not a new blur/readback per frame.
- Light mesh and blurred cover use one shared transform: desaturate to 60%, bound the source white point to #F8F8FA, then lift with 82% #F8F8FA. White/pastel covers remain a cool bright neutral; very dark covers remain lifted in light mode. Palette selection uses rendered endpoint luminance, not raw-cover luminance. Dark mode retains its existing rich backdrop and tinted off-white controls.
- Playback glass is 65% white in light mode, retaining its tint, sampled blur and existing specular rims. This does not change browse/collection glass presets.
- Previous/Play/Next use soft 8% black circular press feedback in light mode (8% white in dark), without a new outline. The click owner is singular; cancellation does not trigger playback. The lyrics-management play control keeps its existing press scale and adds the same tint.
- Classic and Waveform share the same theme tokens and remain selectable/persisted as before. No layout, safe-area, transport ordering, Lyrics/EQ/Queue/More arrangement, queue ownership, or audio-engine changes.

Verification manifest: 623 Android tests, including hue/lightness/contrast, white/pastel bounds, dark-cover lift, soft press cancellation/callback count, and existing waveform/settings coverage. CI-tool suite: 50 tests. Exact-SHA Android CI performs tests, lint, schema, signature, publication and R8 verification; delivery reports executed results. Physical-device rendering/60fps certification is not claimed.
