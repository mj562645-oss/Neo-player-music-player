# Replay '26 editorial update — standing user brief

This is additive to the existing Replay data, audio-continuity and accessibility acceptance plans. It records requirements, not a completion claim. No merge: the user explicitly withdrew the merge request. No release authorization for these new changes.

## User-selected Now Playing direction

Restore the layout/artwork/transport design shipped in v1.0.1000489, but retain the newer original rounded Neo icon direction: star/star.fill for Favorite, sparkles for Auto-Fix, and icon-only lyrics/EQ/queue/audio-output utilities. Keep accessible names and static interactive waveform. Preserve the new Playlist/Album editorial headers and context popovers; do not revert those merely to restore Now Playing.

## Data hygiene, everywhere in Replay

- Clean track/artist/album display tags: underscores, website suffixes such as `- SongsLover.com`, bitrate suffixes such as `(256k)`, `(Lyrics)` and `[Official Video]`. Display-only; never rewrite stored identity/grouping keys.
- Exclude Unknown Artist and folder placeholders such as download from Top Artists and Top Albums. Rank the remaining real metadata contiguously.
- Dashboard and Highlight Reel must derive minutes, song counts and artist counts from the exact same local playback database and period snapshot. No fabricated totals or external telemetry.

## Dashboard — [REPLAY_DASHBOARD_SCREEN]

- Large Replay header; right-aligned 2026/All Time selector capsule; horizontal All Time, year, Jan–Dec pill rail with active Coral #FA2D48.
- Sticky header: opaque frosted 24dp blur/90% surface scrim; scrolling content must not bleed through text. No Dashboard/Highlight Reel toggle pills.
- One 16dp-radius warm coral-to-magenta mesh hero: “Every Replay tells a story. This is yours.”; centered white Play Highlight Reel pill.
- Preserve Neo's existing borderless coral Bezier listening rhythm graph, glow and scrub values.
- Tall 16dp-rounded artist portraits; white 1/2/3 ranks at top-left and artist/minutes at bottom.
- Songs/albums: 58dp borderless rows, 44dp thumbnails/8dp corners, ranks/counts and indented .5dp dividers.
- Listening signature: one native grouped inset card (#1C1C1E dark/#F2F2F7 light), 14dp corners, no borders, 32dp coral squircle badges, indented .5dp divider, personality/era and peak activity.
- Bottom full-bleed mesh Replay playlist banner with giant cropped ’26, Play and Shuffle pills.

## Control-free reel — [ADAPTIVE_REPLAY_REEL]

- Only ultra-thin segmented progress, small centered Neo Replay ’26 label, 28dp frosted circular close drawing at top-right and 32dp frosted circular share-up drawing bottom-right. Preserve 48dp accessible targets.
- Remove Appearance, speaker, Close text, Start, Previous/Next/Share text pills. Invisible left/right tap zones; hold pauses. TalkBack navigation/hold equivalents remain available.
- Only final recap shows full Share Image/Share Card glass pills. Export the requested card rather than silently navigating to another slide.

## Artwork — [ADAPTIVE_REPLAY_CANVAS]

- Per featured artist/album slide: actual full-bleed soft-focused artwork, 450ms crossfade, 18–22dp Gaussian-like preblur, gentle 1.08–1.16 transform drift. Aggregate stats/graph slides blend actual Top 3 covers diagonally.
- Preblur bounded 120×120 bitmaps off the main thread; no live frame blur/bitmap readback, no new paid/network dependency. Android 10–15+; 60fps remains a device target, not an unmeasured claim.
- Palette dominant/vibrant swatches and relative luminance: >.65 deepens dominant scrim to at least55%; <.25 enables30% vibrant center glow. Keep actual composited foreground contrast floors. Light uses luminous pastel82%-luminance wash and #1C1C1E text, artwork still visible.
- Giant translucent stacked2026, rounded covers, giant white1 peeking behind #1 cover, repeating faded bottom typography, existing coral Bezier graph. Summary uses Neo-owned glass: RenderEffect Android12+ and explicit93%-opacity optical/specular fallback Android10–11, no proprietary symbols/branding.
- Reduced motion disables decorative drift/crossfade; reduced transparency keeps a readable opaque counterpart. Preserve existing soundtrack handoff, call/focus/recording guards, export safety and real-data provenance.

## Current status

The Now Playing layout restoration and retained icons are implemented in the associated change. The new Replay requirements above remain pending implementation/verification; existing Replay work must be audited against this updated contract, not assumed complete.

### Now Playing restoration verification

Revision `06d3c39eaf8cc958d7a5b42236b4d54fba18c5d5` passed exact-source CI https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52722453083: Android tests/evidence, lint, committed Room schema, debug/signature checks, signed release APK/AAB and R8. Publication and schema export were disabled/skipped. Local Python CI-tooling suite:84 passed. No merge performed. This verification applies to the Now Playing restoration/icon combination, not the pending Replay redesign above. Device visual/accessibility acceptance remains pending.
