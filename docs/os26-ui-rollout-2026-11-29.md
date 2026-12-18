# OS 26 UI rollout — phase 1 (2026-11-29)

> Historical phase-1 record. The subsequent browse revision supersedes the old dock order,
> media-card enclosures and fifth material described below. See `browse-ui-revision.md`.

## Implemented in this phase

- A shell-owned Search/device utility → editorial title/counts → destination navigation → .08
  hairline hierarchy, on portrait and wide browsing routes. Home suppresses its duplicate feed
  title only when hosted by the shell. The standalone Home header remains for isolated embedding.
  A nested-scroll observer collapses the title without consuming list gestures.
- Removed the Library action, duplicate sub-tab and sort/view pill rows. Scan, import, selection,
  Auto-Fix, ordering and view mode remain in a compact Library options menu. Wide All/Streaming/Local source
  switching is retained in a compact header More menu instead of a second boxed bar. Ongoing scan/fix
  feedback is retained. Song rows no longer have an outer glass enclosure. Shared rows now use
  44dp/8dp art, a favourite dot, two-line title/subtitle, source/format microbadge, action menu,
  an active accent wash and inset hairlines. Library lists include a measured-duration footer.
- An actual Library overview destination: adaptive black/white open canvas, collapsing title,
  editable persistent pins (the existing preferences store), 3×2 portrait/6-across wide geometry,
  category links, 2-/4-column Recently Added collections, scan/import/settings actions and measured
  dock clearance. Real albums/artists/playlist membership are reused; empty pin slots invite pinning
  and do not fabricate collections.
- Shared two-tier optical dock with Home, New (existing Tracks browser), Radio (existing Radar
  destination), Library (new overview), plus detached Search. Bold normalized rounded icon paths,
  54dp mini/38dp art, filled Play/Pause/Fast Forward, 58dp tab capsule/search, .14 white active inner
  pill, active accent icons/labels, 8dp vertical and 10dp horizontal gaps. Font-scale growth remains.
  The sidebar stays on wide viewports; the dock reserves its actual measured height there too.
- Now Playing ambient canvas is truly edge-to-edge with 80px art blur. The panel supplies safe
  insets without consuming them on the ambient layer. All foreground chrome consumes safe drawing
  insets once, followed by 12dp top breathing room. Square foreground artwork is clipped to a 24dp
  frame, and portrait artwork remains below the measured top control bar. Existing wide standard
  50/50 and Lyrics 42/58 morph geometry/artwork remain intact.
- Lyrics controls have a separate bottom 38%-of-stage shadow layer, with transparent → .78 → .94
  stops, a progressive 16px backdrop sample of **only the lyric pane**, and an API29/30 shadow-only
  fallback. The shadow, transport and four utility pills fade with the existing visibility owner;
  hidden mode retains only a minimal bottom fade. The pill slot remains measured, but is disabled and removed from accessibility navigation during
  fade-out so lyric scroll bounds do not jump. The scrim grows beyond 38% when necessary to start
  above the actual scrubber on short windows. The recording layer excludes the controls, so
  there is no recursive readback or blur of the buttons themselves.
- The fifth material, **OS 26 Glass**, is persisted through the existing DataStore enum handling.
  Selection atomically sets 32px blur and Pillowy corners. Manual blur/geometry overrides persist.
  Shared glass uses native backdrop sampling with 1.85 saturation/1.08 contrast, low-opacity base,
  directional 1.5px rim, inner bloom, floating elevation and a non-consuming 1.02 touch lens pulse.
  Existing four materials are not reset or replaced. Reduced motion suppresses touch scaling.

## Explicitly not yet implemented by phase 1

The rest of the expanded request remains work, not an implied completion:

- Replacement of all Home shelves with the new 16dp hero/10dp square geometry, inline-chevron grid
  expansion, two-row horizontal quick access and artist sizing system.
- The full adaptive dominant-color portrait/wide Collection Detail redesign, floating Share/More
  actions and pinned 40/60 detail panes (existing detail behavior is preserved).
- The new Stats Hub/Highlight Reel/All-Time replay playlist experience, snippet playback and native
  recap sharing. Neo Wrapped remains absent; a new story player is not being reintroduced under
  that removed feature's name or route.
- The full-screen Playlist Playground editor, manual picker, undo/redo, drag reorder and swipe
  removal UI. The current functional local generator/create flow remains unchanged.

No Room schema, scanner, Media3 controller, file-deletion policy or permission change is made here.
No credentials or production signing material are introduced. The unrelated engineering audit is
left unmodified. Future phases should reuse the existing local playlist parser/coordinator and
history queries, with explicit playback ownership/restoration before adding reel snippets.

## Verification plan

Updated regressions reflect intentional superseding geometry/copy contracts. New coverage checks
portrait/wide header order, real pins/category callbacks, pin editing, menu-only library actions,
four-destination dock routing/geometry, atomic material defaults and manual overrides, and optical
sampling/tap preservation with and without a native backdrop. Foreground safe-inset tests now assert
full-bleed ambient bounds separately from drag-handle/art bounds. Required manifest: **505 tests in
49 suites**. Android build, Robolectric, lint, schema/permission checks and R8 run in CI only; final
chat reports the exact verified SHA. Physical device status/cutout handling, scroll animation,
backdrop appearance, touch-target comfort and GPU frame pacing still need visual/device acceptance.
