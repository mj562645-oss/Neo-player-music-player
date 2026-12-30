# Neo Replay — expanded acceptance plan

This is the expanded implementation specification supplied by the user, not a completion claim. See `neo-replay-implementation-status.md` for verified work and build blockers. The synced-lyrics wipe/glow request remains a separate, concurrent feature; these Replay requirements do not replace it.

## Product and visual constraints

- Entirely on-device listening analytics using the existing AppContainer/MVVM/Room/Media3 architecture.
- Refined Liquid Glass in both light and noir themes; geometric tight-tracked typography, artwork Palette mesh from the #1 album, 0.5dp specular inner borders and non-bouncy low-stiffness springs. No loud neon/cartoon treatment.
- API 29–30 Standard: 82–88% translucent surfaces, static preblurred artwork, lightweight panorama texture and specular border.
- API 31–32 Enhanced: uniform RenderEffect blur, frosted tint, crisp inner border and gyro/touch panorama.
- API 33+ Liquid Glass: progressive blur/refraction via AGSL/Haze, full-resolution panorama and audio-reactive plaques.
- Quiet pre-33 intro notice plus Appearance → Visual Quality and persisted Reduce Effects. A capability enum alone does not satisfy the shader/rendering criteria.
- Performance target is 60fps on Android 10–11, to be measured on devices, not inferred from API compatibility.

## Data acceptance

- Immutable PlayEvent metadata snapshots: id, trackId, title, artist, album, genre, nullable releaseYear/playlistId, LOCAL/YOUTUBE source, timestamp, durationPlayedMs.
- Credit measured playback only at ≥30 seconds OR ≥50% of known track duration. Seeking, buffering, pauses and preview decks must not fabricate listening.
- Monthly (selectable month/year), Yearly (selectable year), All Time (all retained Neo history; never claim recovery of previously missing events).
- Exact minutes, distinct tracks/artists/albums/playlists, first track in selected year, top 20 tracks/artists/albums/genres/playlists. Album ≥70% known album tracks or ≥15 plays. Playlist ≥5 actual playlist-page plays; propagate source through queues/sessions, never infer from current membership.
- Tap any top item for a Listening Receipt: exact counts/time and month-by-month breakdown.
- Peak hour, busiest day/month; dominant five-year release span only if metadata exists. Listening Age is a taste heuristic, not a demographic assertion.
- Explainable Sound Status (Loyalist/Explorer/Night Wanderer etc.), genre-energy/time-based mood environment, year-over-year minutes/artists/genre taste shifts.

## Dashboard and nine-card story flow

Dashboard and Highlight Reel are two seamless modes. Dashboard includes Month/Year/All Time control, receipt drawer and a **Top Songs of [Year/All Time]** playlist shortcut; Monthly names should include month/year.

1. **Intro** — “Your Year in Neo” / “Your All-Time Neo”, #1 album mesh, Intro Track spotlight, pre-33 visual-quality pill.
2. **Minutes, Milestones & Rhythm** — minutes, unique artists/tracks, peak hour, minimal glowing wave graph. Respect the app's static playback-waveform requirement: a decorative data chart is not permission to animate playback bar heights.
3. **Top 5 Genres** — interactive frosted pills; tapping selects a representative available local preview.
4. **Top 5 Tracks** — 3D Wallet-like cover-flow deck; gesture-driven scale/rotation/depth, audio crossfades and no accidental preview logging.
5. **Artists** — minimalist shareable artist trading cards and month-by-month artist line race.
6. **Sound Status & Listening Age** — refined badge, metadata caveats, prior-year comparison when available.
7. **360° Listening Place** — spherical environment, rotation-vector sensor plus touch-drag/parallax. Plaques at -45°, 0°, +45° for Top Song / Total Minutes / Top Artist; subtle real audio-amplitude glow. Do not substitute time-driven pulsing for measured amplitude.
8. **Time Machine** — multi-year timeline of #1 artists/genres and listening evolution; honest empty state when insufficient retained years exist.
9. **Summary** — high-resolution symmetrical noir/light poster, Top 5 Artists, Top 5 Songs, minutes, #1 album. Render composable with GraphicsLayer.toImageBitmap and share via FileProvider URI/Android chooser. “Video-ready” does not imply video encoding is implemented.

Story mode uses VerticalPager, damped spring snapping, TextHandleMove haptics, 15-second local chorus/hook excerpts, hold/mute/close and safe main-session restoration. Preserve existing rapid-swipe and same-track continuity guarantees.

## Lifecycle / release gates

- Sensor listeners: only while scene visible and lifecycle RESUMED; unregister on disposal, background, effect reduction and track/scene replacement. Handle unavailable sensors with touch-only mode.
- Preview players: at most two owned decks; release on close, cancellation and disposal; retain audio focus/call/recording safeguards and never restart an explicitly paused main player.
- Sampling/animation flows: lifecycle-aware, cancelled when hidden; no app-wide 60Hz playback-state churn.
- Share export: bounded bitmap allocation, IO off main where safe, cancellation/error handling, accessible share controls and no broad storage permissions.
- Validate Android 29/30, 31/32, 33+, light/dark, tablet/phone/landscape/large fonts, rapid swipes, seek/pause/buffering/track changes, sensor absence, reset during playback, and battery savings.
- Build/KSP v8 schema export, migration validation, full tests, lint, release signing/identity checks before publishing any APK. Historical released-build test results do not validate new edits.

## Delivery notes

Neo Replay currently opens through the app's existing **Stats** destination (NeoRoute.StatsRoute); document any final label change explicitly. Supply a concise created/modified-file summary, UI launch instructions and remaining verification limitations at delivery. Do not label unfinished renderer/playlist/provenance work complete.
