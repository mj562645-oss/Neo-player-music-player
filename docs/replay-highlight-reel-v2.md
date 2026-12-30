# Replay design revision — attached Highlight Reel PDF

Supersedes the visual layout, slide sequence and unlock criteria in `replay-experience.md`. Existing offline data integrity and playback restoration safeguards remain.

## Revised dashboard

- Header: Replay at left, frosted year/All Time menu at right; reset history remains behind explicit confirmation in that menu. Borderless year/Jan–Dec tabs use bold active ink and muted inactive ink.
- Hero: visible only after **15 qualifying plays AND 30 minutes** in the selected period. Under the threshold, an encouraging banner shows both counters and progress limited by the lesser milestone. “Played tracks” is interpreted as qualifying play events, not 15 unique songs; the UI says so explicitly.
- Top-track-art-derived three-swatch radial mesh, 64dp blur, retained-phase 12-second drift. Dark base #0A0A0C/light adaptive counterpart. The contrast veil is intentionally stronger than a fixed 25% because that token alone cannot guarantee text contrast on arbitrary artwork. Device contrast/visual acceptance is still required.
- Centered “Replay your year in music.” hero and white “Play Highlight Reel” CTA; 3:4 portrait artist cards with oversized white ranks and bottom scrims. Borderless 48dp ranked songs and album rows with real shared options. Mesh Top 100 banner with oversized ’year, Play/Shuffle and an expandable ranked queue directly beneath it.
- Wide dashboard: independently scrollable left hero/metrics/playlist and right artist/song/album panes under a fixed header. Mobile keeps a sticky header and one feed. Tablet reel is centered 9:16 with max width 420dp.

## Revised six-slide sequence

1. Intro: four asymmetrical album covers and “Say hi to your year in music.” with inward reveal; initial local excerpt fade is 500ms (updated by the offline hook revision).
2. Total minutes: 1.4s tabular count-up, slight end bounce and hours/days subtitle.
3. Top song: 240dp cover, oversized rank 1, title/artist/plays; cover scale and rank slide reveal.
4. Artist loyalty: portrait collage, “You stayed loyal to this artist.” and **personal share of listening time**, not a fabricated global listener percentile.
5. Album: crisp cover over blurred artwork, alternating-direction low-opacity kinetic title rows, plays.
6. Final recap: four-slice artwork banner, oversized year, 2×2 Minutes/Artist/Song/Album metadata and Neo badge.

Chrome now places the Neo Replay ’year badge at top-left, Close at top-right, Mute at bottom-left and Share at bottom-right (sharing always exports the final recap). Holding pauses ambient drift, reveal/count-up/kinetic motion, slide timer and preview audio; reduced-motion preference disables decorative movement. Tap/back/swipe/lifecycle policy is retained. Excerpts now use the offline hook heuristic described in `replay-offline-hooks.md`, not verified chorus timestamps. Slides and excerpts run up to 15 seconds, with 500ms audio envelopes.

The PNG exporter now matches the recap composition at 1080×1920 with a watermark and no controls/status bars. Bounded three-line metadata cells prevent overflow. It uses existing cached artwork, copying bitmaps before recycling. No MP4 export has been added; no remote audio, paid AI or global listener telemetry is introduced.

## Validation

Local 77 Python tooling tests pass. Updated Kotlin model/UI tests enforce both unlock milestones and hero hiding. Added a native-graphics Robolectric test for opaque 1080×1920 output and the PNG signature, registered in the required-suite manifest. Android CI for this exact revision is required; local tooling tests are not an Android compilation or device audio/gesture/contrast test.

Previous Replay baseline `2446afe` completed Android CI successfully in run `51629953442`; that success must not be used as verification of this revision.
