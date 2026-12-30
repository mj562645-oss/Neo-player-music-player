# Expanded Now Playing panel framing — 2026-11-29

The shell previously placed NowPlayingScreen as an edge-to-edge overlay. Its chrome consumed
system-bar padding, but its background still filled the display from status bar to navigation bar.

`NowPlayingPanel` now frames the **whole** expanded player inside `WindowInsets.safeDrawing`, plus
12dp horizontal / 8dp vertical visual margins. Rounded clipping, a thin white rim and a soft shadow
retain the Liquid Glass presentation. The existing Chameleon canvas, artwork, custom controls,
portrait layout, standard-wide split and wide Lyrics split remain unchanged inside the panel.
Insets are consumed once by the frame so descendant chrome doesn't duplicate the system-bar gap.
The underlying shell can show through the margins with a light scrim. The floating mini-player,
lyrics editor, playback/controller state and database are unchanged. No migration or new permission.

Five regression tests cover status/navigation/cutout margins, portrait framing, single consumption
of insets, artwork/control-preserving wide Lyrics toggling, and short landscape reachability.
Required suite manifest: 470 tests / 44 suites. Android verification runs in CI only. Device/OEM
visual verification (gesture and three-button bars, display cutouts, rotation) remains outstanding.
