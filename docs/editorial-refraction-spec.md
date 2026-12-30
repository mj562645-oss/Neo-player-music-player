# Editorial artwork and refractive popovers

Standing user requirement, additive to the full Now Playing/library/lyrics and selection briefs:

- `[PLAYLIST_EDITORIAL_BLEED_VIEW]`: playlist/album artwork spans the top 52% edge-to-edge, with a fixed 65dp alpha dissolve into the inherited adaptive canvas. Title 24sp bold, creator/artist 15sp, factual Year · Songs · Duration. Shuffle / stadium Play / Add controls; 42dp visual circles retain 48dp interaction targets. Borderless rows and indented .5dp separators.
- `[LIQUID_GLASS_POPOVER_MENU]`: anchored top-right overflow for Playlist/Album/Now Playing, 24dp corners, 28dp backdrop blur, **actual spatial backdrop displacement/refraction**, 1px specular rim, soft elevation. Add/Favorite/Share quick row, raised 58dp refractive pressed lens. Leading original rounded glyphs for Add to Playlist, Play Next, Play After, Edit Tags, coral Delete. Preserve real capabilities: no invented bulk tag editor; preserve confirmation and file permission flows.
- Now Playing: full-bleed upper artwork, fixed 50dp dissolve; lower-luminance >.72 dark scrim; left-aligned metadata, star/sparkles; static interactive waveform, borderless transport and four icon-only utilities (lyrics, EQ, queue, output). Keep adaptive light counterparts and responsive landscape/foldable/200% text.

Implementation uses Android 13+ RuntimeShader over a separately recorded GraphicsLayer. Rounded-rectangle distance-field normals displace real backdrop sample coordinates near the meniscus. Blur/tint/rim are secondary layers, not substitutes for refraction. Popup foreground is excluded from capture and remains sharp; no per-frame bitmap readback. Screen-space capture coordinates align the separate popup window. Earlier Android versions use the existing honest non-refractive fallback.

This is not release authorization. Native rendering, optical quality and hardware performance require device acceptance; software tests cannot establish those properties.
