# Neo Replay — implementation pass, not a release

## Implemented in this pass

- Room v8 additive `play_events` ledger, timestamp/track indexes, snapshot metadata and nullable release-year/playlist provenance. No foreign-key deletion cascade. IDs use the existing monotonic listening-history IDs.
- v7→v8 migration copies retained listening history without inventing historical release years or playlist origins. Older missing events cannot be recovered. Legacy listening times retain their original estimation limitations.
- Existing measured-session transaction writes/upgrades a single event after qualification. Duplicate/stale checkpoints cannot add plays or reduce measured time. Preview decks do not write events. Reset Learning/History clears the ledger in the existing reset transaction.
- DAO window queries, totals, first event, and top-20 songs/artists/albums/genres/playlists. Windows are half-open epoch-millisecond ranges, allowing timezone-correct caller boundaries. Song/playlist aggregate names are IDs for caller resolution.
- Pure analytics with local-time Monthly / Yearly / All Time filtering, unique counts, intro track for selected year, peak hour/day/month, typed top-20 ranks, per-item month receipts, dominant five-year release span, transparent Sound Status / mood-environment heuristics and previous-year/same-month comparison.
- Album eligibility is ≥15 plays or ≥70% of *known local album tracks*, grouped by album and artist. It cannot establish complete commercial album coverage from incomplete offline metadata. Playlist eligibility requires explicit playlist provenance and ≥5 plays; library membership alone is never treated as provenance.
- Dashboard uses the durable ledger, not the older 5,000-row UI observation. Added inspection-only receipt sheet, listening signature and Time Machine, plus dashboard/reel navigation.
- Vertical story pager, non-bouncy low-stiffness snapping and settled-page haptics. Removed conflicting vertical dismiss gesture; close/back still dismiss. Nested scrolling remains for large text. Existing hold/mute/lifecycle/15-second offline hook clips, dual-deck transitions and guarded main-session restoration remain in place.
- `NeoVisualTier` API capability helper: 29–30 Standard, 31–32 Enhanced, ≥33 Liquid Glass ceiling. No minimum-SDK increase. Standard/reduced-effects mesh is static with radial feathering and no hardware blur; Enhanced/Liquid ceilings use Compose's API-31+ RenderEffect blur for the mesh.
- Intro quality notice, Appearance Visual Quality label and existing persisted reduced-motion setting exposed as Reduce Effects. This intentionally shares the existing preference rather than creating a competing motion policy. Reduced Effects stops Replay ambient motion/mesh blur; it does not yet disable every existing app-wide glass blur.
- Standard cards use an 85%-alpha fallback; Replay panels request 0.5dp specular borders. Existing theme and artwork palette infrastructure is retained.

## Verification completed locally

`python3 -m unittest discover -s ci/tests -q`: **84 passed** (including seven new executable SQLite tests).

SQLite tests execute the actual migration and DAO query strings against the committed v7 schema: preserved snapshots, monotonic duration, half-open windows, aggregate query syntax, explicit playlist thresholds, retention after history/library deletion and explicit reset.

`git diff --check`: passed.

Added 14 analytics/tier/qualification JUnit tests, three measured-repository ledger tests and one migration test; registered minimum suite sizes. Updated short-track qualification and dashboard period tests. **These Kotlin/Compose/Room tests have not run in this workspace.** No Java, Gradle executable/wrapper or Android SDK is installed here.

## Build gate still pending

Room's actual **KSP-generated v8 schema JSON** must be exported by an Android build and reviewed/committed. It has deliberately not been hand-authored. CI's schema checkpoint now requires v8 and will fail closed until that compiler output is committed. Compile, full Kotlin/Robolectric suite, lint and migration validation are mandatory before any release. The previously published release's test evidence does not apply to these edits.

## Not implemented / not claimed complete

- Actual spherical 360° panorama renderer, gyro/touch controls, lifecycle/sensor handling and tier-dependent texture loading.
- AGSL progressive blur/refraction and truly audio-reactive plaques. `LIQUID_GLASS` is a capability ceiling, **not proof those effects have been rendered**. Existing uniform blur is not advertised here as progressive blur.
- Playlist-page origin propagation through queue/session persistence. New local events currently have `playlistId = null`, so playlist ranks remain empty until that provenance is wired. Do not backfill from current playlist membership.
- YouTube provenance/playback integration; the ledger models its source string, but the existing measured writer records local tracks only. No cloud services or protected-media integrations were added.
- Replacing every older summary block with the new eligibility-aware ranks (the receipt rankings are the new canonical engine). Older top album display may differ from the eligible receipt list.
- Live auto-refresh of saved Top Songs playlists. The expanded request has now been received: `neo-replay-acceptance-plan.md` records all nine story cards. A Top Songs of [Year/Month/All Time] Save to Playlists shortcut now saves a ranked user-owned snapshot transactionally, revalidates available tracks and never overwrites an existing same-title playlist. Playback/shuffle shortcuts remain available. Saved snapshots are not silently regenerated.
- Dedicated new cinematic share templates, full spatial scenes, device-specific shader/performance/battery tests, and verification against every commercial service's 2026 feature inventory.
- Performance review for very large retained ledgers: analytics currently materialize the selected history for UI processing; move aggregation off the UI thread/page queries before claiming sustained 60fps on large libraries.

## Device acceptance still required

API 29/30 translucent fallback; API 31/32 blur; API 33+ effects; light/dark contrast; portrait/tablet/landscape/large text; nested story scroll vs pager gestures; audio-focus/call/recording interruptions; preview audibility and codec boundaries; history reset during active playback; battery/reduced-effects behavior. No APK was published from this pass.

## Expanded-spec follow-up

The full nine-card specification is now tracked in `neo-replay-acceptance-plan.md`. Added the named Top Songs save shortcut and two additional regression tests (not executed locally). Existing Stats navigation launches Replay; dashboard → Top Songs card → Save to Playlists saves a snapshot visible under Playlists. No additional release/build claims are made.
