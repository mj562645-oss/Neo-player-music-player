# Phase 4 — tag catalogue reliability (P1-5)

## Scope

Apple Music's iTunes search remains the default metadata/tag source; Deezer is the
second pass. This phase fixes the tag-fixer failure path, not the separate Deezer
online-preview/discovery catalogue. Local data, schemas, playback and tag-write
trust thresholds are unchanged. No credentials or new dependencies are added.

## Changes

- Interactive tag searches return candidates **and** provider failures. A valid
  empty response is distinct from unreachable, timeout, HTTP refusal, throttling,
  malformed/empty JSON, and partial results. Successful fallback candidates remain
  selectable even if the primary provider failed.
- Missing required result arrays and provider error envelopes are no longer
  silently decoded as empty success. Apple optional metadata fields remain optional.
  Present Apple resultCount must agree with the returned array; result rows must
  contain a title and artist. Error messages never echo raw bodies, queries, URLs
  or exception text.
- Apple queries are merged before Deezer queries. This preserves Apple metadata
  even when a duplicate Deezer row was found by an earlier query. Existing title,
  artist and duration scoring and the titleMatches/62-point trust gate are retained.
- At most three unique trimmed queries per search. Apple has a 10-second budget,
  including its shared 3.1-second pacing, followed by a separate six-second Deezer
  budget. Earlier successes survive a later query failure/timeout. A failed provider
  is not retried for each remaining query; no automatic HTTP 403/429 retry loop.
- Apple pacing now uses monotonic time. Cancellation propagates through the mutex,
  delays and Retrofit suspend calls instead of becoming an empty result. A slow
  Apple request cannot consume Deezer's reserved fallback budget.
- The matcher sheet retains a visible provider-status notice, including partial
  search warnings. Only a complete empty search is labelled no matches. A newer
  matcher/diff search cancels its predecessor; closing the sheet clears/cancels
  owned search state and stale completions cannot clear the new spinner.
- One-tap Fix and enrichment preview report catalogue problems instead of claiming
  no confident match when the search failed. They reuse the same ranked candidates
  for the suggestion instead of issuing a second identical catalogue lookup.
- Fix All retains per-song fallback and now reports how many catalogue lookups were
  incomplete, rather than silently counting provider failures as ordinary misses.
- The existing list-only search method remains a documented best-effort compatibility
  API for noninteractive metadata consumers. It does not provide failure diagnostics;
  interactive fix paths use the report API.

## Verification

26 new automated tests:

- TagCatalogLookupTest (12): true empty success, provider order/query bounds, offline
  and partial results, per-provider deadlines, external cancellation, serial pacing,
  failed/cancelled waiters and timeout message classification.
- TagCatalogTransportTest (9): actual Retrofit/Moshi conversion with interceptor-served
  JSON (no live network), song field mapping, request encoding/music/song parameters,
  optional metadata, missing/null/wrong-type arrays, HTML/empty bodies, count/identity
  validation, HTTP 429/403/503 without repeated calls, Deezer error envelopes and fallback.
- TagCandidateSearchTest (5, Robolectric): repository mapping of a known-song-shaped
  fixture to an Apple Music candidate, cover upgrade, scoring/trust gate, Apple dedupe
  priority, partial Deezer fallback and offline versus genuine empty outcomes.

`app/src/test/resources/catalog/apple-song.json` is **synthetic test data**, not a
captured or verified live Apple response. Its numeric IDs and album are fixtures.
Existing test tags are preserved. Full CI evidence and exact SHA are reported in the
phase handoff; no device or live-provider success is inferred from fixture tests.

## Remaining live/device acceptance check

The sandbox's network allowlist does not permit itunes.apple.com or api.deezer.com.
An opt-in `verify_catalog=true` workflow-dispatch input now runs a live Apple song
query from GitHub's runner, validating HTTP status, the response envelope and a known
title/artist. It uses no checkout or credentials, does not retry throttled requests,
and does not make normal CI depend on a public catalogue. Its actual result is reported
in the phase handoff; fixture tests alone do not establish live access. A passing
API check still does not establish Android device reachability or UI behavior.

On a device with internet access:

1. Search `Young Thug Digits` in Song Fixer. Confirm at least one Apple Music candidate
   with correct metadata; provider availability/region can affect the returned edition.
2. Enable airplane mode and repeat. Confirm a persistent catalogue-unreachable notice,
   not a no-match claim, with the spinner stopping and manual retry still available.
3. Restore connectivity and retry. Confirm valid candidates replace the warning.
4. Use a nonsense query with both providers reachable. Confirm genuine empty/no-match
   wording instead of a network failure. Check partial fallback on a provider outage.
5. Rapidly change searches, switch tracks or close the sheet while a lookup is pending;
   no stale candidates or stuck spinner. Check single Fix and Fix All error messages.

No live-provider, emulator interaction, or real-device results were fabricated.
