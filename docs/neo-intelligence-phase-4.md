# Phase 4 — Neo Intelligence

## Pre-implementation assessment

Inspected Phase 3 0090883d44bf735c2722e7ac416ce5edfa908915: NeoSonicCurator keyword mixes/classification, EnrichmentRepository curation, Room v5 and migrations, history/track counters, Media3 service callbacks/checkpoints/crossfade, Phase 3 song radio/actions and source collection routes, playlist creation/pickers and automatic mix UI.

Problems: classification fabricates mood for sparse tags via duration/hash; daylist shuffles as fallback; history claims full duration on selection; no measured completion/skip/replay state; same-track repeats can be missed; radio is a fixed metadata-related queue. Existing generated playlist save can replace a user's same-name playlist. Do not relabel these lists AI.

## Implementation boundary

Extend existing Room with additive v5→v6 tables for measured sessions/statistics, optional feature values/provenance, generation snapshots/explanations, radio sessions and analytics-reset epoch. Track actual elapsed playing time in the existing service, not selected position or wall-clock pauses. Idempotent cumulative checkpoints and reset epochs prevent double counting/history resurrection. Keep legacy counters/history intact on migration but do not treat historical claimed duration as measured completion.

One deterministic offline ranker and repository, existing curator compatibility facade, accessible-only outputs, explainable behavior/relationships/features, stable weekly snapshot, forgotten tracks, supported local prompt filters with preview, and bounded radio extension through the existing Media3 owner. Optional cloud provider interface only, not configured or called. Unknown BPM/energy remain null; use only explicit available local tags and clearly labelled metadata mood cues. Preserve Phase 1–3 UI/actions, consent, URI identity and playback ownership.

Affected: Entities/Daos/NeoPlayerDatabase + schema6; new intelligence policy/repository and measured listening tracker/local feature reader; AppContainer; existing curator/enrichment curation delegation; PlaybackService/PlaybackController/PlayerViewModel; LibraryViewModel; existing song/mix/playlist UI and shell; migration/policy/parser/analytics/repository/Compose tests, CI schema/test manifest and this delivery report. No new dangerous permission, network requirement, database, scanner or playback controller.

## Verification plan

Run local Python, YAML/bash syntax and whitespace checks. Android is CI-only: commit actual generated Room schema, verify full exact pushed SHA tests/lint/debug/schema/permissions/catalogue/R8, report executed evidence and limitations. Stop before Phase 5; physical-device lifecycle/crossfade/large-library/UI acceptance remains outstanding.

## Delivered behavior

### Measured listening, privacy and reset

- Existing Media3 service samples monotonic playback, current media position and speed. Pauses, buffering, seek jumps and unrelated/transient items do not become listening time. Coverage is a union of heard intervals, not the furthest seek position. Completion requires 90% unique coverage.
- A play qualifies after 30 seconds or half a short track (at least one second). Manual departure after at least one second and below 80% coverage counts as a skip. Automatic advancement, unavailable-file eviction, error and service stop do not count as deliberate skips. Qualified repeat plays within the running service's 30-minute replay window are recognized, including same-ID automatic loops.
- Room applies cumulative session checkpoints transactionally and idempotently to measured statistics, existing play counters and existing history rows. New history duration is measured; old history is preserved as legacy, not converted to fabricated measured completions. Stats UI explicitly warns about older full-track estimates.
- Reset history clears learned statistics, measured sessions, generation/radio history, existing history and play counters. Favourites/playlists remain. A persisted epoch rejects pre-reset callbacks. Non-behavioural local feature cache remains until library clear.

### Explainable local ranking

- One pure deterministic policy considers favourites, measured completions/replays/skips, related artists/genres, discovery novelty, local seed relationships and artist diversity. Stable ID tie-breaks replace shuffled fallback. Only positive, available, non-excluded library IDs with URIs are candidates; playback still uses existing URI/access preflight. Missing/denied/storage-offline rows are omitted, not deleted.
- Recommended for You, weekly cached Local Discovery, Forgotten Gems (prior interest and at least 30 days absent), and supported metadata mood mixes reuse existing Home/Playlist mix cards and collection browsing/actions. Weekly cache order is retained while inaccessible songs are omitted; empty cold-start libraries do not freeze a week's discovery.
- Feature rows store source signature and provenance. The bounded ID3 reader checks explicit MP3 TBPM tags on qualified playback, reads at most 256 KiB plus header, copies no song file and caches success/absence until source metadata changes. Other formats/unsupported tags have unknown BPM. Mood is a labelled metadata cue. **No waveform beat/energy detector is shipped; energy remains unknown.** Unknown feature values cannot pass requested feature filters.
- Reasons are retained per generated track, visible in mix cards/playlist preview, and available through the shared song action's “Why Neo recommends this”. No remote model, random AI ranking or invented catalogue songs.

### Radio and playlist creation

- Song/artist/album radio begins from shared song actions through the existing playback controller. The Media3 service extends near the queue tail in bounded batches with current feedback, persisted seed and no-repeat window. Song radio starts with the chosen seed. Exhaustion ends honestly; inaccessible seed cannot silently become unrelated radio. New manual playback stops the old radio. Extension checks queue and session identity and respects repeat-one/end-of-track sleep; it does not replace the active item.
- Existing Create Playlist dialog retains manual creation and adds an offline prompt preview. Recognized mood/favourites/discovery/forgotten words and explicit `artist:`, `album:`, `genre:`, `mood:`, `bpm:min-max`, `energy:min-max`, `limit:` filters are supported. Unknown language and invalid ranges are shown as limitations, not guessed. Example: `happy favourites artist:Alice; genre:Pop; limit:20;`.
- Preview shows match count, reasons for the first ten songs, and the explicit count saved. Nothing is saved without the user pressing Save. Generated saves are **new user-owned playlist snapshots**, never replacement by matching name. Normal playlist eligibility/ordered append still applies. Recent generation metadata is visible in the builder; full bounded snapshots/reasons remain in Room.
- `PlaylistIntelligenceProvider` is the provider boundary; only the offline implementation exists. No cloud client, endpoint, key, model download, outgoing local-library request or promise of general-purpose natural-language understanding was added.

## Persistence and scope

Room **5→6** is additive: `listening_stats`, `measured_sessions`, `track_features`, `generation_runs`, `radio_sessions`, `intelligence_state`. Existing tracks, playlists/memberships, lyrics, history, exclusions, file-operation ledger and sync identities are not rebuilt. The committed v6 JSON is actual KSP output recovered from CI, not a hand-authored approximation. Migration chain and unsupported downgrade guards were extended, including direct v5 preservation/reopen coverage.

Bounded storage: 20,000 recent measured checkpoints with 90-day pruning at session end; up to 180 non-discovery generation snapshots plus 12 discovery snapshots; recent inactive radios pruned, each with a 5,000-ID no-repeat window. Aggregated statistics persist until reset. No new manifest/permission change. No merge or release publication. Phase 5 remains unapproved.

## Verification ledger

- Local Python CI-tool suite: **37 passed**. Workflow YAML parsing and all **29** embedded run-script `bash -n` checks passed. `git diff --check` passed. No local Android/JDK/Gradle/device execution is claimed.
- First CI revision `35bae28`: compile failed on duplicate speed callback and nullable reference; corrected, not counted as tests passed.
- Revision `bf95747`, workflow run **49538471408**: **312 tests executed, 3 failures, 0 errors/skips**. All new tracker/ranker/parser/repository/Compose tests passed; failures exposed stale migration-chain/future-version guard expectations and primary-versus-secondary mood precedence. Guard tests updated to v6/future v7; mood precedence fixed rather than weakening its assertion. Actual KSP schema exported in two bounded notices and committed.
- Final exact pushed-SHA CI result is reported in the session handoff after verification. Required manifest now expects **317 tests**: previous 272, migration +1, ListeningTracker 12, NeoIntelligence 19, repository 10, Compose preview 3. Full tests, lint, debug APK, committed-schema parity, permission boundary, live catalogue regression and R8 verification are required before claiming green.

## Limits / remaining device acceptance

- No physical Android/OEM/SD-card/SAF/notification/widget/crossfade/radio-lifecycle run, large-library benchmark or light/dark/tablet/font acceptance matrix was executed here. Robolectric is not device evidence.
- Elapsed/coverage accounting is conservative under delayed callbacks and crossfade overlap. Abrupt process kill can lose the last unpersisted sample; unfinished sessions are not invented as completions/skips. Replay detection's short-term window is in service memory; aggregate counts and qualified sessions are durable, but replay proximity is not reconstructed after process death.
- Candidate availability uses the existing scanner/Room state; filesystem/permission changes can race a snapshot. Existing playback preflight rechecks actual access. A frozen weekly cache may shrink rather than insert new songs midweek. Radio learns between bounded batches, not by rewriting the current queue after every event. Oversized libraries may repeat beyond the bounded no-repeat window; exhausted smaller libraries stop.
- Mood/genre heuristics are not emotion recognition, DSP energy analysis, or a trained/downloaded model. Tempo-tag support is deliberately limited, and unsupported prompt language/features may yield zero matches. No cloud provider is configured.
- Existing required-tag mismatch `now_playing_more_button` versus `now_playing_autofix_button` predates this work and remains noted. Phase 1–3 physical-device limitations remain outstanding. Unrelated `docs/engineering-audit-2026-11-29.md` was not staged or changed.
