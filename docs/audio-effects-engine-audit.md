# Audio effects engine audit and repair

## Pre-change trace / inspected files
- `EqualizerSheet.kt`: existing glass UI sends band/master/bass/gain callbacks; draws an optimistic fixed ten-band curve and never reads native hardware status.
- `PlayerViewModel.kt`: caches EQ state and throttles DataStore saves; no immediate service command or applied-engine acknowledgement. Bass strength does not change the EQ master switch.
- `PreferencesRepository.kt`: EQ master, ten legacy bands, preset, bass and gain persisted; no independent bass enable or native-frequency curve.
- `PlaybackService.kt`: primary and crossfade-incoming ExoPlayers have separate AudioEffectsManagers; session analytics listener attaches each; preferences collector applies settings. Destroy releases handles. No same-session recovery or route/control-loss acknowledgement.
- `AudioEffectsManager.kt`: real Android Equalizer/BassBoost/LoudnessEnhancer, not fake DSP. Bass enabled is gated by the EQ master; zero/invalid sessions are ignored; session ID is recorded before construction succeeds, preventing same-ID retries. Bass/loudness construction failures are silently discarded. Native status/readback and control ownership are absent.
- `EqBands.kt`, `EqPreset.kt`: fixed ten-band legacy graphic curve, log-frequency sampling to hardware; fixed UI gain range. Device band count itself is queried, but individual native controls are not exposed.
- `NormalizationAudioProcessor.kt`: forces decoded 16-bit PCM (offload/passthrough disabled), normalization is an independent processor; not a hardware EQ bypass. Inspecting this rules out assuming encoded offload as the observed failure.
- `PlaybackController.kt`, `NeoPlayerApplication.kt`, manifest: Media3 service/controller, shared single-process AppContainer, MODIFY_AUDIO_SETTINGS permission present. No separate service process.
- `StageAudioEffectController.kt`, `CrossfadeStoryAudioController.kt`: Stage is restricted to private recap decks, not the main music session; do not attach competing Stage effects to library playback.

## Confirmed defects vs device hypotheses
Confirmed: Bass Boost is a no-op whenever EQ master is off; failed attachment poisons same-session retry; invalid-session events retain obsolete effects; no applied-state/control/capability reporting; native frequency/range UI cannot reflect the device; failures can remain invisible.

Not proven remotely: the exact vendor/runtime cause of every reported inaudible EQ change. The original service path is wired, so it would be misleading to claim it never attached at all. Native effect readback/control/error evidence and physical device frequency-response testing are required to distinguish vendor bypass, lost control, unsupported implementation and acoustic limitations.

This report will be extended with implemented repairs, automated evidence and remaining physical-device acceptance. A compile or fake effect backend alone is not proof of audible Android DSP output.

## Implemented repair (current working branch)

### Control path and ownership
`EqualizerSheet → PlayerViewModel → AppContainer.audioEffects (AudioEffectsController) → PlaybackService → AudioEffectsManager → native effect on each decoder's current session`.

- Immediate in-process commands no longer wait for the throttled DataStore round trip. The bridge rejects stale persistence echoes while a newer gesture is pending. DataStore remains the durable source for cold starts; pending settings survive service recreation in-process.
- Each decoder retains exactly one manager. Invalid/zero session IDs release obsolete handles. New sessions release old effects before recreation. Missing effects retry on the same session, bounded to three automatic attempts with a five-second backoff; explicit retry, decoder-ready, and audio-device changes provide further recovery opportunities. Healthy-session polling does not rewrite native parameters.
- Native constructor, parameter, control-ownership, readback and release errors are logged and exposed. Individual effect failure does not fail playback or discard other supported effects. Lost-control callbacks reapply desired settings when control returns. No session-zero/global effect is created.
- Foreground service destruction unbinds the bridge, unregisters the device callback and releases effects. Crossfade uses its own session and independently releases its manager; Stage remains separate.

### Capabilities and controls
- The existing Liquid Glass sheet is retained. When attached, its faders use **all reported native centres and the native millibel range**, not a fixed count. Readback supplies displayed levels and actual EQ/Bass enable state. Without a session the sheet explicitly asks for playback; persisted intent is not represented as active DSP.
- Legacy ten-band presets remain compatible through log-frequency interpolation. Native edits persist source frequencies and levels, allowing interpolation onto a different device. Named user EQ curves can be saved/replaced by name and selected from the existing preset menu. Reset selects the flat curve without erasing saved presets.
- Bass Boost uses native `BassBoost`, has independent persisted enable intent, and applies strength immediately where adjustable. Fixed-strength devices retain on/off support and are labelled; unsupported devices expose an error and disable the on/off control. A native rounded-strength readback is retained in engine state. The strength slider is a requested value, not a measured acoustic boost.
- Negative Gain now applies real PCM attenuation in the existing normalization processor, with a 15 ms smoothing time constant. It remains active with normalization enabled. Positive Gain retains native LoudnessEnhancer and is suppressed during normalization to avoid competing loudness boosts. Preamp availability is limited to the existing decoded 16-bit mono/stereo 8–192 kHz path and reported separately.
- Enabled, acknowledged EQ boosts receive conservative pre-effect attenuation equal to their maximum positive band gain; native bass adds a conservative 6 dB allowance. Unsupported/disabled effects do not cause this attenuation. Vendor filters may have larger peaks: this is **not a clipping-proof limiter** and BassBoost strength has no standardized dB mapping. Positive Loudness gain can still raise final peaks.

### Files modified
- `playback/AudioEffectsManager.kt`: settings/status models, injectable native ports, Android adapters, native control/readback, session ownership/retry/release.
- `playback/AudioEffectsController.kt`: new UI/service bridge, curve transfer, headroom helper, named-preset serialization.
- `playback/PlaybackService.kt`: live command binding, primary/incoming application, active-session recovery, route callbacks and status publication.
- `playback/NormalizationAudioProcessor.kt`: actual smoothed PCM preamp attenuation, capability reporting; existing normalization preserved.
- `NeoPlayerApplication.kt`: single-process shared bridge in AppContainer.
- `data/local/PreferencesRepository.kt`: independent bass enable, native curve and saved-preset persistence; legacy bass-strength migration.
- `ui/viewmodel/PlayerViewModel.kt`: immediate commands, native curve edits, preset persistence, save errors.
- `ui/screens/EqualizerSheet.kt`, `MainAppShell.kt`: status subscription, device-band/range controls, independent bass toggle, preset save menu and capability text. Existing visual structure retained.
- `playback/AudioEffectsManagerTest.kt` (test source): fake-native ownership, routing, retry, failure/control recovery and live-command tests. These **do not simulate audible DSP**.
- `playback/NormalizationAudioProcessorTest.kt` (test source): actual processed PCM tone energy check for −6 dB preamp in addition to existing normalization tests.
- `ci/required-test-suites.json`: registers the new suite and increased PCM-suite minimum; verification is not weakened.

## Verification and remaining acceptance
Local Python CI-tool checks: **84 passed** after updating the mandatory suite manifest. `git diff --check` passed. Initial validation of `a8ffb6f` stopped at the mandatory suite-manifest check, before Kotlin compilation; the manifest was corrected, not bypassed. Earlier `115f7a1` run was superseded/cancelled. Final code revision **`eb565626e25d6ccb1a95613c6c6ca074cab3051e`** passed workflow **[53137152738](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/53137152738)**: **938 tests, 0 failures, 0 errors, 0 skipped**, Android lint, Room schema verification, debug APK/permission/signature checks, independent R8 verification, and the production-signed/minified release APK & AAB build. Publication was disabled/skipped. This includes the repository-restoration regression and durable save-error feedback. Earlier revision `89a8e79` also passed 937 tests/lint/debug checks; it is superseded. A subsequent documentation-only commit records these results without changing tested code.

Automated regression cases added: independent bass while EQ is off; all native bands/clamping; duplicate-free healthy sessions; invalid-session release; same-session failure recovery/backoff; control loss/recovery; session recreation/release preserving settings; stale persistence echo protection; log-frequency interpolation/headroom; named-preset serialization; native curve/bass/negative-gain repository restoration; actual PCM preamp tone attenuation. They validate control semantics and PCM preamp output, **not the vendor native EQ/Bass frequency response**.

### Required physical-device matrix — NOT YET RUN
Run on Android 10/API29 and a recent Android release, with at least two vendor effect implementations. Exercise speaker, wired output where present, Bluetooth A2DP, and route reconnection. Include an unsupported/fixed-strength implementation when available.

1. Play a local broadband/pink-noise file or calibrated swept sine at a safe level. Record an unprocessed baseline through a suitable loopback/measurement interface, then enable a strong single native EQ band while leaving the playback volume and input unchanged. Confirm a localized spectral change near the displayed centre, compare boost/cut and flat reset. Compensate for documented automatic headroom when comparing spectral shape.
2. Turn EQ **off**, enable Bass Boost, compare zero/medium/maximum strength and disabled. Adjustable implementations must show increased low-frequency energy relative to the baseline; fixed-strength implementations are evaluated as on/off only. Phone speakers may not reproduce very low bass. Bluetooth or OS postprocessing can change the result.
3. Switch tracks, seek, perform a crossfade, switch output routes and disconnect/reconnect Bluetooth. Check the session/status/errors and verify audible processing continues on the new decoder/session without duplicate effect ownership or playback disruption.
4. Recreate the service, restart the app without clearing data, and verify EQ/native curve/bass enable/strength/gain and saved preset restoration. Confirm an older preference echo cannot undo an in-progress slider gesture.
5. Exercise unavailable effects and a competing system equalizer. Verify truthful unavailable/control-loss feedback, functional retry, and continued music playback. Repeat master EQ and independent bass toggles.
6. Verify normalization remains functional, positive manual gain is suppressed during normalization, negative preamp works, channel balance remains intact, and high-boost material does not audibly clip. Reduce boost if vendor filtering exceeds conservative headroom.

**Acceptance remains open:** this environment has no physical Android audio output or measurement interface. A passing build/readback/fake-native test cannot establish that a vendor routes EQ/Bass into audible output. No acoustic response numbers, Android10/vendor compatibility certification, or production-audible completion are claimed. Nothing from this repair is published as a release without further authorization and validation.
