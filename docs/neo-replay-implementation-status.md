# Neo Replay — current implementation status

## Implemented source

The initial foundation has been extended into the nine-card experience. See `replay-playlist-completion.md` for the complete current flow, files, UI launch instructions and rendering limitations; `neo-replay-acceptance-plan.md` remains the expanded acceptance checklist.

- Additive Room v8 PlayEvent ledger, retained-history migration, explicit reset and idempotent measured-session updates. Qualification is at least thirty seconds or half of a known track duration, including short/odd-duration tracks.
- Monthly/Yearly/All Time dashboard, canonical top-20 eligible ranks, exact monthly receipts, unique counts, first track, rhythm metrics, release-era and mood/status heuristics, previous-year comparison and multi-year timeline. No fabricated history, demographics or global rankings.
- Dashboard aggregation off main; explicit playlist-page origin through queue metadata/restoration and measured sessions. Legacy origin/year metadata remains unknown. No protected-media or new YouTube playback integration.
- Nine vertical story cards; interactive genre and perspective cover previews; artist trading cards and race; local panoramic scene with sensor/touch cleanup and measured PCM-reactive plaques; high-resolution composable summary/card sharing.
- Named Top Songs snapshot save, plus full-screen manual playlist creation with searchable multi-selection, preselected context songs, transactionally revalidated inserts, cancellation and retry.
- API capability tier, Standard translucent/static fallback, Enhanced uniform mesh blur and API 33 progressive mesh blur/refraction. Reduce Effects suppresses Replay mesh, gyro and plaque motion. This is not a claim of arbitrary-window refraction or a photographic spherical panorama.
- Existing preview handoff, same-track continuity, rapid-transition cancellation and call/audio-focus protections remain in place. The static playback waveform is unchanged.

## Verification

- `python3 -m unittest discover -s ci/tests -q`: **84 passing**.
- `git diff --check`: passed before the implementation commit.
- Kotlin/Compose tests registered for analytics, migration, measured persistence, lyrics, manual song selection, PCM pass-through/reactivity and session provenance.
- Remote Android toolchain validation is in progress. Initial verification dispatch stopped before compilation because the persistent debug update-signing secret was absent. A non-publishing dispatch using the workflow's existing test-only debug mode was then started. Production signing identity and publication gates are unchanged. No random key is being published as an update.
- Actual compiler-generated Room v8 JSON is committed and passes the schema checkpoint. Android compilation passes. The 830-test run at 8938425 passed 829 tests; the remaining word-wrap assertion used Robolectric legacy one-pixel glyph metrics. Native text rendering is enabled for the follow-up visual run. Full test/lint/signing results must be recorded after remote completion; historical release tests do not validate this source.

## Remaining acceptance / deliberate scope boundaries

Device validation is still required for API 29/30 performance and battery, API 31/32 blur, API 33 shader support, artwork-adaptive contrast, sensor orientation and scene framing, phone/tablet/landscape/large text, nested page/deck/scene gestures, share bitmap appearance and audio focus/codec-loop behavior. 60fps has not been measured. Saved Top Songs lists are user-owned snapshots, not background-overwritten playlists. Image sharing exists; video encoding does not. Missing historical listening cannot be recovered. No new release has been published from this implementation pass.
