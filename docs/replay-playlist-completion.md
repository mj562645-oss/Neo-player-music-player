# Nine-card Replay and playlist song picker

## UI entry points

- **Playlists → New Playlist** (including the wide/tablet shortcut): opens a full-screen song picker. Enter a name, search by title/artist/album, select rows or Select shown, then Create. Search does not clear selection. Selected songs retain selection order. Back cancels without creating a playlist. Creating from a song's menu preselects that song. Smart mood/vibe generation remains a separate action.
- **Stats → Highlight Reel**: nine-card vertical story after the existing listening milestones. Dashboard period dropdown remains Month / Year / All Time; tap ranked receipt items for exact retained stats. Top Songs includes a Save to Playlists snapshot shortcut.

## Replay flow

1. Year/all-time intro, leading album and first track.
2. Minutes, unique songs/artists, peak hour and static hourly listening graph.
3. Top-five genre pills selecting available local hook previews.
4. Swipeable five-track perspective cover deck with preview crossfades.
5. Artist trading cards with individual image sharing, tap-to-preview and cumulative monthly line race.
6. Sound Status and dominant five-year release-era badge; no demographic age claims.
7. Locally rendered seamless 360° mood panorama, rotation-vector/touch panning, accessible pan buttons, and angle-anchored plaques. Sensor listeners unregister on pause/disposal/scene change/effect reduction. The texture is procedural and offline, not a downloaded photographic environment or a physically based spherical renderer.
8. Retained multi-year artist/genre/minutes timeline with honest insufficient-history state.
9. Light/noir top-five artist/song summary with leading album and composable image capture.

Image sharing records only the card's graphics layer at 1080px width and reads it with `GraphicsLayer.toImageBitmap()`, writes a cache PNG and shares a FileProvider URI. It does not capture playback controls or system bars. The composition is image/video-ready design; no video encoder was added.

The two existing preview decks retain their call/focus/ducking, cancellation, same-track continuity and main-session restoration guards. A pass-through 16-bit PCM processor measures actual preview RMS without microphone permission; only playing-deck gains contribute to the plaque envelope. No synthetic audio pulse is substituted. Reduced effects disables sensor and envelope animation. API 33 adds a real progressive multi-sample blur/refraction of the **Replay mesh input**; it does not refract arbitrary foreground UI. API 31–32 retain uniform hardware mesh blur, while API 29–30 use static feathered/translucent rendering. Panorama resolution is tier-bounded.

Playlist-page origin now travels in occurrence metadata, survives exact queue restoration, is captured in measured sessions and reaches PlayEvent snapshots. Manually enqueued songs do not inherit playlist-page provenance. A new occurrence of the same song splits the measured session. No playlist membership inference is used. The ledger continues to model LOCAL/YOUTUBE, but the existing measured playback writer is for local tracks; no new YouTube or protected-media backend was added.

Dashboard ranking work runs on Dispatchers.Default. Summary/dashboard/receipt ranks share the eligibility-aware analytics engine, including album and playlist thresholds. Saved playlists are user-owned snapshots, not silent replacements of same-title lists.

## Main files added in this completion pass

- `ui/screens/CreatePlaylistScreen.kt`: searchable, selectable, restorable manual creation flow.
- `ui/screens/ReplayExperienceCards.kt`: nine-card story content, cover deck, genres, artist race, timeline and summary.
- `ui/screens/ReplaySpatialScene.kt`: tier-sized procedural panorama, gyro/touch, lifecycle and angle-anchored plaques.
- `ui/screens/ReplayShareableCard.kt`: bounded high-resolution composable capture and Android sharing.
- `ui/theme/ReplayGlassEffect.kt`: guarded API 33 mesh shader.
- `playback/ReplayAmplitude.kt`: transparent preview PCM measurement and bounded deck-owned player factory.
- `ui/stats/ReplayPresentation.kt`: background presentation with canonical ranks.
- Tests: `CreatePlaylistScreenTest`, `ReplayExperienceTest`.

## Existing files extended

`MainAppShell`, `LibraryViewModel`, `PlayerViewModel`, `ReplayScreen`, `ReplayReel`, `ReplayAmbient`, `ReplayStoryboard`, `PlaybackController`, `PlaybackService`, `CrossfadeStoryAudioController`, `ListeningTracker`, `QueuePresentation`, `QueueOwnershipStore`, `Entities`, `NeoPlayerDatabase`, `NeoIntelligenceRepository`, and the test-suite manifest.

## Verification

Local CI-tool/SQLite suite: **84 passing**. Exact-source Actions run [52321887148](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52321887148) at `4bb50cff0090fe5c47a63d0db1f5b4a5a9099381` passed **831 Kotlin/Robolectric tests (0 failures/errors/skips)**, native visual smoke tests, lint, the compiler-generated Room v8 schema checkpoint, debug assembly, production-signed APK/AAB assembly and independent R8 verification. The final summary-share follow-up keeps sharing available after the story timer ends and guards duplicate capture clicks; its native smoke assertion explicitly checks this paused/finished state. No new release has been published.

Device-only acceptance remains: perceptual blur/refraction, scene framing/gyro calibration, frame rate/battery on API 29/30, actual preview audibility/codec loops, share-image appearance, tablet/landscape/large-font layouts and end-to-end audio-focus interruptions. Do not treat source implementation or emulator tests as device performance evidence. Verification APKs are not a promised update channel; use the existing permanent identity and monotonic version gate for any later publication.
