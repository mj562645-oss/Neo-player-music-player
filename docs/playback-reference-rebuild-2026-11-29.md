# Artwork-first playback rebuild

This supersedes the playback recipes in `playback-adaptive-foreground-2026-11-29.md` and `playback-light-screenshot-style-2026-11-29.md`. The user's comparison showed the previous grey/pastel presentation did not match their dark, artwork-backed video reference.

## Composition, not appearance-dependent colour substitution

Playback now deliberately presents as dark over **both** light and dark libraries. Collection, Stats, settings and browse appearance rules remain unchanged. Closing the player restores the underlying system-bar polarity through the existing registry.

- Draw a 1440px-bounded, centre-cropped source cover at full opacity, original saturation and 1.02 scale. No 80px blur, CPU blur transformation, 18% artwork opacity or 82% white veil on playback. The low-cost bounded mesh remains behind it only as the missing-art/loading fallback.
- Composite **one** full-window vertical black shade: `(0,.60), (.22,.56), (.50,.56), (.72,.72), (1,.96)`. RGB result is `source × (1−shadeAlpha)`. Even an entirely white source behind the minimum .56 shade produces approximately #707070, giving normal-size primary ink >4.5:1 contrast. The lower art deepens continuously, without a rectangular control plate.
- Neutral foreground: primary #FFFAFD; metadata and inactive icons white .72; unsung lyrics white .64; sung lyrics full primary ink. Progress/volume played track white, remainder white .32. Play disc uses primary ink with #16131A glyph. No source-hue dark ink, luminance-triggered light-player inversion, Screen or Multiply text compositing.
- Glass uses a pale lavender smoke at .16 alpha fading to dark plum at .24, a warm .52 top rim fading to white .10, one physical-pixel edge, 18px **local** backdrop blur at original saturation, and a small 4dp shadow. The same glass treatment applies to navigation, transport and utility pills. No .65 white capsule fills; artwork is still sampled behind glass on API 31+. API 29/30 retains transparent fill/rim without RenderEffect.
- Removed lyric-backdrop sampling from the control shadow: a transparent-to-black dissolve replaces the blurred copy of words that produced a ghosted milky layer. Existing lyric seeking, auto-follow, manual-scroll recovery, hide/reveal and transport callbacks are unchanged. Static specular rims replace moving phaser beams on playback surfaces.
- Existing Classic/Waveform scrubber choice, phone/wide layouts, global selected accent (active repeat/shuffle/like), accessibility and inset handling are preserved.

## Verification

Updated the ten foreground policy tests and playback appearance/track-change regressions to reject the old pastel behaviour. Three additional native-rendered pixel tests exercise the **production layer compositor** with white and split-colour artwork, checking retained image edges, a smooth dark lower gradient and translucent rather than white glass. These synthetic pixel tests are not a claim of pixel-perfect matching to the supplied video frame or physical-device QA. Required Android test manifest: 636. Exact-SHA CI results and APK are reported on delivery.
