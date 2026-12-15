# Functionality audit and corrective pass

Baseline: `954a9181c65e32c3686b4268040b5ef20e6640a0` (Phase 5; 340 tests). Before implementation inspected playback/controller/queue mutations, radio generation/extension, history recording and reset, recommendation flow and manual refresh, preview cancellation, image/cache ownership, schema and existing tests. The workspace's stale base/index was aligned only after byte-for-byte comparison of every tracked baseline file; no working files were overwritten. Unrelated engineering audit is unchanged.

## Confirmed findings / implementation plan

1. **High — mixed queue wrong-target actions:** persisted local-only queue indexes are passed directly to Media3's stream-inclusive timeline. Move/remove/play can act on another occurrence; shuffle rebuilds from Room and drops streams. Resolve and validate the entire occurrence-preserving local projection, mutate the actual timeline and persist only its local projection. Fail closed on stale projection.
2. **High — radio activation window:** Room session becomes active before the new timeline is installed; service can extend a previous playing queue. Bind items and extension requests to a radio session ID; validate session/queue/playback/sleep/repeat ownership again after the final suspension.
3. **Medium — wall clock accounting:** cumulative measured checkpoints are rejected by updatedAt instead of monotonic listenedMs. Reject genuinely regressive cumulative checkpoints, not valid clock corrections; preserve idempotence and reset epochs.
4. **Medium — false clear-cache success:** clearCache performs no clearing. Clear only the existing Coil image loader caches, keep source artwork/music/temporary edits/downloads/UI snapshots and user data intact, and label result precisely.
5. **Medium — refresh failure recovery:** catch emits empty once and completes recommendation flow; manual refresh conceals failure as zero results. Recover subsequent source updates and surface explicit errors, preserve cancellation and distinguish legitimate zero results.
6. **Cancellation follow-up:** preview timeout handling must not consume parent cancellation.

Affected: PlaybackController/Service, small queue/radio policies, NeoIntelligenceRepository, LibraryViewModel and recommendation/preview helpers, existing image cache/settings action, relevant tests/CI suite manifest and this report. Preserve Room6, all existing migrations, permissions, scanner, controller/service ownership, Liquid Glass and previous consent/reconciliation functionality. Android execution is CI-only; no physical-device claim. No merge/release.
