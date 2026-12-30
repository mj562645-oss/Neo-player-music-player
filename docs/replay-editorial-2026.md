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
