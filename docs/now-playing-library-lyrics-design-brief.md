# Neo Player — Now Playing, library and lyric-sharing brief

**Status: requested direction, not an implementation-complete checklist.** This document records the latest user instructions and image reference. The documentation update itself does not implement or release the UI. Prior verified Replay work remains intact.

## Scope and identity

The latest request explicitly authorizes redesigning Now Playing, superseding the older Replay-only constraint that its design remain unchanged. Preserve Neo playback and library behavior, audio-focus/call/recording handling, metadata ownership, light/dark support, Android 10+ compatibility and the static waveform contract. Neo branding and Coral Red **#FA2D48** remain. Use original vector paths with thick rounded-cap/rounded-join styling; do not bundle proprietary SF Symbols or Apple assets, fonts or branding. Reference icon names below describe visual intent, not an asset dependency.

## Now Playing

- Use the supplied atmospheric reference: full-bleed album cover over the upper canvas, dissolving into the adaptive blurred color mesh beneath it. Bottom artwork alpha mask has a **50dp feather**. Remove the raw **MP3** format badge.
- Remove the white Play/Pause disc and dark circular containers around Previous, Next, Shuffle and Repeat. All five float directly over the backdrop as substantial rounded glyphs. Active Shuffle/Repeat use **#FA2D48**; preserve actual toggle/repeat state and transport behavior.
- Keep Neo's waveform static, including its established span and enlarged size. Keep elapsed/remaining time, white active fill in dark appearance, tap seeking and drag seeking. Show the scrubber thumb only while actively dragging. Preserve contrast-safe adaptive ink for the corresponding light appearance.
- Glyph direction: `sparkles` for Magic Wand/tag fix, `quote.bubble` for Lyrics, `slider.horizontal.3` for EQ, `list.bullet` for Queue and `ellipsis` for More. Target **1.8–2dp** rounded strokes at their intended display size; preserve recognizable heavier transport silhouettes.
- Bottom four utilities are icon-only, with no text labels or default pill rims. Only the active utility gets a subtle frosted pill. Retain TalkBack action labels, selected state and existing long-press tools.
- Lyrics playback controls should hide during playback, return immediately on screen tap and have a smooth bottom gradient scrim whenever visible so lyric text cannot clash with buttons. Portrait: single-column composition. Landscape/tablet: artwork and controls left, scrolling lyrics right.
- The original visibility sentence began mid-sentence. Exact hide delay and any additional conditions were not specified; retain established buffering, pause, interaction and accessibility safeguards rather than silently inventing a new timing contract.

## Universal borderless list row — `NEO_STANDARD_LIST_ROW`

Apply consistently to Library Tracks, playlist track lists, Search Results, Replay Top Songs and the Playing Queue, without losing selection, queue ordering/reordering, current-track state, source provenance or row actions.

- **58dp** baseline row, no row cards or boxed backgrounds, directly on the ambient backdrop.
- **44dp** square artwork, **8dp** corner radius.
- Single-line **15sp SemiBold** title; **13sp**, **65% opacity** subtitle. White/white-derived text in dark mode and contrast-safe adaptive ink in light mode.
- **0.5dp** divider, white at **10% opacity** in dark mode, indented to the text start and never underneath artwork. Use a light-mode counterpart.
- Favorite indicator: **10dp Coral Red star** in the left gutter.
- Large fonts may increase row height to avoid clipping; compact visuals must not shrink interactive targets below **48dp**. Screen-reader labels and selection semantics remain.

## Inline search and library header — `INLINE_SEARCH_CAPSULE`

Apply to Albums, Songs, Artists and Playlists library views and the main Search screen.

- **36dp** visual field, **11dp** radius, translucent Liquid Glass fill `rgba(255,255,255,0.10)` and **1px** rim `rgba(255,255,255,0.12)` in dark appearance, with a contrast-safe light equivalent.
- Leading **16dp** original rounded magnifier; **16sp** Search placeholder; Coral Red cursor.
- Trailing filled mic glyph when idle; focused editing changes it to a filled clear-circle glyph and shows Coral Red **Cancel**. Preserve keyboard/IME, query and focus behavior. A microphone affordance must be wired to an available speech-input flow or explicitly unavailable, never a dead button or an unrequested audio-recording permission.
- Collapse on scroll into the frosted sticky header without losing the query, editing focus or accessible controls. Keep search/focus state distinct from decorative animation state; honor reduced motion.
- Library header: Coral Red **‹ Library** back link, centered **17sp SemiBold** title, two circular glass Sort/ellipsis controls tinted Coral Red.
- Right-edge Coral Red **A–Z / #** fast-scroll rail, mapped to actual sorted/grouped data rather than arbitrary positions. Preserve nonalphabetic handling and alternative accessible navigation.

## Profile and metadata

- The profile clause began at “2. name to fill the empty top space.” Treat the desired outcome as stronger profile-name prominence and less empty top space; the missing preceding wording supplies no exact size or placement contract.
- Replace the wide black Edit Profile row with a compact Coral Red **EDIT** pill, **28dp** visual height, inside an accessible interaction target.
- Exclude **Unknown Artist** from the library summary line.
- Strip website suffixes such as **“- SongsLover.com”** from the **Your soundtrack** card. Clean presentation without rewriting stored tags, IDs, filenames or grouping keys.
- Add bottom content clearance so the floating Liquid Glass mini-player cannot overlap the card title or final content.

## Lyric selection

- Long-press any line in the synced lyrics view, or choose **Share Lyrics…** in the Song Options grouped sheet, to enter selection mode.
- Select up to **four consecutive lines**; emit a compatible haptic tick on accepted selection changes. Never silently include unrelated/nonconsecutive lines.
- Dim unselected lines to **30% opacity** while maintaining an accessible representation of selected state and count. Track changes must not export stale lyrics or timestamps from another song.
- Replace bottom playback controls with a matte selection bar: **#1C1C1E** dark / **#F2F2F7** light, **Cancel**, line count and solid Coral Red **Share** pill. Cancel restores normal lyrics behavior without seeking or altering playback.

## Lyric share card — `LYRIC_SHARE_CARD`

- Render an offscreen composable at **1080×1920** and capture with `GraphicsLayer.toImageBitmap()`.
- Full-bleed album art across the upper half with a smooth dissolve into the cover's dominant dark tone.
- Left-aligned bold song title and artist, compact **Neo Player ▶** badge, and a static progress bar positioned at the selected lyric's real timestamp. Do not fabricate timing for untimed lyrics.
- Clean matte lyric panel, **18dp** radius, large bold white selected lines, no heavy glass blur. Adapt typography to fit the selected text without truncating the shared words.
- Export PNG and open Android's native image share sheet using the established FileProvider/content URI permission pattern. Do not request legacy storage permission. Keep share controls, selection chrome and unrelated UI out of the image.
- Graceful handling: no lyrics, unavailable artwork, untimed lines, cancelled export, export error, track changes and lifecycle dismissal. No false success messages; no stale artwork/text pairing.

## Song Options and multi-selection

- **Remove from Neo**: original `minus.circle`-style vector, **#FA2D48** tint.
- Automatically hide **single-track-only actions** when more than one song is selected. Retain supported bulk operations and their correct selected-ID scope. Do not redefine removal as physical file deletion; preserve destructive-action confirmations and existing data semantics.
- The subsequent `neo-player-apple-multiselect-prompt.pdf` resolves **“.up)”**: **Share Audio File…** uses a share-up glyph (`square.and.arrow.up` visual direction). The full selection specification is recorded in `multiselect-liquid-glass-spec.md`.

## Acceptance

Implement against the real shared components and actual app entrypoints, not disconnected demo screens. Verify static waveform/seek behavior, playback interruption safety, list selection/actions, queries and sort/index mappings, profile mini-player clearance, lyric-selection adjacency/limit, actual image dimensions and sharing URI permissions. Cover light/dark, API29 fallback, large fonts, RTL, portrait/wide layouts and lifecycle cleanup. Exact-source CI remains mandatory for implementation changes; physical-device visual/audio/share acceptance must be reported separately. No new release is authorized by this documentation request.
