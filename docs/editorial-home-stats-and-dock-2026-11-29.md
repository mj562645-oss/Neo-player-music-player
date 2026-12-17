# Editorial Home, portrait dock and Listening Stats — 2026-11-29

## Superseding visual contracts

The current request removes the Home category capsule, greeting and status subtitle, and replaces
the prior portrait two-column Home shelves with horizontal editorial media rows. Existing Library
grid modes, hybrid source filtering, shared menu actions and the full-bleed Now Playing screen remain.

Home now has a single **Home** display title, no secondary subtitle and no All/Music/Playlists/Albums/
Artists filter capsule or filter state. It is a lazy sticky header, smoothly shrinking 34sp → 22sp
on scroll with a frosted compact surface and .08 hairline. Wide Home keeps the real Search/device/
bell utility plus Home/Tracks/Albums/Artists/Playlists/Folders strip above it, and only LIVE next to
the title. Portrait keeps the Search/device utility pill and horizontal destination strip, with its single
38dp Menu and notification actions in the title row beside LIVE (not duplicated in the utility row).
The Folders destination reuses the existing folder browser; Back returns to the Home feed. Reduced motion removes the title animation. Normal Home title does not invent a greeting.

Portrait starts with a snapping real-curator feature carousel: ~62% viewport width, 3:4 cards, 24dp
corners, category eyebrow, NEO MIX tag, display title and description. When no curated mixes exist,
a plainly described local-library collection is used, never fictional cloud recommendations. Existing
shortcuts, BY NEO collage carousels, media/artist sections and real weekly-stat banner remain. The banner now explicitly filters the last seven days, rather
than calling all-history totals a weekly report. Regular
portrait shelf outer width is 152dp (136dp artwork after glass insets); source micro-badges are retained
where track metadata is available. Wide Home keeps its responsive hero/shortcut arrangement.

## Portrait dock and shared material

The shell uses the new portrait editorial variant of its existing floating dock API. Mini-player:
56dp normal-height capsule, 16dp outer margins, 40dp rounded-square art, live EQ, title/artist,
34dp white play/pause and Next, thin progress rim. Below: 8dp gap, a 54dp glass capsule with Home,
Tracks, Albums and Playlists, then a detached 54dp Search circle separated by 10dp. Search expands
into a full-width glass bar (instant under reduced motion), then hands off to the existing Search screen for focus, input and
results. That route owns input exclusively and removes the dock, resetting its expansion when returning. It does not open a second search engine or lose a half-entered dock query. Large fonts may
grow minimum heights rather than clip. The existing IME/form/expanded-player dock hiding and measured
bottom-clearance rules remain. The fade reaches #0E0E12 at .90 alpha. The legacy reusable dock variant
is retained for compatibility, but the phone shell selects the editorial variant.

General sampled glass uses 32px blur/1.6x saturation, .58 smoke with 10% active-art tint, and the existing
.22 → .05 rim. Navigation panels explicitly retain 30px/1.5x; Stats activity uses 30px/1.5x. Native
sampling is API31+, with the existing translucent fallback on Android10/11. No frame-rate claim.

## Listening Stats and removed feature

The former story feature is removed: drawer/sidebar item and callback, typed route, screen, shell
summary computation and all triggers are deleted. Its old close tag is intentionally removed from
the required-tag registry; Stats back/reset tags are added. Pure measured-time/year/genre/streak
calculation regressions are retained under `ListeningInsights`, which Stats uses for totals. No
Room schema/history migration or destructive reset happens as part of this removal.

Stats retains real history-range/session/bucket calculations and the existing lower album, genre
and playback-log sections, with a new editorial front. There is no global Search bar on this route
in either shell. Back and Reset sit in circular glass controls, a 34sp title and small period menu
precede text-only Weekly/Monthly/All Time tabs. A measured-time statement replaces the four KPI boxes;
empty history is borderless, with no fabricated ranking. Top artist/song horizontal 165×220 cards
rank by measured listening time, with real artwork, rank, name, minutes and play count. Section
chevrons expand from top five to up to 100 real entries. Cards for unavailable audio remain visible
as history but cannot enqueue inaccessible identities. Reset is now explicitly confirmed before
calling the existing history/counter/learning reset; favourites, playlists and files are not removed.
The prior visible reset explanation lives in that confirmation rather than a boxed paragraph.

Stats' top aura uses the existing cached artwork extractor on its leading artist's known artwork,
with accent/emerald fallback, 80px blur and 1.5x saturation fading into obsidian. A narrow/large-font
activity card stacks its header and peak metadata instead of allowing text collision; six existing
time buckets remain, with a content-growing chart height. The supplied message ended after the
activity-chart header requirement, so no missing follow-on interaction is assumed.

## Verification

Nine new Compose regressions cover the removed clutter and real scroll collapse, featured geometry,
wide LIVE action, portrait dock geometry/play/next/tab/search ownership, empty Stats and reset consent,
measured period totals/ranks, large-font chart header separation, and retained utility/destination
actions without duplicate Menu/bell controls. A regression excludes old events from the Home weekly banner. The dock test also disposes/recreates it across the
Search handoff to verify it returns to its collapsed state. Existing relevant tests are
updated for superseding contracts, not deleted to hide regressions. Manifest: **495 tests / 48 suites**.
CI-only Android compilation/Robolectric/lint/schema/permissions/APK/R8 must verify the exact final
pushed SHA. Physical-device contrast, snapping/animation, system bars/IME and GPU frame pacing remain
acceptance work; no physical-device or pixel-perfect CSS equivalence claim is made.
