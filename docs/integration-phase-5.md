# Phase 5 — integration, performance and UI

## Pre-implementation assessment

Baseline: Phase 4 `0e0c5c3a0207bc6ee774daf85cf37ceba60ad3ec`. Inspected repository ownership, Room6 intelligence queries and mix generation, service measurement/radio/checkpoint loops, selection savers and navigation arguments, playlist preview lifecycle, Now Playing tag hooks, Liquid Glass reduced-motion equalizer and existing tests.

Findings: ten mix generations each reload full library/features/stats; reactive generation can accumulate duplicate history; one-second service loops write checkpoints and poll absent radio; selection membership is linear per row; full source/selected IDs enter saved-state and navigation bundles; playlist preview lacks explicit pending/failure/cancel-on-edit state; inactive equalizer still starts infinite transitions; legacy Now Playing test tag is absent.

Implementation boundary: reuse one Room6/scanner/service/controller/navigation/Liquid Glass system. Batch mix input, coalesce meaningful refreshes, throttle durable playback checkpoints without changing one-second measurement, observe radio activity; token-only transient UI snapshots in bounded app-private cache (not another database); cached selection membership; honest builder loading/error/cancellation and draft restoration; accessibility/test-hook compatibility and reduced-motion work avoidance. Add integration, query-count, large-library and compact/tablet UI tests. No schema or permission change planned. Exact-SHA Android verification stays CI-only. Physical devices, OEM lifecycle, real frame/memory/battery benchmarks and full visual/font matrix remain unverified. Unrelated audit is untouched; no automatic merge or release.
