# Neo Replay — editorial dashboard and story refactor

Standing direction is recorded in `AGENTS.md`. This borrows editorial principles, not Apple assets, trademarks, system fonts or an exact replica. Neo retains its Chameleon artwork tint, Liquid Glass controls and Coral Red **#FA2D48** accent. Now Playing is unchanged.

## Dashboard

- Opaque canvas under a preblurred-art sticky-header scrim prevents underlying rows from bleeding through text. Large Replay title, right-aligned year/All Time glass selector, horizontal selected-month row. Dashboard/Highlight Reel switch pills removed; the hero launches the reel, with a small-data Explore action retained.
- Warm coral-to-magenta hero with contrast scrim. Tall ranked artist cards remain prominent; songs/albums and listening signature/receipts are borderless. Individual palette chips and controls keep restrained glass.
- Listening rhythm is a borderless coral cubic Bezier curve with ambient radial glow and layered strokes. Touch/tap scrubbing updates a bounded text tooltip and marker; TalkBack exposes the series, selected value and adjustable progress. RTL mirrors point locations and touch coordinates. No live blur or invented values. Month shows daily measurements; year/All Time show calendar-month aggregates. All Time combines retained years, as the existing story does.
- Counts use the same `replayCounts` helper as the story: analytic unique totals, not a truncated ranked list. `replayLabel` sanitizes presentation markup, controls, URLs, whitespace and audio extensions without modifying stored metadata, grouping keys, media IDs or receipt provenance.
- Playlist section retains real play/shuffle/save actions with an edge-to-edge, borderless banner within its safe content pane and oversized cropped year lettering. It does not bleed across a fold/hinge or unsafe system inset.

## Story

- Identifiable full-screen photo replaced by a per-slide procedural dominant-color mesh, cached as a small CPU box-blurred snapshot at approximately **70dp** radius. API29 supported; no per-frame GPU blur, foreground blur or live optical refraction. Existing artwork decode/palette caching is reused; controls sample the resulting mesh.
- Existing track-ID soundtrack controller and horizontal Pager are retained. Bottom Previous/Next buttons removed; taps/swipes and TalkBack custom actions navigate. Centered Share pill opens the finale and requests the existing capture/share path once it has drawn. Save to gallery remains on the finale.
- Intro uses a transform-only filmstrip of real ranked artwork (gradient fallback), with decorative stacked period typography; Remove Animations stops its drift.
- Total minutes have explicit line height; the listening sentence has inline cover badges. Album shelf has a scrollable trailing gutter and a large decorative rank behind the cover; decorative ranks do not grow with font scale while actual titles, counts and control text do. Names remain two lines.
- Song preview actions are circular frosted play/pause icons with per-song labels. Pause retains the active preview's timeline; moving to a new card resumes normal soundtrack selection. Finale includes decorative faded period echoes which are hidden from TalkBack.

## Validation and limits

Added unit coverage for non-destructive display cleanup, shared count semantics, period-filtered chart values, and a Compose touch/accessibility scrubbing test. Existing navigation tests now use the real Pager gestures instead of removed buttons. Hardware visual acceptance, low-end frame pacing, real audio interruptions, physical hinge geometry and gallery/share receivers still require testing. Approximate snapshot box blur is not an optical/lens simulation. No publication is enabled for this task.

## Verified source

[Exact-source CI 52666545676](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52666545676) at `d886f27f631ee3c9c861ef04a244fa7f53f00004` succeeded: **864 tests, zero failures/errors/skips**, Android lint, Room schema checkpoint, debug APK/signature boundary, independent R8 verification and production-signed release APK/AAB assembly. All publication jobs were disabled/skipped. Local CI-tool suite: **84 passing**. Now Playing and the static waveform source are unchanged from the preceding production implementation.

Earlier 8e164e1 tests exposed stale test assumptions: Share had moved outside the scroll area and the chart introduced a second non-clickable Jan label. Assertions were retained and updated to the correct fixed control/clickable month. The next 062e493 test run exposed lazy composition of the newly full-width playlist item; its acceptance test now scrolls the lazy list to that actual item before clicking Save. Final 864-test run passes those interactions. The earlier soundtrack-only R8 failure was Maven HTTP429 dependency throttling; the final combined R8 and signed assembly both passed without weakening gates.

Physical-device visual/audio/accessibility acceptance remains pending as described above. No new release was published; the production channel remains v1.0.1000476.
