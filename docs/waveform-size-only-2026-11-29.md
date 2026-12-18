# Waveform size only

The user withdrew the latest scrim request. All scrim/blur/control-layout/reading-background changes introduced after 529e5eb have been restored to that baseline, including their tests and documentation. The earlier artwork-first playback redesign is preserved. No branch history is rewritten.

The only retained feature change relative to 529e5eb is the waveform enlargement:
- Span the timestamp row with 2dp inner gutters instead of a centred 232dp envelope. The follow-up enlargement extends the whole waveform/timestamp block 12dp farther at each end into the existing player gutters; other controls retain their widths.
- Increase the scrubber slot from the initial 44dp (then 52dp) to 64dp, and the bar envelope from 6+20×peak (then 8+26×peak) to 10+34×peak dp. This leaves room for the touched/playing peak without clipping. Short landscape uses the previous 52dp slot/8+26×peak envelope to keep the volume control visible; the longer endpoints remain.
- Keep drawn endpoints and seek positions aligned. Classic retains its original line/thumb geometry, with the shared slot avoiding a layout jump when switching styles.

Updated span/drag tests and size/alignment/exact-endpoint-seek regressions, including seeking from both expanded ends and unchanged adjacent controls. Required Android manifest: 638 tests. Local CI-tool suite: 50 tests. Remote Android test/lint/APK validation must complete before claiming a verified new APK.

## Screenshot-guided contraction and live movement

The subsequent marked screenshot overrides the extended endpoints above. Remove the 12dp outward overhang and inset only the waveform/timestamp block 16dp inside the original control column. This moves each end inward by 28dp relative to the supplied screenshot, approximately matching its orange marks, without moving or resizing transport, volume, pills, artwork or the scrim. The larger 64dp height (52dp in short landscape) remains.

Replace the barely visible 8% playhead-only ripple with two smooth whole-envelope oscillations (16% + 8%, 1.4-second seamless loop) while playing. Pause settles to the static track envelope in 240ms; reduced motion disables animation. Clamp drag/animation peaks inside the canvas. This is a decorative live animation, **not** a claim of decoded/audio-reactive amplitude. Drawing alone observes the animation clock, and frames never send seek callbacks.

Two new motion policy tests plus a native pixel regression verify whole-envelope motion, safe bounds, a seamless loop, paused stability and no seeks from animation. The endpoint regression now verifies contraction, unchanged neighbouring controls and exact seek actions at both new ends. Required Android manifest: 641 tests. Exact-SHA Android results must be checked before delivering a verified APK.

## Static waveform preference (latest instruction)

The user explicitly withdrew live waveform animation. Bar heights now depend only on the track's deterministic envelope and compact/regular layout, not playback time, playing state or a touched-bar pulse. The live animation helper, infinite transition and strength animator are removed. Existing 16dp inset, enlarged 64dp (compact 52dp) canvas and timestamp alignment remain. Progress colour, timestamps and seek gestures still update normally. A native-rendered regression checks pixel stability while playing and paused, plus progress-colour changes. This preference is also recorded in AGENTS.md. Audio-focus/Next changes from 77287ed are retained; the combined required Android manifest remains 658 tests.
