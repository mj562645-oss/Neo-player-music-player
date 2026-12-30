# Neo Replay

> Visual layout, slide order and unlock rule are superseded by `replay-highlight-reel-v2.md` (15 qualifying plays AND 30 minutes). Playback/data safeguards below remain applicable.

## Scope

The Stats route now opens a new native Compose Replay dashboard. The previous Stats components and their regression suites are retained. No paid/cloud service, API key, permission or signing change is introduced. The PR has not been merged as part of this work.

- Sticky frosted Replay header; calendar Months/year/All-Time filters, including historical year selection.
- Three-artwork hero, reduced-motion-aware sheen, borderless metrics, circular artist shelf, five/ten ranked song rows with real shared song actions, two-column album grid, genre shares and a playable/shuffleable live Top 100 queue.
- Landscape/tablet master/detail columns; smaller windows/large type return to one column. Replay's requested top-period artwork ambient treatment is scoped to Replay; other browse routes still use the shared Home seed.
- Six-slide full-screen reel; six-second linear segments, left/back and right/next taps, hold to pause timer/audio, swipe down/system Back/Close dismissal. Final slide waits for sharing. Wide/tablet windows center the 9:16 frame, while phone portrait uses the available screen. Content scrolls for large text/short windows.
- Minute reveal, artist portrait/halo (existing artist image where available, album fallback otherwise), staggered song countdown, tilted album, real calendar habits, summary and user-initiated 1080×1920 PNG export. Export is freshly drawn without UI chrome, watermarked, privately cached and shared with a FileProvider read grant. Old poster files are pruned after a day on the next export. Artwork export loading reuses Coil's cache without recycling its shared bitmap.

## Data integrity

A qualifying event is at least 30 seconds, or a complete known shorter track. Negative durations and future timestamps do not qualify. Ten qualifying events unlock a period's reel. Ranking uses retained listening duration, then plays and deterministic tie-breaks; genre percentages use time. Calendar filtering/streaks use device timezone (including DST). Top songs group by title+artist to tolerate reimported identities. Unavailable/excluded/empty-URI tracks retain their historical statistics but cannot enter playable queues. Current metadata resolves playable files; deleted history is not silently erased.

The report is based only on the device's retained history (up to 5,000 events); it is not a complete server-side lifetime report. Legacy durations may be estimated. No global listener percentile or fabricated award is shown: slide 1 is a personal milestone badge. The Top 100 is a live generated queue, not a newly persisted duplicate playlist.

## Audio and lifecycle

- Reel obtains a library pause lease without changing its queue, position, shuffle, repeat or gain. Normal foreground dismissal can resume the unchanged session if it was playing. Armed sleep timers, queue/position changes, library playback commands, preview interruption or leaving the foreground prevent automatic restoration. The MediaSession's existing call-aware gate still decides whether Play is permitted.
- Two temporary local-only Media3 decks use the existing call/focus/recording monitor via a grouped player. Incoming readiness is bounded before a 300ms complementary crossfade. No stream replacement, download, preview history tracking or library checkpoint write is performed by these decks.
- Excerpts are clipped to at most 15 seconds from an estimated 30%-into-song offset (clamped for short audio). Chorus timestamps are unavailable: the UI explicitly says this is an estimated segment, not a verified chorus. Six-second slides normally move on before the entire 15-second clip finishes.
- Holding, mute, export and foreground loss pause previews. Interruptions revoke automatic preview restart/restoration; Close releases both players and focus. Foreground loss closes the reel and leaves the library paused rather than starting audio behind another app. Export failure remains visible and retryable.

## Verification

77 Python tooling tests pass locally; new Kotlin policy tests cover period boundaries, future/partial/short plays, 10-play gate, unavailable songs, time-based ranking/genre shares, calendar streaks, queue cap and excerpt bounds. Three Robolectric dashboard tests cover low-data, unlock and period controls. These require Android CI and have not been claimed as locally executed.

Device acceptance is still required for actual audio crossfades, phone/capture focus behavior, manual media-session commands during a reel, configuration changes, large-font/split-screen layouts, light/dark readability, poster sharing, long/non-Latin metadata and missing/revoked artwork/audio access. Android OEM microphone privacy limitations still apply. No guarantees are made about capturing every external no-op pause command on an already-paused library session.

### CI checkpoint

Replay revision `7288230433d8c7ff7425dbdc18c18fff8e57acf2` passed all 710 Android tests (zero failures/errors/skips), Android lint, schema verification, debug assembly and debug signature verification in run `51628150123`. A follow-up audio safety guard fails closed if the library service cannot be paused and rechecks live call/recording/focus permission before restoration; that follow-up needs its own exact-SHA CI result. No physical audio/visual acceptance is implied by these CI checks.
