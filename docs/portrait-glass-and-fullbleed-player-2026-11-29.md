# Portrait glass parity and full-bleed expanded player

Supersedes the earlier floating/inset Now Playing card decision. The new request explicitly asks
for edge-to-edge Now Playing below the status bar.

## Expanded player

NowPlayingPanel now consumes **top safe area only** and has no horizontal/bottom margin, shadow,
rounded outer shape or outer border. The flat-top option is used. Its opaque obsidian backing and
the existing full-size Chameleon canvas cover the library at left, right and bottom. Status-bar
space also gets obsidian, not a transparent view through to library content. NowPlayingScreen's
internal status padding observes the consumed top inset, while its existing navigation/cutout
padding still keeps controls safe. Standard/wide/Lyrics layouts, artwork and callback ownership
are unchanged. The five panel regressions now assert the new contract, including unconsumed side
and bottom insets for descendant controls.

## Shared navigation and material

The same NeoDrawerContent body continues to own the exact 12 ordered menu items, real counts,
notification badge, top song header/X and bottom theme switcher. Portrait now uses the same smoked
frosted surface as the permanent 250dp sidebar instead of an opaque sheet. The modal drawer keeps
its normal slide-over behavior and an explicit dim scrim. Portrait X closes the drawer; permanent
X collapses its header, with a compact Now Playing affordance to restore it. Active Library states
use the track accent, badges use actual data, and theme mode is represented in semantics as well
as the active inner glass pill. Sample song names/counts are not seeded.

The existing shared ambient/background-sampling engine is enabled in portrait too. Android12+
records only the ambient canvas, then samples that canvas behind glass surfaces with 30px blur and
1.5x saturation; text/controls draw afterward. Both navigation surfaces use .55 smoked alpha and a
white .20-to-.05 directional rim. General frosted containers use .58 smoked alpha and .22-to-.05
rims. The ambient image uses 80px blur/1.4x saturation, and artwork changes crossfade (zero duration
under reduced motion) alongside existing smoothly extracted mesh colors. Android10/11 retain the
functional translucent fallback without unsupported RenderEffect calls. Configured light mode,
custom palette/font and non-frosted style preferences remain available. Dark default tokens are
#0E0E12, white, #A0A0AB and crimson #E11D48; active-track colors remain adaptive.

## Portrait content and dock

Bounded Home media sections (Jump back in, liked-song albums, Rediscover, Recently Added) now use
symmetrical two-column grids, falling back to one column at narrow width/large font scale. Neo mix
collage and circular artist shelves remain horizontal carousels. Wide shelves and the responsive
wide hero/shortcut split remain intact. All media actions reuse the original item callbacks; no
second feed, random cloud recommendations or duplicate media stack is introduced.

Library's existing media-grid modes now explicitly use two phone columns, falling back to one
for small panes/large text. Track-list mode and all original sorting/selection/file actions remain.
Home and Library scrolling reserve the **measured** dock height plus clearance instead of fixed
186/206dp guesses. Portrait's mini-player and navigation pills have an exact 8dp vertical gap,
a .78 dark mini-player fill, and the existing bottom fade now reaches obsidian at .88 alpha.

## Verification

Required manifest: **486 tests / 47 suites**. Six new Compose regressions cover portrait grid
symmetry/item order/actions, large-font fallback, portrait drawer/active theme/close behavior,
8dp dock gap/shared queue/play callbacks, measured final-banner clearance and Library album columns.
Existing panel tests are updated, not deleted. Android build/test/lint/schema/permissions/R8 run
only in CI at the final pushed SHA. Device visual checks and native frame-pacing profiling remain
outstanding; tests do not establish 60fps or pixel-identical CSS rendering on older Android.
