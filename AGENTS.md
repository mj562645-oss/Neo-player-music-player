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

Story uses a per-slide dominant-color mesh with a cached 70dp box-blur snapshot (API29 fallback), never a static identifiable full-screen photograph or per-frame blur. Keep soundtrack continuity. Use invisible tap/swipe navigation plus TalkBack custom actions instead of bottom Previous/Next buttons, and a centered Share pill. Prevent numeric line-height overlap and album shelf clipping. Song previews use frosted circular play/pause controls. Intro may use transform-only kinetic artwork filmstrip/stacked year type; summary may use decorative faded year echoes. Remove Animations disables decorative motion. These Replay changes do not independently authorize unrelated playback changes; the newer Now Playing brief below explicitly authorizes that redesign. The static waveform requirement remains in force.

# Now Playing, library and lyric sharing — updated user brief

The user's newer full-bleed Now Playing reference supersedes the earlier instruction to leave the Now Playing design unchanged. Preserve playback behavior, audio focus/call/recording safeguards, seeking, data and light/dark adaptive layouts. Keep the waveform static and interactive. Use original Neo rounded vectors inspired by thick 1.8–2dp strokes, not proprietary SF Symbols files, Apple branding or copied assets. Keep Coral Red `#FA2D48` and Neo Liquid Glass.

Follow `docs/now-playing-library-lyrics-design-brief.md` for the full standing specification: full-bleed artwork dissolve with a 50dp feather and no raw MP3 badge; borderless transport and icon-only utilities; shared borderless list rows; inline glass search, sticky library headers and alphabetical index; compact profile edit control and cleaned display metadata; lyric-control visibility and responsive panes; consecutive-line lyric selection and 1080×1920 image sharing.

Song Options: **Remove from Neo** uses an original minus-circle glyph tinted `#FA2D48`. Hide actions that apply only to one track when multiple songs are selected. Do not hide supported bulk actions or change remove-versus-file-delete semantics merely to restyle them. Retain destructive confirmations and selection behavior. The subsequently supplied multi-select PDF resolves the `.up)` fragment as the share-up glyph for Share Audio File. Follow `docs/multiselect-liquid-glass-spec.md` for the complete selection and essential More-sheet specification.

This section records design requirements, not completed implementation or release authorization. Retain accessible labels despite icon-only visuals, at least 48dp interaction targets around compact controls, scalable text, RTL support and contrast-safe light counterparts. Never claim device performance or sharing interoperability without verification.


# Shared multi-select interaction specification

Long-pressing a track row selects that track immediately with a light haptic; overflow still opens options. Preserve stable collection order, selected IDs, playlist provenance, reconciliation and saved-state snapshots. Selection is an explicit exception to the ordinary ambient browse background: use a black/white base while selecting. During selection use a frosted Select All/Deselect All — N Selected — Done header and circular 22dp Coral Red checkboxes in borderless rows. Replace (do not stack with) the mini-player/navigation dock with five actions: Play Next, Playlist, Favorite, Delete and More. Empty selections cannot dispatch actions; mixed favourites become all-favourite, all-favourite becomes none. Delete must retain confirmation/consent, never execute on the first dock tap.

More uses a sanitized single-track/stacked multi-track summary and essential grouped actions only, with right-aligned original rounded glyphs. Exclude actions already on the selection dock; hide artist/album/edit/fix/lyric-share single-track tools for bulk selections. Keep Add to Queue and supported Share Audio/Remove operations scoped to ordered selected IDs. Retain contextual Remove from Playlist separately from Remove from Neo. Details and capability limits live in `docs/multiselect-liquid-glass-spec.md`; real blur must not be claimed on unsupported Android versions or where the existing backdrop provider only samples ambient art.

# Editorial headers and actual refraction

Follow `docs/editorial-refraction-spec.md` alongside the standing briefs. The latest user explicitly requires **real spatial backdrop refraction**, not just blur/tint/specular rims: 24dp anchored popover, 28dp blur, 58dp raised pressed lens. Use a separate source layer (never recursive self-capture), keep menu text sharp and document unsupported-platform fallbacks. Playlist/album art covers the upper 52% with 65dp dissolve; Now Playing uses a 50dp feather, borderless transport and icon-only lyrics/EQ/queue/output. Preserve static waveform, real action capabilities and destructive confirmations.

# Latest Replay and Now Playing decision

The user withdrew the merge request: do not merge PR #2 without renewed approval. Follow `docs/replay-26-editorial-update.md` for the new complete Replay editorial/control-free/artwork/metadata contract. Restore v1.0.1000489's Now Playing layout/artwork/transport, **retaining the redesign's original rounded Neo star/sparkles and icon-only lyrics/EQ/queue/audio-output idea**. Playlist/Album editorial popovers remain. The new Replay contract is pending implementation, not a claim that existing Replay satisfies it.

# Latest matte surface / overlay master

Follow `docs/native-surface-overlay-design.md` as the latest additive design contract. It explicitly replaces ambient-photo browse roots with matte black/white content canvases **while retaining album-art glimpses in artwork-led/editorial areas**, replaces Now Playing discs/pills with borderless glyphs, and requests three native overlay families and grouped Tag Studio forms. Respect status-bar exclusion,48dp targets,200% text, exact sanitized A–Z# sorting without article stripping, confirmation/consent and unchanged file/playback ownership. The doc marks remaining universal adoption and device checks; do not imply full completion from shared-scaffold changes. No new publication/merge authorization.
