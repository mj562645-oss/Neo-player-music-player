# Playback UI requirement

Keep the waveform **static** during playback, per the user's explicit preference. Do not add live, breathing, pulsing, bouncing or time-driven bar-height animation unless the user explicitly requests it again. Preserve its current contracted endpoints and enlarged size. Normal elapsed/remaining timestamps, played-colour progress and drag/tap seeking must continue to work.

# Browse background requirement

Use Home's shared artwork-tinted ambient background on non-playback screens. Keep browse roots transparent and inherit the shell foreground palette; collection hero artwork may fade to transparency, not an opaque replacement canvas. Modal browse sheets use the shared Home artwork seed. Dark Now Playing and dark Lyrics retain their artwork-first reference styling. Light Now Playing and light Lyrics must be a light counterpart of that same composition (same layout, crisp artwork crop, gradient anchors and translucent glass), not a separate flat/80px-blurred frosted design. Preserve the artwork-adaptive dark foreground ink and composited AA contrast floors. See docs/light-playback-counterpart-2026-11-29.md.

# Installable update builds

Never publish a newly generated/random signing identity as a Neo Player update. Trusted update builds require the persistent debug keystore and pinned certificate configured as Actions secrets; missing secrets must fail closed. PR/push keys are test-only and must never be published to the update channel. Preserve package/signature/version verification and the public update-channel checkpoint. Do not advise uninstalling or clearing app data to work around a signing mismatch without an explicit backup/migration plan. See docs/android-update-signing.md.

# Neo Replay and synced-lyrics acceptance

Use `docs/neo-replay-acceptance-plan.md` as the expanded Neo Replay checklist, including all nine story cards, the named Top Songs playlist shortcut, tiered spatial visuals and lifecycle/release gates. Keep its requirements alongside the word-by-word lyrics request; neither replaces the other. `docs/neo-replay-implementation-status.md` and `docs/lyrics-wipe-glow.md` distinguish implemented source from unverified/pending work. Do not describe a visual capability enum, ordinary uniform blur or a time-driven pulse as completed spatial rendering, progressive refraction or measured audio reactivity. Preserve real metadata/provenance and explicit fallback behavior instead of inventing history, word timings, playlist origins or demographic facts.

# Neo Replay editorial direction

Replay dashboard and Highlight Reel use borderless, artwork-led editorial hierarchy inspired by Replay '26, not copied Apple branding/assets or exact layouts. Preserve Neo's Chameleon Liquid Glass surfaces and Coral Red `#FA2D48` accent. Keep the listening graph style: smooth glowing coral Bezier curve over ambient glow, no outer box, touch-scrubbing tooltips and accessible values. Sticky dashboard header must have an opaque, preblurred-art scrim so scrolling content never overlaps its text. Large Replay title, right-aligned year/All Time glass pill, horizontal month selector; no Dashboard/Highlight Reel toggle pills. Warm coral-to-magenta hero, tall ranked artist portraits, borderless song/album/signature sections, bottom Replay playlist banner. Dashboard quick counts and story totals share the same data truth; sanitize display tags without rewriting stored metadata or grouping identities.

Story uses a per-slide dominant-color mesh with a cached 70dp box-blur snapshot (API29 fallback), never a static identifiable full-screen photograph or per-frame blur. Keep soundtrack continuity. Use invisible tap/swipe navigation plus TalkBack custom actions instead of bottom Previous/Next buttons, and a centered Share pill. Prevent numeric line-height overlap and album shelf clipping. Song previews use frosted circular play/pause controls. Intro may use transform-only kinetic artwork filmstrip/stacked year type; summary may use decorative faded year echoes. Remove Animations disables decorative motion. Now Playing and its static waveform remain unchanged.
