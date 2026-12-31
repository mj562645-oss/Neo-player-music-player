# Light Liquid Glass theme and reactive appearance

This brief supersedes the earlier dark-only decision. System (default for unset
preferences), Light and Dark are persisted without restarting. Previously stored
valid values are honored; unknown values and Reset Appearance resolve System.
The existing root `isSystemInDarkTheme` resolution drives the whole app, not each
screen independently. Appearance & Design exposes the selector and uses a
vertical, minimum-48dp chip layout for large system font scales.

## Roles and common surfaces

`NeoColors`/`LocalNeoColors` provide the requested base, grouped/card, glass,
foreground, border/divider, accent/link/soft-accent and shadow roles. Light browse
canvas is #F2F2F7 and cards are white with 28dp corners. Dark bases remain stable;
palettes tint accents, not the canvas. Crimson Glass uses #F43F5E with an
independently contrast-corrected text link role. Link correction checks the grouped
light canvas or dark card (the stricter of the common surfaces); primary and
secondary text roles are tested on both bases. No Material You dynamic colors are
introduced. Existing intentional on-image whites and artwork colors are not
blindly replaced with near-black content text.

Shared LiquidGlassCard now uses semantic opaque card roles rather than glass.
Light controls using `liquidGlass` delegate to one `neoGlass` renderer, including
floating dock/miniplayer/search/pills and common toolbar controls. The Radar smart
mix control opts into the same renderer. Stats metadata uses the secondary role;
Appearance palette rows use themed surfaces and accent selection. Existing screens,
playback behaviors and all palette choices remain available.

## Actual backdrop blur and effects

The pinned Apache-2.0 Haze 1.6.10 library is the light control backdrop implementation.
The browse content is the Haze source, so docks can sample album art and text rather
than only an empty background. Haze owns source/effect lifecycle and recursion
handling; there is no ad-hoc double-draw/capture flag. API31+ applies 28dp backdrop
blur with a translucent bright white gradient/highlight. Older systems use a
translucent gradient fallback, not a claim of real backdrop blur. Existing dark
playback/editorial graphics-layer capture remains unchanged.

The root observes Android High Contrast Text and animator-duration-scale changes.
High contrast uses darker/lighter text and 7:1 link targets; it and Remove
Animations / the existing reduced-motion preference use opaque control materials
and disable sampling. No AGSL/refraction claim is made: shine is a gradient edge.
System bar polarity follows the resolved root appearance through SystemBarStyle
and InsetsController. Existing status padding remains: all content stays strictly
below the status bar. No playback artwork is extended behind it.

## Validation limits

Regression checks cover role contrast, palette-independent bases, reduced-effects
materials, resolver behavior, preference roundtrips and live selector/root updates.
Existing layout/functionality tests remain. This is shared-theme adoption, not a
claim that every intentional artwork literal in the app was removed. Physical
GPU blur/readability, all per-screen optical details (including hero/replay art
and top-bar scroll-under), device high-contrast settings and 200% text across all
screens require device acceptance. No guaranteed frame rate, universal artwork
contrast or pixel-exact iOS replication is asserted. Publication/merge is not
part of this request and must not be performed without authorization.
