# Album-adaptive playback foregrounds

Scope: Now Playing, Synced Lyrics (inline and management sheet), and Playing Queue. Browse/collection themes, selected accent palette, navigation, queue ownership, audio processing, and Classic/Waveform preference are unchanged.

## Shared tokens and contrast

`PlaybackForeground.resolve` creates explicit sRGB percentage blends:
- Dark/rich: primary and played progress = 92% white + 8% source dominant color; metadata = 85% white + 15% dominant at 65% alpha; inactive lyrics = the same secondary tint at 35%; unplayed progress = 22%. The play disc uses primary with an obsidian glyph.
- Light/pastel: primary and played progress = 82% #1C1C1E + 18% darkest sampled opaque source tone; metadata 62%, inactive lyrics 26%, unplayed progress 18%; white glyph on the deep-ink play disc.
- Deep ink is selected only for light appearance and finite rendered-backdrop luminance >= 0.55. Below that boundary, the resolver retains off-white even in light appearance. Dark appearance always stays off-white, including white covers.
- The light backdrop is 82% white / 18% artwork, not a raw-cover luminance decision. Thus a black cover normally still produces a pastel wash and correctly uses ink. The dark-backdrop/light-appearance resolver path supports a genuinely rich backdrop, not a dark *source* which has already been washed white.

`ChameleonSwatches` retains the darkest opaque sampled pixel alongside the raw dominant color. Existing bounded/cached worker-thread extraction supplies both; fully transparent pixels are ignored. Playback mesh endpoints are contrast-bounded for tinted rather than pure white foregrounds. API 29/30 cached CPU artwork blur remains intact; API 31+ keeps RenderEffect blur. No frame-by-frame pixel readbacks are introduced.

`AdaptiveArtworkTheme` supplies playback-only tokens through `LocalPlaybackForeground` and the local Material color scheme. Nested collection themes explicitly clear the playback token provider, then restore it on exit. The app-wide accent still indicates favorite/shuffle/repeat/selection states; regular titles, transport, waveform/classic elapsed fill, volume fill and timestamps use the album-neutral tokens.

## Compositing and lyrics

Secondary metadata/timestamps and inactive lyric lines use bounded text-layer Screen (off-white) or Multiply (deep-ink) blending. Existing outer lyric edge-fade groups may isolate the blend from the ambient background; native compositing is used within those groups rather than adding costly per-word backdrop sampling.

Enhanced LRC word onsets illuminate progressively. Only the currently sung word receives the 12 px soft tinted 35%-alpha shadow; previous sung words stay sharp. Pending word spans use inactive tokens. Ordinary LRC remains line-synced without invented word timings. Tap-to-seek, follow/manual browse, layout geometry, reduced-motion behavior and auto-hide logic are preserved.

## Verification scope

Required Android manifest: 618 tests, including 10 added cases for exact channel mixes and alphas, threshold/fallback, non-finite luminance, bright/dark endpoint contrast, transparent-pixel darkest-tone extraction/source ownership, current-word-only glow, provider isolation and tint changes without seeks. Existing pure-white playback expectations were updated to album-tinted tokens; browse/detail expectations remain unchanged. Local CI-tool suite: 50 tests. Android test/lint/schema/signature/R8 execution and APK publication are verified against the exact pushed SHA by remote CI; the result is reported at delivery. No device-frame-rate or physical-device color certification is claimed.
