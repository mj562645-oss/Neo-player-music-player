# Phase 3 — measured live loudness normalization

## Decision and scope

The user selected real measured normalization, rather than relabeling the old fixed
LoudnessEnhancer lift. The saved `volume_normalization` preference is preserved.
No database schema, stored track data, source audio files or credentials change.

Normalization now runs on decoded PCM, independently for the primary player and the
crossfade preview. It can attenuate loud tracks and raise quiet tracks. Player.volume
is not used for normalization, so the existing complementary crossfade ramps and
system media volume keep their responsibilities.

## Measurement and gain

- Mono/stereo, 8–192 kHz, decoded 16-bit PCM. Media3 performs conversion to 16-bit
  before the custom processor; float output and encoded passthrough/offload are
  disabled to prevent a route silently bypassing the processor. This also applies
  while the switch is off so it can be enabled live without rebuilding the player.
  Multichannel and out-of-range sample rates pass through **without normalization**.
- Per-channel K weighting, summed channel energy, 400 ms blocks at 100 ms hops,
  -70 LUFS absolute gate, and a relative gate 10 LU below the absolute-gated mean.
  A bounded 901-bin histogram (0.1 LU bins) approximates relative gating; this is
  not a certified EBU R128 implementation.
- Running target: **-14 LUFS**, correction bounded to -24 dB / +6 dB. No lift before
  three seconds; reductions can begin after the first complete 400 ms block.
  Below-gate silence/noise does not trigger a boost. Gain is smoothed (50 ms cuts,
  2 second lifts), with an immediate **-1 dBFS sample-peak** cap using the maximum
  observed source sample peak. This is not an oversampled true-peak limiter.
- Disabled: byte-for-byte PCM passthrough. Toggling, flush/seek, and renderer stream
  discontinuities discard the old measurement/gain. The stream reset is connected
  to AudioSink.handleDiscontinuity on the playback thread, not delayed UI metadata
  callbacks. Audio-session changes reattach the existing Android EQ/bass effects
  without changing the normalization processor's ownership.
- The fixed +350 mB behavior is removed from AudioEffectsManager. LoudnessEnhancer
  is now manual boost only, bypassed while normalization is on; its saved slider
  value is retained and applies again when normalization is turned off.

## Explicit limitations

This measures the portion of a track decoded so far, not the entire file in advance.
The beginning is not guaranteed loudness matched; intros and later dynamics can
change the estimate. Seeking starts a new estimate. No loudness scan/cache or library
rescan is introduced. The target may be unattainable under the boost/peak limits.

The sample-peak cap protects only this normalization stage. Android hardware EQ,
bass boost, later speed processing, analog gain and crossfade summation can change
final loudness or peaks. Device listening/routing tests remain required. PCM decode
instead of offload has a battery cost; this phase does not claim bit-perfect high-res
output or certified loudness/true-peak conformance.

## Automated verification

- TrackLoudnessTest: 1 kHz calibration at 44.1/48/96 kHz, mono/stereo energy, loud
  cuts versus bounded quiet boosts, three-second boost warmup, silence/noise,
  absolute/relative gating, low-frequency K weighting, output convergence,
  immediate transient protection, invalid input and clean new-track state.
- NormalizationAudioProcessorTest (Robolectric): disabled byte fidelity, enabled
  stereo attenuation, switch/flush/stream resets, decoder-buffer-size invariance,
  unsupported formats, EOS/reset, sink passthrough/offload exclusion, and actual
  sink discontinuity wiring.
- Re-run existing crossfade and database migration suites, lint and APK assembly.
  Exact pushed SHA and CI results are reported in the phase handoff.

## Required real-device checks (not run here)

1. Compare quiet/loud mono/stereo MP3, AAC and FLAC files with normalization off/on;
   allow the running estimate to settle. Include silence, short tracks, quiet
   intros followed by loud transients, 44.1/48/96 kHz and high-resolution inputs.
2. Gapless next, repeat-one/all, shuffle, manual seek/skip and crossfade: no stale
   track gain, clicks, decoder errors or unintended player-volume changes.
3. Toggle during playback, resume/restore and audio-session replacement. Confirm
   manual boost is bypassed only while normalization is enabled.
4. Headphones, speaker, Bluetooth, USB/HDMI, focus loss/ducking, noisy unplug and
   sleep timers; verify no preview continues after playback is paused.
5. Check mono/stereo CPU/battery cost and confirm surround passes through normally.

## API/design references inspected

- Media3 1.5.1 DefaultRenderersFactory.buildAudioSink, DefaultAudioSink processor
  chain/conversion order, ForwardingAudioSink, BaseAudioProcessor, and
  MediaCodecAudioRenderer.onProcessedStreamChange in https://github.com/androidx/media.
- BS.1770 K-weighting bilinear design constants cross-checked with
  https://github.com/jiixyj/libebur128/blob/master/ebur128/ebur128.c.
  No native library or new dependency is added.
