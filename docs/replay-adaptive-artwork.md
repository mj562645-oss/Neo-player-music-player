# Replay — ranked artwork and adaptive presentation

## Source and entry

Stats → Replay → Highlight Reel. Now Playing, its lyrics, controls and static waveform are not modified.

Production artwork is chosen from the current period's real rankings: leading artist for artist/personality slides, leading album for albums and summary/minutes/intro, leading song for songs, with deterministic available-art fallbacks. No generated portraits or sample profiles are inserted. Coil memory/disk cache and content/file artwork URIs are used; the new artwork requests disable network fetching. Missing/corrupt/unavailable images retain a calm hue field.

## Background and glass

`ReplayArtworkBackdrop.kt` loads a bounded 1024px software bitmap, extracts one Palette dominant hue, and derives three tonal stops off-main. Clean full-bleed artwork sits over the hue field. Finale/All Time use a restrained orange/pink/purple/blue field. A strong contrast veil is intentional: a 10–15% scrim cannot guarantee readable white body text over arbitrary bright photos. Light mode uses a white veil and dark ink. The body remains scrollable, tabular hero numbers auto-size using real text measurement, and counters announce their final values.

The reusable **Replay-scoped** `Modifier.liquidGlass` provides aligned, pre-blurred artwork frost, tint, 1-physical-pixel gradient rim, sheen, shadow and spring press feedback. Blur is a tiny separable CPU snapshot computed only on artwork changes, reused on **all API tiers**, not a per-frame blur. It is **not arbitrary live window/video backdrop sampling, AGSL optical refraction or continuously captured moving content**. The snapshot intentionally stays static as the underlying photo drifts. Glass is used for chrome/list groups, never to blur foreground text. Protective contrast backing is stronger than a purely translucent recipe where required for 80% body text. Requested native optical backend parity still needs separate rendering work and device validation.

Replay → **Appearance → Reduce transparency** persists a Replay-only solid-control preference, mirrored by the dashboard. Reduce Effects/system Remove Animations stop the photo drift and press motion. Missing art never blocks the story. Photos are decorative to TalkBack; artists/song names remain labelled text. No external branding, new fonts or third-party reference assets are bundled.

## Adaptive layout

`ReplayAdaptiveFrame.kt` calculates Material window size classes from current bounds. Compact is one column; medium/expanded is split; landscape phones use a 45/55 split and wider layouts a 55/45 split. Ranked support content persists beside the story. The dashboard reuses this frame for hero/stat and list panes. Primary text/list measure is capped at 680dp; albums use 2/3/4-column widths where space permits.

WindowManager 1.3.0 observes separating/half-open folds. Content panes exclude the physical fold plus safety spacing, accounting for root position in the window. A horizontal fold places the main story above and supporting list below; **a complete tabletop relocation of all story chrome/share actions to the lower pane is not implemented**. Reflow is immediate to avoid interpolating text across a hinge. Existing ViewModel/data/preview ownership stays outside the pane layout, so resizing does not reread the repository or create another player.

Export fits the complete recorded summary inside 1080×1920 (portrait) or 1920×1080 (landscape). It preserves existing FileProvider/MediaStore flows, not screen-sized screenshots.

Month/year/All Time selections remain on the Replay dashboard and open the same templates with scoped local history. This change does not add a new global tab bar or alter the existing mini player.

## Design harness and tests

`ReplayDevicesPreview` covers phone portrait, unfolded, tablet/phone landscape, 200% fonts and a light variant. It is applied to the story and background/glass harnesses using clearly fictional sample repositories only in previews/tests.

New tests cover ranked artwork identity and fallback, compact/expanded pane geometry, vertical/tabletop hinge exclusion, 200% number semantics/transparency-control discovery, and wide/light supporting content. The image test writes a real PNG, decodes it through Coil and verifies that the resulting warm dominant hue replaces the blue fallback; Robolectric's paused Android main queue is explicitly driven for IO completion. Existing story navigation and empty/timer tests remain mandatory. Exact-source [Actions 52652644561](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52652644561) at `1bab81a40a5372276e810ef36ffabd5a8f599eb1` **succeeded**: **847 tests, zero failures/errors/skips**, Android lint, Room schema checkpoint, debug APK/signature boundary, production-signed release APK/AAB assembly and independent R8 verification. Python CI-tool suite: **84 passing**. The real-file image hue assertion passes after correctly driving Robolectric's paused Android main queue; no bitmap or hue assertion was removed. Publication was disabled/skipped.

## Acceptance boundary

No claim of 60fps, perfect OEM fold geometry, screenshot fidelity or API 29/31/33 perceptual parity without devices. Remaining device checks: large-font touch bounds, wide/fold/tabletop resize and gestures, system bars/cutouts, TalkBack contrast/reading order, share receivers and both export orientations, bitmap memory pressure and battery. No release has been requested for this change.


Ledger aggregation now shows a preparing state and disables opening an incomplete story instead of briefly showing zero totals for a newly selected period. Pane reflow preserves the existing live composition; full Activity-recreation/progress restoration still needs dedicated acceptance and is not asserted by the geometry tests.


Now Playing and waveform sources are byte-identical to production release source `90b6bbb`. This verification does not replace the physical-device acceptance items above; no new release was published.
