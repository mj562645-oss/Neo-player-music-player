# Multi-select and essential More sheet — user PDF + implementation status

Source: user attachment `neo-player-apple-multiselect-prompt.pdf`. This supplements the Now Playing/library/lyric-sharing design brief; it does not authorize a release. Original Neo vectors only, not proprietary SF Symbols assets.

## Required interaction and visual contract

- Long-press any track row to enter selection immediately with a light haptic tick; tap rows to toggle. Frosted top navigation: **Select All / Deselect All**, centered **N Selected** (17sp SemiBold), **Done**, Coral Red #FA2D48 action labels, nominal 24dp backdrop blur and .5dp bottom hairline.
- Borderless selectable rows: black/white appearance-aware base, 44dp covers with 8dp corners, text-indented .5dp dividers, 22dp circular checkboxes. Unselected 1.5dp ring #48484A dark / #C7C7CC light; selected coral fill and white rounded check. Compact artwork/checkbox drawings retain accessible interaction targets.
- Floating five-action dock replaces mini-player and bottom tabs while selecting: 28dp stadium radius, 16dp side margins, nominal 24dp blur, 75% adaptive frost tint, 1px 16%-white rim, soft shadow. Evenly spaced 22dp original glyphs and 10sp labels: **Play Next**, **Playlist**, **Favorite** (filled/coral when all selected tracks are favourites), **Delete** (coral), **More**. Disabled with no selected accessible tracks.
- Essential More sheet: 28dp top corners, nominal 30dp blur, 78% frosted surface, specular top rim, grabber and 28dp close drawing in a 48dp target. Single-track header: sanitized title/artist and 48dp cover; multi-track: stacked covers and N Songs Selected. Three 14dp grouped cards with 16sp left labels, 20dp right glyphs and indented .5dp dividers.
  1. Play Now, Add to Queue, Sleep Timer & Speed…
  2. Go to Artist, Go to Album, Edit Tags & Artwork…, Auto-Fix Tags
  3. Share Lyrics…, Share Audio File…, Remove from Neo (coral minus-circle).
- Multi-track context hides single-track-only tools. Do not duplicate dock actions in More. Retain a contextual Remove from this playlist action when applicable; it must not silently become library/file removal.
- Original glyph intent: text insertion, list plus, star, trash, ellipsis-circle; play, queue append, moon; person, album stack, pencil, sparkles; quote bubble, share-up and minus-circle. The PDF resolves the previously truncated `.up)` continuation.

## Implemented in this pass

- Shared `Modifier.songActions` now begins immediate selection on long press; overflow opens options as before. `EditorialTrackRow` follows the same contract. The existing selection model/checkpoint/reconciliation and collection order are retained.
- New production `SongSelectionHeader`, `SongSelectionDock`, `NeoSelectionCheckbox`, original `NeoActionIcons`, and `EssentialSongOptionsSheet`. Shell header/dock ownership switches with selection, including wide-shell editorial-header suppression and real measured bottom clearance. The old mini-player is not rendered underneath the selection dock.
- Essential actions filter single-item tools out of multi-selection in both UI and dispatch construction. Unavailable selections expose no actions. Delete continues through the existing confirmation/consent flow. Remove from Neo has a separate confirmation that cannot dispatch file deletion. Mixed favourites are set atomically to the requested state using bounded Room batches, filtering unavailable/excluded tracks in SQL; no schema/entity change.
- Shared standard/editorial rows retain 44dp artwork and move toward 58dp borderless density; selection checkboxes and existing overflow targets remain accessible. Some specialized views (queue reorder/occurrence rows, Replay ranked rows and grid surfaces) still have their own layouts; full universal-row/search/header rollout remains pending.
- Share Lyrics is a real action, not a placeholder. It observes the selected track's Room lyrics, supports at most four consecutive lines, dims others, shows a matte selection bar and captures a separate 1080×1920 card through GraphicsLayer. Synced lyric long-press enters the same flow without seeking. Plain lyrics have no invented timestamp/progress. PNG uses FileProvider, ClipData and temporary read grants. Extremely long selections are rejected when they cannot fit at a readable size rather than truncating shared words. Card controls are excluded from capture.

## Scope and capability limits

The earlier full-bleed Now Playing transport/icon redesign, global inline search/collapse/index rail, profile edits and complete universal row adoption are still pending. This pass prioritizes the new PDF interaction and the lyric-share entrypoints it requires; it does not claim that the entire earlier brief is complete.

The existing glass pipeline supplies ambient-backdrop sampling where supported and tinted fallback otherwise. Nominal 24/30dp parameters are set, but this is not a claim of live arbitrary-list-text refraction or identical Gaussian blur on API29. Selection is an explicit exception to the ordinary ambient browse background: the shell uses a flat black/white base while selecting. Animated checkbox insertion remains pending. Native share-sheet interoperability, media consent, audio continuity during overlays, large-font geometry, TalkBack and physical-device acceptance still require verification.

No test APK publication, production publication or merge is authorized. Exact-source CI evidence will be appended after execution.

## Exact-source verification — 2026-11-29

Implementation revision: `e091598e81c39a5b7eb8e301c30e66ee9b779809`.
GitHub Actions run: https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52675071096 — **success**.

- 877 Android unit/Robolectric tests, zero failures, errors or skipped tests; required-suite evidence passed. Includes selection header/dock/essential-action filtering, lyric range and long-press behavior, and available-only batch favourite coverage.
- Android lint, committed Room schema verification, debug APK/signature checks, signed release APK/AAB and release minification (R8) passed.
- 84 local Python CI-tooling tests and `git diff --check` passed.
- Earlier test fixture/Compose padding compilation errors and a favourite quick-toggle regression were corrected before this verified revision. No checks were disabled to obtain this result.
- Publication and schema export were disabled/skipped. Production remains unchanged. These checks do not replace the device/accessibility/native-share/geometry acceptance listed above or complete the larger design brief.
