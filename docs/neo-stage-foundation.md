# Neo Stage foundation — opt-in components

## Location / ownership

`ui/stage/` contains an isolated first vertical slice. It is **not wired into Now Playing or the released Replay**, does not replace existing effects, and changes no minimum SDK or permissions.

- `LiquidGlassContainer.kt`: explicit `AdaptiveElementBackdrop` bitmap/crop plus revision; bounded working-copy CPU box blur below API 31, RenderEffect uniform blur on API 31–32, existing guarded mesh AGSL refraction on API 33+. Only the backdrop image is filtered. A composition-local nesting budget prevents optical processing beyond depth two. Clarity is passed from a single screen-owned float. Missing tilt uses a stationary rim.
- `rememberGyroSpecularTilt`: screen-scoped, lifecycle-RESUMED gravity sensor smoothing, releases listener on pause/disposal. This initial specular source measures gravity tilt, **not yaw**; Stage panoramic rotation should continue to use the existing rotation-vector/display-remap owner. Pass the same tilt state to every plaque rather than creating multiple listeners.
- `NeoStagePreset.kt`: seven sealed room definitions and local genre suggestions; no cloud classification.
- `StageAudioEffectController.kt`: dedicated preview-session EQ/BassBoost plus auxiliary PresetReverb. Main-looper ownership; ~600ms interpolation with wet-send fade around discrete reverb algorithm changes. Session changes rebuild effects; close releases them. Stage Lock blocks automatic suggestions but not explicit choices. Unsupported vendor effects degrade to dry playback. This is DSP parameter/wet-send crossfading, **not dual-room convolution or spatial virtualization**.
- `EditorialReplayPoster.kt`: poster/front and accessible button-flipped liner-note back; monochrome intensity contours, month scrub callbacks, haptic detents, injected measured-energy drawing and lifecycle preview cleanup. Unknown credits stay unavailable. `EditorialPreviewHook` must be implemented by the existing focus-aware 15-second preview owner; it must enforce duration and stop on audio-focus/call interruptions. No invented BPM, beat timer or synthetic audio envelope.

Open `NeoStageFoundationPreview` in Android Studio for a silent, reduced-effects Compose visual harness with explicitly synthetic sample totals; it is not a listening-history report.

## Host contract

Place the poster in bounded height (`Modifier.fillMaxSize()` is appropriate). Supply measured monthly values in chronological order, a correctly cropped immutable backdrop and actual ledger-derived notes. Bitmap ownership remains with the host; never recycle or mutate a supplied bitmap while composed. Increment `revision` for new image content. Stabilize/debounce artwork/video snapshots outside composition; this implementation does not capture live video frames or poll pixels per frame.

Create StageAudioEffectController only on Main for a **dedicated ExoPlayer not owned by AudioEffectsManager**. Call `close()` on lifecycle exit/disposal, before releasing that player. It neither starts playback nor claims audio focus. Integrating it with the primary player requires extending the existing single DSP owner rather than attaching duplicate equalizers. Do not attach both owners to one audio session.

## Capability limits / acceptance still required

This is an opt-in foundation and integrated Replay path. Initial Android compilation, 834 tests, lint and schema checks passed remotely; final exact-source verification is recorded below. No Java/Android SDK is installed locally. No release requested or published for these components. Previous production release evidence does not cover them; device performance remains unverified.

Contrast is deliberately conservative: opaque-enough white/black backing with matching black/white ink guarantees nominal AA floors for text; it is not yet continuously smoothed hue-aware contrast adaptation. Low-API blur runs on a worker only when backdrop/clarity changes; shader grain/dispersion and global sibling-layer scheduling remain pending. Composition depth bounds nested layers, not total sibling surfaces. API 33 uses the existing mesh effect, not arbitrary window backdrop refraction.

Still needed: Stage lock persistence, cover/disc and genre monolith interactions, sensor display remapping for specular tilt, truthful ledger-to-poster mapping, continuous beat/onset extraction, additional focus/gesture device acceptance, smooth contrast/hue transitions, full-room effects handoff, API 29/31/33 device and shader tests, accessible month selector for dense 12-month layouts, very large fonts, screenshot tests and frame/battery measurements. No fixed 60–120fps claim. No Visualizer permission or waveform animation added.

Original generated room images remain under `design/listening-place/`; lightweight cropped WebP derivatives are packaged in `drawable-nodpi` for the two illustrated Stage rooms. They are not asserted seamless panoramas.

## Replay integration (Now Playing unchanged)

Entry: **Stats → Highlight Reel → Editorial gallery → Neo Stage**. Back to story and Back to poster preserve the existing reel instead of starting a new player. The period is inherited from the Replay dashboard selector (close the reel to change it).

`ReplayEditorialGallery` loads the report's leading artwork with Coil, uses qualified `analytics.events` for chronological monthly intensity and first retained play date, and maps month selections only to available ranked local tracks. Actual year-month labels are used, including multi-year reports. Unknown session/BPM/repeat facts remain unavailable. A month audition stops after 15 seconds, scrub release, backgrounding or disposal. The existing focus-aware dual-deck controller still handles local hook detection, mute, calls and library-session restoration. The injected visual energy is measured PCM amplitude, **not beat/onset detection**.

Neo Stage room selection applies the seven presets to those same two dedicated Replay decks through opt-in DSP owners; owners are released on backgrounding, leaving Stage/gallery, or deck disposal. Main playback's AudioEffectsManager is untouched. Auto-suggest uses the dominant report genre; choosing a room locks automatic suggestions until toggled off. Lock is session-local, not persisted. Rooms currently reuse the existing lightweight procedural panorama: labels and DSP differ but there are **not seven new photographic room environments**. Two selected illustrations are now packaged as ~150 KB total WebP textures: the Rain Penthouse balcony and a concrete-room visual for Garage Loft. Other rooms retain procedural environments. They are cylindrical illustrations, not seamless spherical captures.

The Now Playing composable, layout, controls, artwork treatment, lyrics and static waveform were not edited. No new Now Playing button or motion was added. The initial source integration compiles and passes remote Android tests; latest exact-source verification is tracked below. Device performance is unverified; the 84 Python CI-tool checks alone do not validate Kotlin compilation. The workspace contains a pre-existing broad package migration relative to its Git base; it was preserved rather than staged or reset.


## Verification follow-up

Run 52625175736 at eff2380 compiled the foundation/integration and passed **834 tests**, lint and the Room schema checkpoint. Four editorial/Stage smoke/preset tests are now registered (835-test target), including room selection/lock, local preview callback, poster return and DSP-detach callback. The final stop-state + image-texture follow-up is being rechecked at its own exact SHA. Now Playing and waveform sources remain byte-identical to 78c1c30. No release publication is enabled.

Initial R8 run encountered Maven HTTP 429 dependency rate limiting; its signed build was superseded by the next exact-source run. This is not a passing release-build result. Final verification retains all build/signature/R8 gates without bypasses. Poster energy sampling is lifecycle-RESUMED only and uses real PCM amplitude; reduced effects disables it. Stage controls scroll on short screens.


### Final Android evidence

Exact code SHA `90b6609b44a369a3a7425665b1e85ce0e4fbe6e7`: [Actions 52627806246](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52627806246) **SUCCESS**. All **835 tests** passed, including four editorial/Stage tests; Android lint, Room schema checkpoint, debug APK/signature boundary, independent R8 verification, and production-signed release APK/AAB assembly passed. Publication jobs were disabled/skipped. This supersedes the intermediate fixture compile failure and dependency-rate-limit result; no gates were weakened.

Local CI-tool suite: **84 passing**. Diff against released `78c1c30` confirms no changes to NowPlayingScreen, NowPlayingLyricsViewport, LyricsSheet or WaveformScrubber. Physical-device audio effect support, acoustic quality, focus interruptions, panorama framing/seams, large-text layouts and frame/battery performance still need acceptance. Production remains v1.0.1000457 until separately authorized for publication.
