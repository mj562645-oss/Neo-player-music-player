# Unified landscape/tablet shell and existing Home — 2026-11-29

## Reuse rather than a second home

The permanent sidebar now hosts the **same NeoDrawerContent** as the portrait drawer, at 250dp.
The drawer body, ordered actions and real counts share one shell callback adapter. The 12 items
are Library, Folders / Import, Playing queue, Equalizer, Downloads, Listening stats, Neo Wrapped,
Music Radar, Lyrics, Scan media, Settings, About. Radar badges cap at 9+ from actual unread count.
The existing Light / Dark / System pill is anchored below the scrolling item list. The top real
Now Playing card opens the existing expanded player; its X collapses just that card, not permanent
navigation, and the compact Now Playing label restores it. Portrait keeps its modal drawer.

Wide routes (including tools/search/settings) remain inside this sidebar workspace. TopSearchHeader
is reused with the hamburger disabled: Search your music, integrated audio-output action, and the
existing radar bell/badge. A horizontally scrollable Home/Tracks/Albums/Artists/Playlists/Folders
row provides the navigation previously owned by the wide library sidebar. Source filtering remains
on the library/detail panes; Home is the complete hybrid overview, with its original category chips.
Folders / Import opens actual grouped local folders with an explicit existing SAF audio-import action.

The existing HomeScreen is now rendered on wide Home instead of a simplified quick-mix grid.
It keeps the real-time greeting/subtitle/LIVE pill, category filtering, live circular-art hero,
six quick-access slots, Neo collage mixes/BY NEO badges, Jump back in, albums featuring liked songs,
Made For You, recommended circular artist portraits, Rediscover, Recently Added, and the existing
history-driven Listening Stats & Weekly Report banner. No sample titles, library counts, listening
stats or fake cloud tracks are seeded. Known session streams use play-only actions, not local-file
editing/deletion actions. The unknown genre fallback says Other, not a fabricated Hip-Hop genre.

At >=900dp **content-pane** width and normal text scale, the real hero and six shortcuts use a
45/55 split, the shortcuts preserving their two-column/three-row layout. Narrower panes and large
fonts stack them for legibility. Existing bounded lazy horizontal shelves now fit adaptive visible
columns: up to 4 Neo mixes, 5 regular track/album cards, and 6 artists. They scroll horizontally for
remaining entries rather than compose the entire library as a giant non-lazy grid. At smaller
widths/large text the column count reduces rather than clipping text.

## Glass, player and performance boundaries

The wide shell retains the #0E0E12 dark Chameleon canvas and live artwork extraction. Its shared
ambient artwork layer uses an 80px Android RenderEffect blur (API31+) and 1.4x saturation, softened
by the existing ambient glow/alpha treatment. Existing pre-31 reduced-alpha fallback is retained;
this is not a claim of pixel-identical CSS rendering on Android10/11. Wide LiquidGlass rims are
1dp directional white .20 → .05. Existing adaptive frosted fills, Chameleon tint and phaser effects
remain the glass surface treatment. On API31+ the shell records that shared ambient canvas into
one GraphicsLayer; each visible glass surface samples it at real root coordinates through its own
30px blur / 1.5x saturation layer, before drawing its text/controls and specular rim. There are no
bitmap captures/readbacks and no foreground hierarchy recursion. Android10/11 retain translucent
frosted fills because native RenderEffect is unsupported. This samples the shared **ambient canvas**,
not a screenshot of overlapping foreground panels. No measured 60fps claim is made; native layer
compositing/frame pacing still needs physical-device profiling.

Option A is implemented: navigation belongs to the sidebar/top category row, with a single floating
mini-player confined to the main pane (never on the sidebar's theme pill). Circular art and live
EQ bars join the existing shared playback, queue, lyrics and volume controls. Measured player height
now drives wide Home bottom padding as well as library lists. The previous expanded NowPlayingPanel
safe-inset fix and portrait/wide/Lyrics artwork/control ownership are unchanged. No DB migrations,
permissions, new media service, scanner or controller.

## Verification scope

Eight added Robolectric/Compose tests exercise exact drawer item order/callbacks, badge data,
sidebar width/theme anchoring, search/cast/bell callbacks, hero/shortcuts ratio and actions,
existing section/banner preservation, 4/6-column shelves, large fonts and portrait fallback.
Two more tests exercise shared ambient sampling/nested panels/live updates and the pre-31 fallback capability policy using the pinned SDK36 runtime (not an Android10 device test).
Required manifest becomes **480 tests / 46 suites**. Android verification is CI-only and evidence
must refer to the final exact pushed SHA. Remaining device acceptance: physical tablet/phone
rotation/cutouts/system bars, Chameleon contrast/visual spacing and frame-pacing measurements.
