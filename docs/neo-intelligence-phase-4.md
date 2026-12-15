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
