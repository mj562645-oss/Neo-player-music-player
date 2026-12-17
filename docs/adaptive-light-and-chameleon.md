# Adaptive Light + Chameleon surfaces

This revision supersedes the earlier dark-only appearance policy. Light, Dark and Auto (System) are persisted again. Existing Dark selections and unknown-value fallback remain Dark; Auto observes the live device configuration. Changing appearance does not recreate playback ownership or the library.

## Surface policy

- Browse/library feeds: `#FFFFFF`, deep ink, `#8E8E93` metadata, `#FA2D48` links/active controls. Artwork does not tint the light browse canvas. Media captions and all library feeds use the same local foreground tokens. The common media-card wrapper is unboxed in light browse; artwork itself retains clipping and a one-physical-pixel inner hairline. Rounded album covers use 10dp corners, with full-bleed and circular artwork exempt.
- Settings: `#F2F2F7` grouped canvas, white inner groups, cool 12%-opacity inset dividers. Standard modal/container tokens use the same grouped palette. Profile name/handle and avatar placeholders inherit the active appearance, while the edit pill remains coral with white text.
- Glass: white at 76%, 90% white rim, low-opacity black shadow and 28px/180% shared-backdrop sampling in light mode. The lower dock has a white 88% progressive fade. Its normal-text-size portrait dimensions are 52dp mini-player and 56dp tabs/detached search; accessibility text can expand controls instead of clipping. Active tabs use a 6% ink oval and bold coral label/icon. Inactive controls follow ink, not hard-coded white.
- Replay: white canvas with a coral/violet/cyan aura that dissolves into white. Ranked artist artwork deliberately keeps its dark image scrim and white photo-overlaid numerals/text.
- Onboarding: the cinematic teal image and its overlaid white editorial copy intentionally remain dark in both appearances. The profile form and photo placeholder use the selected appearance. This is an artwork treatment, not an unconverted light-mode form.

## Artwork polarity (independent of browse appearance)

`AdaptiveArtworkTheme` owns a local palette for Now Playing, synced lyrics, Queue and full-bleed collection details. It does not install a second global application theme or change playback state.

Extraction uses Coil's local/content/file/HTTP-capable image pipeline off the main thread, bounded decode dimensions and the existing URI cache. Palette's swatches exclude near-white, so brightness is measured from the original cover pixels **before** dark HSL normalization. A small white logo cannot invert a mostly dark image. Very bright, low-chroma/pastel covers produce a luminous tinted white wash and `#1C1C1E` foreground. Saturated/rich/dark covers retain a dark, cover-derived mesh and white foreground. Every rich mesh endpoint is luminance-bounded to retain at least 4.5:1 primary-text contrast. Missing/inaccessible artwork has a deterministic rich fallback.

The mesh is three overlapping continuous radial color fields, so it remains smooth without allocating a full-resolution blurred bitmap each frame. Artwork is re-extracted on cover changes, not on each playback-position tick. The existing shared-backdrop blur uses RenderEffect on API 31+; older Android versions retain the translucent material/rim/shadow fallback rather than blurring foreground text. Blur and saturation values are design targets, not a claim of native iOS refraction.

Primary text, active lyrics, transport glyphs, seek fill and volume thumb share the local polarity. Inactive lyrics use 45% white on rich surfaces or 35% charcoal on pastel surfaces; inactive slider rails use 20% foreground. The Play disc uses foreground with the inverse glyph. Detail navigation has a separate bright/dark overlay material; the cover dissolves into the same local canvas used by its tracklist.

System bars use an ordered, composition-owned surface registry. A queue over a player can change polarity; dismissing it restores the underlying player's polarity, and dismissing the player restores browse. No overlay unconditionally resets status icons to the global Light setting.

## Verification

The required suite baseline includes exact light tokens, saved Light/Dark/Auto modes, live system resolution, original-pixel white/pastel detection, saturated/dark contrast, mixed-cover non-inversion, nested system-bar restoration, actual local-image track changes and state-preserving theme changes. Existing drawer and dock tests now assert the restored choices and requested 52/56dp dimensions. Full Android tests, lint, Room schema checks, APK signature verification and R8 are run on the pinned commit in CI.

Physical-device review is still needed for image-provider behavior, Android-version-specific blur/shadow rendering, system-bar transitions and visual matching on phones/tablets. Robolectric passing does not establish pixel-perfect equivalence to Apple Music.
