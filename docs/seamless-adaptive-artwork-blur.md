# Seamless two-layer adaptive artwork backdrop

This revision supersedes the previous lower charcoal gradient and aspect-fit sharp
art integration. Publication and PR merge were explicitly authorized. The user's
follow-up explicitly requires **both layers strictly below the black status bar**;
no edge-to-edge status-bar or system-UI changes are made.

## Render path

`NowPlayingArtworkBackdrop` owns two layers within one persistent host:

1. The actual album image fills the whole available player surface with Crop.
   API31+ applies 90dp unbounded hardware blur, 1.18 saturation and 1.18 overscan.
   API29/30 uses a cached 32px, saturation-graded **real Gaussian** worker result
   with high-quality upscale. Simply shrinking to 32px would not be equivalent
   to Gaussian blur. Cross-API results are similar in intent, not pixel-identical.
2. The same decoded source fills the top 60% with Crop. An isolated offscreen
   DstIn alpha mask stays opaque through 58% of its own height, then smoothsteps
   to transparent at its bottom. There is no horizontal feather/card border.

A black, translucent scrim uses exactly 0/.30, .18/.08, .55/.32, 1/.48 stops.
There is no opaque gray or charcoal lower-region replacement in this pipeline.
These specified alphas are contrast assistance, **not a mathematical luminance
cap or guarantee of WCAG contrast for every possible pixel in bright artwork**.
Physical bright-art contrast review remains an acceptance item.

Both incoming layers are prepared before one shared 450ms Crossfade changes the
frame. The previous completed frame remains visible while a new decode/legacy
blur is pending. Reduced motion disables the crossfade. Coil caches decodes;
legacy processed results share Coil's bounded memory cache with versioned keys.
Bitmap processing runs off-main-thread, never per animation frame. A deterministic
album/track-seeded three-stop dark gradient handles missing art, image errors and
first uncached load; no fabricated cover image is shown. Optional animated radial
blobs are deliberately omitted to avoid extra GPU blur/overdraw on low-end devices.

Cover, Lyrics and Queue retain this same host. Lyrics and Queue hide the sharp
layer through a separate visibility alpha, revealing the full-screen blurred
artwork instead of switching to a separate background renderer. Glass backdrop
capture records this background only, not the foreground or recursive popovers.
Transport, waveform, volume, lyrics timing, queue ownership and data are unchanged.

## Verification

Regression tests cover smoothstep endpoints/monotonicity, exact translucent scrim
anchors, deterministic seed-adaptive fallback and actual API29 Gaussian mixing
without modifying the original source (legacy worker exercised directly under
CI's pinned SDK36 Robolectric runtime, not a physical API29 device). Existing Compose checks retain a single
background node across modes, strict status-padded bounds and immutable foreground
control geometry. CI validates Android tests, lint, schema, R8 and production signing.
Physical devices, GPU/thermal profiling, cache-miss transition optics and measured
60fps remain unverified. No zero-lag or identical-cross-API performance claim.
