# Waveform size only

The user withdrew the latest scrim request. All scrim/blur/control-layout/reading-background changes introduced after 529e5eb have been restored to that baseline, including their tests and documentation. The earlier artwork-first playback redesign is preserved. No branch history is rewritten.

The only retained feature change relative to 529e5eb is the waveform enlargement:
- Span the timestamp row with 2dp gutters instead of a centred 232dp envelope.
- Increase the scrubber slot from 44dp to 52dp, and the bar envelope from 6+20×peak to 8+26×peak dp.
- Keep drawn endpoints and seek positions aligned. Classic retains its original line/thumb geometry, with the shared slot avoiding a layout jump when switching styles.

Updated span/drag tests and one new size/alignment/exact-endpoint-seek regression. Required Android manifest: 637 tests. Local CI-tool suite: 50 tests. Remote Android test/lint/APK validation must complete before claiming a verified new APK.
