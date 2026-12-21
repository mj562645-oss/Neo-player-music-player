# Lyrics control-zone shadow and progressive blur

The user explicitly renewed the bottom-scrim request after the waveform-only work. This change preserves the current contracted waveform endpoints, 64dp/compact 52dp sizing, whole-envelope live animation and seek behaviour. No waveform source or waveform test is reverted.

## Layers and coverage

- Anchor a full-width shadow at the screen bottom, extending through the player gutters, safe side insets and navigation-bar inset. Its measured height has a 38%-of-stage floor and grows as needed to start 48dp above the measured transport. This covers progress/timestamps, the five transport buttons, volume and all four utility pills even with larger text.
- Shade RGB is exactly #0A0A0E. Normalized stops 0/.20/.65/1 have shown alpha 0/.78/.94/.94. The top is transparent, the scrubber/transport receive rich translucent shadow, and the volume/pills sit in the deeper part. No hard top edge or opaque rectangular plate.
- On API 31+, record only the lyric viewport over a root-aligned copy of the existing artwork backdrop; then sample that opaque art+text layer with 16 physical-pixel blur and original saturation. A vertical alpha mask introduces the blurred sample progressively, before the shadow and controls. Recording art underneath the lyrics prevents transparent blurred glyph pixels from showing the original sharp text beneath. Controls never enter their own blur source; no bitmap readbacks are used. API 29/30 keeps the same smooth shadow without RenderEffect blur.

## Reading mode

Transport, tabs, deep shadow and blur share one 220ms opacity value (instant with Reduced Motion). Hidden transport remains measured but is not placed when opacity reaches zero, preserving both lyric anchors and scrim geometry. Screen touch, pause and buffering reuse the existing reveal behaviour; child seek/scroll gestures retain ownership. A fully hidden scrim skips blur sampling and retains only a .16 bottom-edge fade.

The lyrics-mode base artwork keeps its normal readable dark tint but removes the permanent album-mode .96 bottom shade, ending at .60 instead. Therefore hiding the deep control scrim does not leave a permanent black plate. Album view remains unchanged.

## Validation

Three shadow-policy tests; native pixel tests for shown/hidden colours; full-screen/inset coverage; stable scrim/viewport geometry across hide, tap-to-reveal and pause-to-reveal; existing portrait/landscape/large-text tests; existing live-waveform motion and endpoint checks. Required Android manifest: 647 tests. Local CI-tool suite: 50 tests. Exact-SHA Android tests, lint, schema, APK signature/publication and R8 results must be checked separately before delivery. Physical-device blur/performance and exact visual fidelity are not established by synthetic pixel checks.
