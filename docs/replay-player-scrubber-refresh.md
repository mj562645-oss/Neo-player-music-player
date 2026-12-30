# Replay, adaptive player and reference scrubber refresh

## Contract

Follow the supplied scrubber/transport reference: original rounded filled double-triangle previous/next glyphs (no skip bars), rounded solid Play/Pause, no transport backgrounds, charcoal in light appearance and white in dark appearance. Preserve minimum 48dp targets, playback callbacks, static deterministic waveform geometry and release-only seeking.

Replay: retain segmented progress, centered 12sp Neo Replay ’26 watermark, a 28dp visual frosted close inside a 48dp target, and borderless 22dp bottom-right share. Remove Appearance, soundtrack circle, Close text pill, duplicate finale subtitle and wide bottom Share pill. Keep the finale scrollable with separate bottom action space. Exclude unknown artist labels from telemetry artist ranks, legacy history ranks and the Story's top-artist selection without discarding those plays from overall listening totals. Never invent an artist/cover when none exists.

Player: four artwork-derived pastel swatches, white base, slow 18-second reversible radial drift (disabled for reduced motion), charcoal foregrounds, coral active shuffle/repeat/favorite. Dark playback retains deep bounded colors and dark shading; top collapse/ellipsis have 36dp visual glass circles within 48dp targets. Upper artwork transitions into the ambient canvas over a 50dp feather, using opaque source-over compositing to retain correct software-Canvas output.

Scrubbers: existing DataStore key CLASSIC is retained for upgrade compatibility and shown as Capsule. Waveform remains WAVEFORM. The top ellipsis opens a glass popover containing a live compact segmented control plus access to the existing track/playback action owner; changing mode does not dismiss the menu. Capsule has rounded 7dp/11dp rest/drag strokes and no static circular thumb. Waveform has 42 deterministic track-seeded bars, 2.5dp nominal width and 6–22dp height; finger-local 1.15x expansion only while seeking. Style crossfade, timestamps, one gesture owner, progress accessibility actions and on-release seeking are shared. Neither playback time nor playing/paused state animates bar heights. Unknown/zero duration stays disabled. No invented Lossless or Sing badge is shown because a verified capability/status source is not supplied.

## Output popover and limits

A centered, width-constrained 26dp glass output surface replaces the alert and red pill. It has a compact SPEAKERS & DEVICES header, unboxed minimum-48dp connected-device rows with leading phone/headphone icons, hairlines and one coral Bluetooth Settings… footer. Back/outside dismissal is provided by Dialog; selecting a row dismisses through the shell and opens Android Bluetooth settings. Media routing remains Android-owned.

The existing controller enumerates **connected** devices and heuristically labels an output; it does not expose an authoritative currently routed AudioTrack/device. This UI deliberately does not present an active checkmark or claim direct per-device routing based on that heuristic. Reliable active-route telemetry/checkmarks and direct media routing remain pending. No AirPlay networking/protocol support is implied.

Glass reuses recorded-scene refraction on supported hardware-accelerated Android 13+ paths and 28dp sampled blur where supported on Android 12; older/software paths use an explicit high-opacity fallback, not claimed refraction. The radial mesh provides soft falloff but does not yet apply a separately measured 65dp mesh blur. The output surface is centered, not anchor-positioned. Device screenshots/TalkBack/200% text/landscape/IME/performance and physical routing acceptance remain pending. The original waveform envelope is deterministic decoration, not decoded amplitude data.

## Validation

Existing pixel regressions were updated only where the new pastel palette, charcoal ink, upper-art dissolve, 42-bar/6–22dp envelope and removed Replay pills supersede old contracts. New UI checks exercise device/footer settings dispatch without automatic routing claims and both live segmented-control selections. Existing seek/cancellation/static-waveform tests remain in place. Exact-source CI evidence is recorded after completion; no publication or merge is authorized by this design request.

Verified implementation source: `dee90ed0a5ef027119520b4dc319765b52024b27`.
CI https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52778577933 **success**: 887 tests, zero failures/errors/skips; lint, Room schema, debug signature, signed release APK/AAB and R8 passed. Local CI tooling: 84 Python tests passed; whitespace checks clean. Publication flags were false. A later documentation-only commit records these results; device validation is not implied.
