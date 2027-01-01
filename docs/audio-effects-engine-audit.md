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
