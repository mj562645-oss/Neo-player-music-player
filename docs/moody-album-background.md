# Moody, below-status Now Playing mesh

## Confirmed contract

Dark Mode is permanent; Settings, portrait drawer and tablet sidebar have no Light/Auto selectors. Existing saved Light/Auto values resolve Dark without clearing data. The prior publication of the 48dp background experiment was cancelled and that design was reverted. This new implementation follows the later 32px / 80dp moody specification, with explicit authorization to publish after verification.

**Background and foreground remain strictly below the solid status-bar boundary.** No transparent status window or drawing behind it is introduced. Existing root statusBarsPadding and safe insets remain unchanged.

## Renderer

- A separate Coil transformation crops a cover copy to 32×32 and applies separable 80dp-equivalent Gaussian diffusion on Dispatchers.Default. Bilinear filtering and 1.20x presentation produce a soft color cloud, not a sharp background cover. The foreground cover uses its unchanged sharp request. Coil cache identity includes the renderer version and viewport; 450ms crossfade uses the prior cached image when available. Missing artwork falls back to the dark base and mesh.
- Explicit Vibrant, DarkVibrant, Muted and Dominant Palette swatches drive four colors; monochrome covers receive deterministic complementary HSL hues. Tint transitions use 600ms FastOutSlowInEasing. Four large radial alpha masks are blurred off-thread at 32×32 once per viewport size. Tints and GPU-layer transforms change per frame; no bitmap readbacks, random noise, grain or time-driven waveform heights.
- Warm/high-saturation covers use a 10-second orbit, 1.12–1.24 scale and ±16dp pan. Cool/muted covers use 18 seconds, 1.10–1.16 and ±8dp. Reduced motion fixes all transforms and disables fades/tint transitions. No physical 60fps guarantee is claimed.
- ColorUtils.calculateLuminance bounds ambient swatches and preblurred cover pixels to 16–22% relative luminance before a #111010 contrast vignette. The vignette intentionally darkens the title/control/footer area further. This is not a per-frame framebuffer clamp: overlaps, missing-art fallback and the final vignette can be below the nominal input range. The upper-bound and actual white-contrast policy are tested.
- The crisp card keeps its position and 16dp clip. Its old black shadow is replaced by a dark dominant-cover tint, 28dp native ambient/spot elevation at 65% alpha, a subtle additional Gaussian glow on Android 12+, and a 1px-equivalent white/14% hairline. API29/30 retain the native tinted shadow without claiming unsupported RenderEffect blur.

## Scope and acceptance

No foreground layout measurements, spacing, icon geometry or playback callbacks are intentionally changed. Three-button transport, removed Shuffle/Repeat UI, capsule volume, stored scrubber choice and white-glow lyrics remain. Lyrics background retains its prior separate renderer. Existing signing identity, library, playback and preferences are preserved.

Tests cover dark-only preference restoration, absence of theme controls, palette bounds and complementary hues, motion parameters, bounded 32px native-Canvas output without mutating the sharp source, unchanged foreground bounds across palette changes, and backdrop containment inside the status-padded surface. Physical Android 10–15+ frame profiling, thermals, optics, large-text/foldables and rapid-skip crossfade behavior remain pending. Publishing is authorized; merging is not.

## Unified darker player revision

Cover, synced lyrics and the embedded queue now share the same persistent
`AmbientChromaticCanvas`/`AlbumOrbitBackdrop` node inside `NowPlayingScreen`.
The canvas is outside the queue foreground fade and never switches to a separate
reading-surface renderer. Queue entry points enter the same player root; closing
queue returns to the prior cover/lyrics foreground without replacing the mesh.
Queue retains occurrence-token playback, reorder, remove, clear, shuffle, repeat,
autoplay and crossfade callbacks. Its list adds a 10% black readability scrim,
44dp thumbnails and indented 0.5dp dividers; transport stays pinned in embedded
mode. A collapse control returns from the queue. Synced lyrics retain white glow
and the existing auto-hiding control scrim. Portrait lyrics use a 40dp thumbnail.
Existing adaptive wide lyrics arrangement is retained.

The user's follow-up explicitly requests a darker background in **all** views,
including Cover. Ambient input normalization remains 16–22% relative luminance,
but the shared #111010 overlay is now 48/54/72/88% alpha at the existing gradient
stops (previously 25/32/62/82%). This intentionally yields darker final output;
it is not a final-framebuffer 16–22% brightness guarantee. No opacity is applied
to the album cover, lyrics, queue text or controls. The existing strict
below-status-bar boundary is retained, rather than adopting the contradictory
edge-to-edge wording in the pasted template.

Regression tests cover darker output and white contrast in every shade zone,
and unchanged identity/bounds of the single mesh semantics node across Cover,
Lyrics, Queue and back. Physical frame-time and optical verification remain
pending. Publication after CI was explicitly authorized; no merge is authorized.

## User-supplied artwork-curtain reference (supersedes portrait card)

The subsequent supplied reference image changes portrait Cover from a floating
rounded card to sharp, full-width upper artwork that dissolves into the dark
album-tinted lower player. `ArtworkCurtainBackdrop` adds that sharp upper curtain
over the same persistent darker mesh. Its offscreen DstIn alpha fade reaches
transparent before the lower controls; a separate charcoal gradient protects
the metadata and transport. This is an actual artwork fade, not a blurred cover
presented as sharp. Cover, Lyrics and Queue all keep the same backdrop node.
The existing below-status-bar boundary matches the supplied reference.

Portrait album-cover mode no longer draws a duplicate floating cover card; the
measured foreground slot preserves existing title, transport and footer anchors.
Explicitly selected vinyl mode remains supported. Wide/tablet keeps its adaptive
split layout and sharp card, since the reference only defines a portrait layout.
Lyrics retain their compact thumbnail, pure-white glow and control scrim. Queue
retains its shared mesh/curtain plus list scrim. No artwork is fabricated for a
missing or unavailable cover: the mesh fallback stays visible. User-supplied art
is not bundled into the app. Physical-device/reference optical matching remains
unverified. Run 52844911853 was cancelled before replacing the old design.

## Confirmed correction: normal cover, moderate blur, lighter adaptive colors

This supersedes the artwork-curtain and extra-dark revisions above. The user
clarified that the album must NOT fill the screen, confirmed a normal-sized
square with softly blended edges, and then requested moderate—not heavy—blur
and a less-dark adaptive background. Publication after implementation was
explicitly authorized again.

- Deleted the sharp full-screen artwork curtain. All three foreground modes use
  only the same persistent blurred artwork/Palette background.
- Restored the normal foreground album square at its existing measured geometry.
  `SoftAlbumCover` keeps the center sharp and feathers only the outer 3.5% on
  each axis using isolated offscreen DstIn masks. No raised card shadow or extra
  white border is added. Lyrics thumbnails remain crisp at 40dp with 8dp corners.
- Artwork diffusion is now 36dp-equivalent rather than 80dp; large color masks
  retain 80dp diffusion to avoid hard blob outlines. Work still happens once per
  artwork/viewport off-main-thread on the 32px plane, not per frame. New v4 cache
  keys prevent old heavily blurred artwork from being reused.
- Shared charcoal gradient alpha is reduced to 22/28/54/74% (previously
  48/54/72/88%). Ambient colors still follow the current album; the lower gradient
  and lyric-control scrim protect white text without darkening the sharp cover.
- No sharp background is introduced for Lyrics or Queue. Neither view swaps out
  the persistent background. Status-bar boundary, controls, callbacks, vinyl
  option and adaptive wide layouts remain intact.

Tests check the lighter shade against the previous revision with white contrast,
and a normal square smaller than the portrait surface with no wallpaper node,
plus persistent background identity through Cover/Lyrics/Queue. Physical-device
optical review and frame profiling remain pending.
