# Shared Home background across browse screens

## Request
Use the screenshot's Home artwork-tinted background throughout the app, except Now Playing. Lyrics is part of that playback exception. Keep the waveform static.

## Implementation
- The shell continues to own the Home ambient canvas and glass backdrop recording. `LocalBrowseArtwork` supplies its existing visual seed (current track, then heavy rotation/recent/library fallback); navigation no longer changes that seed.
- Settings, Library overview, Radar and Stats no longer cover that canvas with opaque screen-sized fills. Library and Radar no longer paint flat-colour edge strips over it.
- Album, artist and playlist collection detail retains its hero artwork but inherits the shell's foreground palette rather than creating an independent artwork theme. The hero image fades to transparency, exposing the actual Home background instead of painting a solid approximation of it. Play glyph polarity follows the browse theme.
- Profile banners use the same transparent image fade; profile copy follows browse appearance rather than avatar brightness. Onboarding/setup outside the shell receives the same ambient fallback (no library artwork exists yet).
- Queue, equalizer, metadata, repair, profile editor and artist-release sheets use `BrowseBottomSheet`, redrawing the same Home seed in their separate modal windows instead of drawing flat surfaces or a queue-local mesh. Cards, dialogs, menus, artwork, cropping masks and protective hero scrims remain intentional local surfaces.
- NowPlayingScreen, LyricsSheet, their artwork shading, control scrim and waveform implementation are unchanged. Existing light/dark and background-personalization choices still apply consistently to browsing.

## Validation
- Added five Robolectric tests: native-canvas hero fade isolation, transparent collection canvas plus inherited text colour, transparent Library overview canvas, browse canvas isolation from playback-local colours, modal seed/foreground inheritance.
- Updated two existing Stats checks for the new shared-background requirement rather than the superseded private Stats aura.
- First exact-SHA run (`bb96fe7`, Actions 50154229230): compiled; 663 tests, one new native-canvas fade-isolation failure. An explicit canvas saveLayer now isolates DstIn so it cannot erase the backdrop in software capture. All other 662 tests passed, including existing playback, lyrics, waveform and audio-focus suites.
- Local CI-tool tests: 50 passed. Android SDK/JDK are unavailable locally; final Android tests, lint, APK packaging/signature and R8 verification run in exact-SHA GitHub Actions. No physical-device visual/performance QA was performed here.
