# Playback UI requirement

Keep the waveform **static** during playback, per the user's explicit preference. Do not add live, breathing, pulsing, bouncing or time-driven bar-height animation unless the user explicitly requests it again. Preserve its current contracted endpoints and enlarged size. Normal elapsed/remaining timestamps, played-colour progress and drag/tap seeking must continue to work.

# Browse background requirement

Use Home's shared artwork-tinted ambient background on non-playback screens. Keep browse roots transparent and inherit the shell foreground palette; collection hero artwork may fade to transparency, not an opaque replacement canvas. Modal browse sheets use the shared Home artwork seed. Now Playing and Lyrics retain their separate artwork-first playback styling.
