# Phase 5 — integration, performance and UI

## Pre-implementation assessment

Baseline: Phase 4 `0e0c5c3a0207bc6ee774daf85cf37ceba60ad3ec`. Inspected repository ownership, Room6 intelligence queries and mix generation, service measurement/radio/checkpoint loops, selection savers and navigation arguments, playlist preview lifecycle, Now Playing tag hooks, Liquid Glass reduced-motion equalizer and existing tests.

Findings: ten mix generations each reload full library/features/stats; reactive generation can accumulate duplicate history; one-second service loops write checkpoints and poll absent radio; selection membership is linear per row; full source/selected IDs enter saved-state and navigation bundles; playlist preview lacks explicit pending/failure/cancel-on-edit state; inactive equalizer still starts infinite transitions; legacy Now Playing test tag is absent.

Implementation boundary: reuse one Room6/scanner/service/controller/navigation/Liquid Glass system. Batch mix input, coalesce meaningful refreshes, throttle durable playback checkpoints without changing one-second measurement, observe radio activity; token-only transient UI snapshots in bounded app-private cache (not another database); cached selection membership; honest builder loading/error/cancellation and draft restoration; accessibility/test-hook compatibility and reduced-motion work avoidance. Add integration, query-count, large-library and compact/tablet UI tests. No schema or permission change planned. Exact-SHA Android verification stays CI-only. Physical devices, OEM lifecycle, real frame/memory/battery benchmarks and full visual/font matrix remain unverified. Unrelated audit is untouched; no automatic merge or release.

## Implementation

### Cost and ownership

- One mix batch loads tracks, measured statistics and cached features **once**, merges feature updates in memory, and uses that snapshot for all ten requests. Ranking runs on Default; database work stays on IO. Identical automatic generations do not append duplicate history. Meaningful reactive refreshes coalesce for 250 ms; weekly snapshot ordering/eligibility semantics remain unchanged.
- One-second playback sampling is retained. Resume preference checkpoints and cumulative Room measurement checkpoints are batched to five seconds; play qualification, completion, final outcome, pause and seek boundaries flush immediately. Cumulative totals preserve measurements while the owner is alive; abrupt process kill can lose up to the pending five-second interval. Active-radio state is observed, avoiding idle one-query-per-second polling. Existing service/controller, crossfade, queue and consent ownership remain in place.
- Selection membership is cached as a set. Source-ID lists are materialized when actions open, not on every row composition/playhead update. The shared action host is remembered across unrelated playback-position recompositions.

### Safe state restoration

- Saved selection state and collection navigation now carry small UUID references instead of full ID arrays. The existing app-private cache stores immutable atomic binary snapshots on IO, bounded to 250,000 IDs per list, 64 files and 32 MiB of published cache. It is transient UI state, **not a second database or source of library/playlist/consent truth**.
- Full source order, selected IDs and playlist scope round-trip. In-memory selection retention handles ordinary recreation; a restored reference is not actionable until its full snapshot loads. Missing, corrupt, over-limit or evicted snapshots reset safely and tell the user to reselect/reopen. No partial target or stale prior token is substituted. Reconciliation still drops inaccessible IDs against the current library.
- Unconfirmed device-operation target lists are deliberately ephemeral rather than entering a huge saved-state bundle. Recreation before confirmation cancels that unconfirmed UI; **approved** operations still restore through the Phase 2 durable ledger ID and consent token. No destructive operation is retried or inferred from these cache files.
- Collection routes without a snapshot reference (including obsolete saved navigation) fail to an explanatory empty collection, not another collection's songs. Cache eviction is allowed and no permanent collection data is stored here.

### UI/accessibility refinement

- Offline playlist previews have explicit loading, cancellation-on-edit/dismiss, timeout, error and zero-match states; the newest request wins and only explicit Save changes playlists. Loading disables duplicate requests and save, errors announce through a polite live region, and retry can recover. Draft fields restore without automatic generation, and their lengths are bounded. Saving a generated preview clears any old add-to-playlist picker target.
- Existing scrollable form, adaptive Material/Liquid Glass styling and form-aware floating-pill exclusion are retained. A dark, enlarged-font 840dp tablet qualifier and compact 320dp qualifier are exercised in Compose tests; this is not screenshot/device acceptance for every layout.
- Mix cards put the explanation before the two-line truncation. Idle/reduced-motion equalizer bars no longer instantiate infinite transitions. The existing `now_playing_autofix_button` action remains intact; a legacy `now_playing_more_button` container hook is also discoverable without changing tap-to-fix or long-press options.
- No new icon branding, font replacement, network provider, permission, Room migration or unrelated screen redesign.

## Verification ledger

- Baseline Phase 4: 317 required tests, Room6. Phase 5 manifest now requires **340 tests** across 29 suites: repository 13, transient UI snapshots 6, checkpoint gates 4, preview coordinator 4, builder Compose 7, song-action Compose 12, plus all unchanged regression suites.
- New coverage: one full tracks/stats/features input query per ten-mix batch; duplicate history suppression; unavailable→returning→excluded identity with preserved measured feedback/favourite/playlist; 100,000-ID selection round-trip and sub-1-KiB saved-state parcel; corruption/missing/traversal/over-limit/eviction failures; immutable references; lazy source-ID evaluation; latest-request cancellation/failure/retry/timeout; five-second checkpoint cadence and immediate outcome/boundary flushing; explicit-save/empty/loading/error, restored draft and dark/enlarged-font tablet builder UI.
- Local Python CI tools: **37 passed**. Workflow YAML and all **29** embedded `bash -n` scripts passed. `git diff --check` passed. No local JDK/Gradle/Android execution is claimed.
- Initial `65f4b06` CI run **49546486510** failed compiling a new test that treated the generic Saver result as a list; no tests were executed and it is not counted as passed. The test now checks an explicit `List<*>` cast. Subsequent exact-SHA test/lint/debug/schema/permission/catalogue/R8 results are recorded in the session handoff, not inferred from source inspection.

## Data, permissions and unresolved acceptance

- Room stays **v6** with no entity/schema/manifest/permission changes. Existing non-destructive migration and file consent/reconciliation regressions remain in the required suite. No production key, release publication or automatic merge.
- Cache snapshots can expire or fail to persist if storage is unavailable or process death races publication; restoration then fails closed with feedback. Snapshots above the stated bound remain usable in the current UI but are not promised durable restoration. The cache is not a backup of user playlists.
- Tests assert deterministic structural/query-count/bounds behavior; **no claim of measured frame time, heap, battery, startup-speed improvement, OEM MediaStore/SD/SAF behavior, real Android consent/share receivers, or physical Media3/crossfade/radio lifecycle certification**. Real Android 10/11/13+ and tablet light/dark/font/gesture/screen-reader acceptance remains outstanding. Existing Phase 1–4 physical-device caveats still apply.
- The prior successful Phase 4 CI emitted a non-failing KSP ApplicationManager diagnostic and action deprecation warnings; any recurrence in the final run must be reported rather than described as clean logs.
- Unrelated `docs/engineering-audit-2026-11-29.md` remains untouched and untracked. This phase does not authorize merging or releasing the branch.
