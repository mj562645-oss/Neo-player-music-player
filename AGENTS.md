# Playback UI requirement

Keep the waveform **static** during playback, per the user's explicit preference. Do not add live, breathing, pulsing, bouncing or time-driven bar-height animation unless the user explicitly requests it again. Preserve its current contracted endpoints and enlarged size. Normal elapsed/remaining timestamps, played-colour progress and drag/tap seeking must continue to work.

# Browse background requirement

Use Home's shared artwork-tinted ambient background on non-playback screens. Keep browse roots transparent and inherit the shell foreground palette; collection hero artwork may fade to transparency, not an opaque replacement canvas. Modal browse sheets use the shared Home artwork seed. Dark Now Playing and dark Lyrics retain their artwork-first reference styling. Light Now Playing and light Lyrics must be a light counterpart of that same composition (same layout, crisp artwork crop, gradient anchors and translucent glass), not a separate flat/80px-blurred frosted design. Preserve the artwork-adaptive dark foreground ink and composited AA contrast floors. See docs/light-playback-counterpart-2026-11-29.md.
