# Waveform size only

The user withdrew the latest scrim request. All scrim/blur/control-layout/reading-background changes introduced after 529e5eb have been restored to that baseline, including their tests and documentation. The earlier artwork-first playback redesign is preserved. No branch history is rewritten.

The only retained feature change relative to 529e5eb is the waveform enlargement:
- Span the timestamp row with 2dp inner gutters instead of a centred 232dp envelope. The follow-up enlargement extends the whole waveform/timestamp block 12dp farther at each end into the existing player gutters; other controls retain their widths.
- Increase the scrubber slot from the initial 44dp (then 52dp) to 64dp, and the bar envelope from 6+20×peak (then 8+26×peak) to 10+34×peak dp. This leaves room for the touched/playing peak without clipping. Short landscape uses the previous 52dp slot/8+26×peak envelope to keep the volume control visible; the longer endpoints remain.
- Keep drawn endpoints and seek positions aligned. Classic retains its original line/thumb geometry, with the shared slot avoiding a layout jump when switching styles.

Updated span/drag tests and size/alignment/exact-endpoint-seek regressions, including seeking from both expanded ends and unchanged adjacent controls. Required Android manifest: 638 tests. Local CI-tool suite: 50 tests. Remote Android test/lint/APK validation must complete before claiming a verified new APK.
