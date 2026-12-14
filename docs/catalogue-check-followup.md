# Follow-up: Apple text-search omissions and artist-ID lookup

## Evidence, not assumed ranking or content-filter explanations

The original CI probe requested five songs, while `ITunesApi.searchSongs` requested
25. Correcting that discrepancy did **not** resolve acceptance:

- Run 49364180774 (`d686d9e`) returned valid five-row and 25-row combined-query
  envelopes without the same-row `Digits` / `Young Thug` identity.
- Run 49365293704 (`3dbb21a`) exercised combined, artist-only and title-only text
  searches at 25 rows. All envelopes validated; none contained the expected pair.
- Run 49367203779 (`cd521b2`) exposed a narrowly scoped public-query identity
  diagnostic: the combined search's title match was a karaoke recording, not the
  expected artist. That temporary metadata diagnostic has been removed.
- Run 49368267285 (`1f17b19`) explicitly included content using `explicit=Yes`.
  It still did not return the expected pair.
- Run 49369217267 (`5118c8f`) compared reversed search terms, 200 combined results,
  the GB storefront, and an album-index query. None verified the expected pair.
- Run 49370398455 (`03bd90c`) compared lowercase/numeric explicit flags, version 2,
  and the song-title index. None verified the pair. However, searching the artist
  index and following a provider-returned artist ID through Apple's official
  `/lookup?entity=song&limit=200` returned the expected pair at song rank 9.

This establishes an observable text-search/artist-lookup discrepancy. It does not
establish Apple's internal indexing cause or justify accepting karaoke, a different
artist, a different expected song, or an arbitrary first artist-index result.

## Application correction

Automatic tag search retains three Apple request slots, the existing shared
3.1-second pacer, 10-second total Apple deadline, cancellation behavior, no HTTP
retries, partial-results warning and Deezer second pass.

1. Run the combined artist/title text search, with the existing 25-result limit.
2. For the artist-only slot, inspect the earlier song rows for the requested artist's
   exact trimmed, case-insensitive name. Require **one distinct, positive artist ID
   across all such rows**, with no missing IDs. When unambiguous, resolve that ID
   using Apple's official artist-song lookup (bounded to 200 songs). Otherwise keep
   the existing 25-result artist text search. No IDs, artist names or songs are
   hardcoded into application code.
3. Run the existing 25-result title-only text search.

This replaces one request rather than adding a fourth or extending provider timeouts.
Manual searches remain manual; they do not infer artist context from a text query.
Lookup count, artist header identity, wrapper types and song identities validate
before any lookup songs are merged. Failed lookup preserves earlier results and
reserves Deezer's independent budget. The existing candidate ranking, metadata
trust thresholds and file-update behavior are unchanged.

## CI parity and acceptance

CI mirrors the same unambiguous-ID selection from the fixed public combined query
and selects the same artist-slot route. It validates lookup envelopes without
silently dropping malformed rows or accepting the artist header as a song. All
three app-response envelopes must validate, and the expected title and artist must
occur **together in one song row** from an app response. The old five-row request is
retained only as a comparison and can never supply an acceptance match.

Evidence records counts, request kind, expected-title/artist counts and matching
song ranks, not response bodies, unrelated song metadata or user-library data.
Temporary exploratory probes have been removed from the final workflow.

The regression manifest now requires at least **132 Android/JVM tests** (13 new
lookup/transport/repository cases). **36 Python CI-tool tests** pass locally,
including selection ambiguity, strict lookup envelopes, wrong-artist rejection,
workflow/app parity and offline SDK failure paths. Android execution and live
acceptance must still be verified on the exact pushed revision; observed run
results belong in the handoff, not assumed from these synthetic tests.

## SDK prefetch

Run 49365293704 stopped at the offline Robolectric SDK prefetch. Detailed remote
logs could not be retrieved, so its precise cause remains unknown. Subsequent CI
runs successfully downloaded and verified the unchanged pinned SDK. The script
now annotates transport/HTTP failures separately from size/SHA-256 mismatches and
never publishes an SDK directory after either failure; offline stub tests cover
both paths and the version-pin guard. No checksum bypass or alternate unverified
SDK was introduced.

No UI, playback, database or user-data migration changes. Device airplane-mode,
retry, seamless playback and real signing acceptance remain separate work.
