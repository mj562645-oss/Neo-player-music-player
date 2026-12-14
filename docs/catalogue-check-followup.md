# Follow-up: Apple acceptance probe versus app request window

## Confirmed mismatch

The opt-in CI probe requested only five Apple search results. The app's
`ITunesApi.searchSongs` requests 25. Requiring a known song to appear in a five-row
probe is not equivalent to checking the app's request. The earlier failure proved
HTTP/JSON success with no expected song among those five rows; it did not establish
whether the song was absent from the app-sized response.

## Scoped correction

- The acceptance request now uses the app's 25-song window, with the same fixed
  public search term, `media=music`, `entity=song`, endpoint and title/artist predicate.
- A separate five-result comparison is retained, paced 3.1 seconds before the
  acceptance request. It is diagnostic only: successful comparison data cannot
  make an unsuccessful 25-result request pass.
- Safe evidence includes counts, expected-title/artist counts, matching row ranks,
  and comparison status. It does not echo other song metadata, response bodies,
  URLs, user-library data or exception text.
- A regression test checks the workflow's acceptance limit against the actual
  ITunesApi default. Further tests cover a match beyond position five, wrong-artist
  rows, provider failures, comparison isolation and diagnostic redaction.

24 Python CI-tool tests pass locally. Android tests and the real Apple response
are verified only through CI against the pushed commit; actual results belong in
the handoff. A later passing response alone does not prove why an earlier request
failed: report the observed comparison/ranks, not an assumed ranking explanation.

No application code, catalogue ranking, tag trust thresholds, database or playback
behavior changed. Device airplane-mode/retry behavior, real signing and audio
listening checks remain separate acceptance work.
