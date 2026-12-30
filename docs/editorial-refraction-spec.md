# Editorial artwork and refractive popovers

Standing user requirement, additive to the full Now Playing/library/lyrics and selection briefs:

- `[PLAYLIST_EDITORIAL_BLEED_VIEW]`: playlist/album artwork spans the top 52% edge-to-edge, with a fixed 65dp alpha dissolve into the inherited adaptive canvas. Title 24sp bold, creator/artist 15sp, factual Year · Songs · Duration. Shuffle / stadium Play / Add controls; 42dp visual circles retain 48dp interaction targets. Borderless rows and indented .5dp separators.
- `[LIQUID_GLASS_POPOVER_MENU]`: anchored top-right overflow for Playlist/Album/Now Playing, 24dp corners, 28dp backdrop blur, **actual spatial backdrop displacement/refraction**, 1px specular rim, soft elevation. Add/Favorite/Share quick row, raised 58dp refractive pressed lens. Leading original rounded glyphs for Add to Playlist, Play Next, Play After, Edit Tags, coral Delete. Preserve real capabilities: no invented bulk tag editor; preserve confirmation and file permission flows.
- Now Playing: full-bleed upper artwork, fixed 50dp dissolve; lower-luminance >.72 dark scrim; left-aligned metadata, star/sparkles; static interactive waveform, borderless transport and four icon-only utilities (lyrics, EQ, queue, output). Keep adaptive light counterparts and responsive landscape/foldable/200% text.

Implementation uses Android 13+ RuntimeShader over a separately recorded GraphicsLayer. Rounded-rectangle distance-field normals displace real backdrop sample coordinates near the meniscus. Blur/tint/rim are secondary layers, not substitutes for refraction. Popup foreground is excluded from capture and remains sharp; no per-frame bitmap readback. Screen-space capture coordinates align the separate popup window. Earlier Android versions use the existing honest non-refractive fallback.

This is not release authorization. Native rendering, optical quality and hardware performance require device acceptance; software tests cannot establish those properties.

## Verification and remaining acceptance

Exact implementation revision `4c60379db5003f202f0c3c77c990a0e5f5f0eb93` passed https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52709660922.
Android unit/Robolectric suite, lint, Room schema, debug/signature, signed release APK/AAB and R8 jobs passed. Local CI-tooling tests: 84 passed; diff whitespace check passed. Publication/schema-export jobs were disabled/skipped.

The menu dispatches actual playlist, favourite, sharing and queue operations. Collection Delete uses the existing confirmation/consent owner; bulk Edit Tags is not fabricated (only single-track collections expose that tool). Playlist rename and cover actions remain available separately. Play After appends at the queue end, not at an invented collection-relative position.

The .72 lower-artwork threshold is evaluated from a one-time cached 64px decode. In dark appearance it adds the dark scrim; light appearance retains the established contrast-bounded light shade/ink counterpart. The shared static scrubber and all playback callbacks remain intact. Software Canvas and pre-Android-13 devices deliberately use non-refractive fallbacks. Hardware displacement/refraction appearance, native popup alignment across device/window types and 60fps performance have not been device-verified; passing software tests is not optical acceptance or a claim of pixel-identical rendering to the reference images.
