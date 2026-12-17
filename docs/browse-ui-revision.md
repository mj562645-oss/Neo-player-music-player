# Browse UI revision

This supersedes the media-card, browse-header, dock and material portions of the earlier phase-1 rollout.

- Home and Playlists collection cards have no outer surface, border or inset padding. Shared generated
  cards use a muted BY NEO eyebrow, square artwork (3:4 featured artwork), 12dp corners, and a one-physical-pixel
  white/10% inner artwork hairline. Captions use 14sp bold titles and 12sp/15.6sp muted two-line descriptions.
  Wide collection cards follow the same treatment. Compact shortcuts retain their compact art/text arrangement
  without the former glass wash, rings or enclosing surface.
- Tap still plays/opens the real collection. Long press exposes mix playback, song actions, save-to-playlist
  and full attribution/explanations. Wide collection pinning and Home hero playback actions move to long-press
  menus rather than plus buttons or floating play circles. The mini-player transport is unchanged.
- Browse title rows remain on the open canvas in both expanded and scrolled/collapsed states: no enclosing
  glass, fill, border or card inset. Titles and outermost controls keep 16dp horizontal page alignment,
  including the wide source action. Standalone Home follows the same rule.
- Browse utility rows own the drawer button, followed by Search. The large title row owns library options
  next to notifications. Per-tab shell-owned options state keeps sorting, direction and grid mode connected
  to the visible library page, including offscreen pager composition. Scan, import, selection and Auto-Fix
  callbacks remain connected. The old content-wide More row and its unconditional spacer are removed.
- The unavailable-files notice is no longer rendered in browse content. No scanner status, persisted playlist
  membership, history, recovery record, media permissions or file operations change. Active scanning and
  Auto-Fix feedback remain.
- Portrait dock order is Home, Library, Radar, Stats. These open Home, the real Library overview,
  Discover/Radar and Stats respectively. The normal-size capsule/search are 58dp, separated by 10dp;
  the active inner oval is white/14%, icon/text #FA2D48, and inactive icon/text white/65%.
  The capsule grows at larger system font sizes to avoid clipping.
- OS 26/iOS Glass is no longer an enum choice, preset or rendering branch. Old/unknown stored strings
  resolve through the existing safe Frosted fallback. User blur/corner overrides are not reset.

## Checks

The test manifest now requires 508 tests across the existing 49 suites. Coverage includes header positioning,
shared title options and callback wiring, missing-file notice suppression, generated mix long-press save and
explanation, artwork ratio, dock routing/geometry, legacy preference fallback and remaining material rendering.
Android tests, lint, schema checks, debug APK validation and R8 run through the pinned-revision Android workflow.
Physical-device appearance, cutout behavior and installation compatibility still require device acceptance.
