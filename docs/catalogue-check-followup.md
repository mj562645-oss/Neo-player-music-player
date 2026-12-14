# Follow-up: Apple acceptance probe versus app request window

## Confirmed mismatch

The opt-in CI probe requested only five Apple search results. The app's
`ITunesApi.searchSongs` requests 25. Requiring a known song to appear in a five-row
probe is not equivalent to checking the app's request. The earlier failure proved
HTTP/JSON success with no expected song among those five rows; it did not establish
whether the song was absent from the app-sized response.

## Follow-up evidence

The first parity correction (25 rows for the combined query) was exercised in run
49364180774 on d686d9e. Apple returned valid 5-row and 25-row envelopes, but neither
verified the expected song. Widening the result window alone was therefore not a
sufficient fix. The original five-row response had zero expected-title matches and
three expected-artist matches; that is not evidence of a transport outage.

The app also uses artist-only and title-only alternatives. The probe had never
exercised those, so acceptance now mirrors that **fixed three-query strategy**.

## Scoped correction

- Acceptance uses all three app queries at 25 rows: `Young Thug Digits`, `Young Thug`,
  and `Digits`, with the same `media=music`, `entity=song`, endpoint and title/artist
  predicate. Every app-query envelope must validate, and the expected title and artist
  must occur together in a row from at least one of those responses. This is not an
  open-ended query/retry loop or an alternative expected song.
- A separate five-result comparison is retained, paced 3.1 seconds before the
  acceptance request. It is diagnostic only: successful comparison data cannot
  make an unsuccessful app-query sequence pass.
- Safe evidence includes counts, expected-title/artist counts, matching row ranks,
  query identity labels, and comparison status. It does not echo other song metadata, response bodies,
  URLs, user-library data or exception text.
- A regression test checks the workflow's acceptance limit against the actual
  ITunesApi default. Further tests cover a match beyond position five, wrong-artist
  rows, provider failures, comparison isolation and diagnostic redaction.

27 Python CI-tool tests pass locally, including artist/title fallback verification
and rejection of invalid envelopes even when another query matches. Android tests and the real Apple response
are verified only through CI against the pushed commit; actual results belong in
the handoff. A later passing response alone does not prove why an earlier request
failed: report the observed comparison/ranks, not an assumed ranking explanation.

No application code, catalogue ranking, tag trust thresholds, database or playback
behavior changed. Device airplane-mode/retry behavior, real signing and audio
listening checks remain separate acceptance work.
