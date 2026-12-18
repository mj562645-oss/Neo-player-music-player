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

## Additional confirmed findings

- **Async metadata race:** controller row lookup can finish after another track/URI or controller is current and publish a stale title/artwork. Identity and request revision are now rechecked after IO; latest tag refresh wins even for the same ID/URI or when a controller omits local configuration.
- **Failed connection latch:** non-null completed/failed controllerFuture prevented later connect attempts. Live/pending connections remain single-owner, while failed/disconnected attempts may retry; stale future completions are ignored and failed connection gets an error message.
- **Retained mix eligibility:** failure recovery must not preserve access to missing/excluded IDs. Last good selections are reconciled immediately against current eligible rows, preserving order and refreshing current metadata/URI while removing unavailable reasons/rows.

## Corrective behavior

- Local queue commands resolve the complete local occurrence projection before touching Media3. Duplicate occurrences stay ordered; stale projection fails closed with retry feedback. Stream-only playback now empties old durable local rows rather than leaving a previous queue to reappear. Empty play requests do not cancel radio. Shuffle uses in-place upcoming moves, never rebuilding current playback from local-only rows; current stream/decoder/position and other stream occurrences remain intact.
- Radio MediaItems carry a session ownership token. Service extensions are restricted to the installed session, repository extension rejects obsolete requester IDs, and the final queue/session/playing/repeat/sleep checks run after the final IO suspension. URI refresh preserves ownership. Paused restoration reattaches radio only for an exact generated-prefix match; edited, expired-window or mismatched queues resume as ordinary queues, never silently acquire another session.
- Session stale detection uses cumulative listenedMs rather than a potentially backward-corrected wall clock. Finished-token idempotence and reset epochs remain unchanged; new history rows are still measured rather than legacy estimates.
- Recommendations retain good results through generator errors and retry on source/manual refresh, without swallowing cancellation or collector failures. Manual refresh uses the same feed owner and reports genuine success/zero/error rather than starting a duplicate generator and disguising errors. Retained results are separately reconciled against current accessibility, even while generation fails.
- Settings now explicitly says **Clear Image Cache**, and clears the app's existing Coil memory/disk caches on IO. It does not remove source artwork referenced by Room or recursively delete app cacheDir, which may hold live downloads, edits, exports or transient UI snapshots. Failures are reported as failures.
- Preview's own timeout remains visible, but a parent's timeout/cancellation is propagated instead of turned into a fabricated local timeout error.

## Verification plan and evidence

- Required manifest: **364 tests / 32 suites** (previous 340 plus repository +3, intelligence availability +2, preview cancellation +1, queue/radio/connection/identity policy 13, recovering-flow 4, image-cache clearing 1).
- Coverage includes duplicate/mixed queue mapping and stale mismatch, stream-preserving upcoming moves, radio installed/stale session guard plus late pause/sleep/repeat/queue edits, prefix restoration, retry policy, stale metadata identity, forward/backward clock corrections, repository session ownership, retained-mix accessibility/metadata, refresh failure→recovery, cancellation/collector propagation, genuine empty results, and actual Coil memory eviction while active app/source files remain untouched.
- Local CI-tool Python suite: **37 passed**. Workflow YAML parsed and all **29** run scripts passed `bash -n` after installing the local-only PyYAML helper. Whitespace validation passed. No local JDK/Gradle/Android/device execution claimed. Android tests, lint, debug APK, Room6 schema parity, permissions, catalogue and R8/signature are verified by exact pushed SHA in the session handoff.

## Boundaries / unresolved evidence

No entity, Room schema, migration, manifest or permission change. Existing Phase 1–5 regressions remain mandatory. No production release/signing or automatic merge. Source artwork, music, playlists, favourites, exclusions, history and pending consent ledger are not cleared by image-cache cleanup.

This is a targeted source/automated-regression audit, not proof that every possible app path is error-free. No physical Android 10/11/13+, OEM/SD/SAF/consent/share receiver, real network/player decoder, process-death radio session, controller reconnect or crossfade gesture run was available. Queue/radio command policies are automated regressions, not end-to-end audio/device certification. A mismatched or rolling-window-truncated restored radio queue deliberately resumes without extension; the user can restart radio. Existing toolchain KSP diagnostic/action deprecation warnings must be reported if they recur despite green jobs. Performance and full visual/accessibility matrices remain unmeasured. The unrelated earlier engineering audit remains untouched.
