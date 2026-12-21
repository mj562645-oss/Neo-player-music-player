# Optional Neo-int playlist backend

Neo Player uses Neo-int as an optional hosted service for manually requested
playlist previews. Neo-int is a Node/Express server; it is not an on-device
library. The Android app uses the server contract present in `Neo-int/server.ts`:

- `POST /api/playlists/generate`
- Request fields: `prompt`, `libraryTracks`, `tasteProfile`, `maxTracks`
- Response fields: `title`, `description`, `intentProfile`, and
  `sequencedTracks` (`trackId`, `matchScore`, `transitionReason`)
- `POST /api/tagging/identify`
- Tagging request fields: `filename`, embedded title/artist/album/genre/year,
  track number, duration, ISRC, measured audio features, and library context
- Tagging response fields: `suggested`, `provenance`, `confidence`, `reasoning`,
  `duplicateWarning`, `musicBrainzStatus`, and `musicBrainzQuery`

The tagging adapter uses an explicit review diff: it never writes tags or renames
the file itself. Weekly refresh is not called because it can alter an existing
playlist, which this integration must never do.

## Configuration and consent

Set the public service base URL using the Gradle property
`-PneoInt.baseUrl=https://your-host` or the build environment variable
`NEO_INT_BASE_URL`. This URL is configuration, not a credential; the app
rejects non-HTTPS URLs and URL-embedded credentials. No server/provider key is
put in the APK. The Firebase service reads `OPENAI_API_KEY` from Secret Manager; `OPENAI_MODEL` selects the Responses API model. See `services/neo-int/FIREBASE.md` for deployment and remaining Android authentication work.

Connected intelligence is disabled unless the user enables **Connected Neo-int
intelligence** in Settings. If the build has no HTTPS base URL, generation and
tagging remain
offline and the setting is unavailable. Only prompted playlist previews use
the connected adapter; recommendations, discovery, Forgotten Gems, situation
mixes and radio continue using the existing local intelligence.

After opt-in, a preview sends the prompt, up to 80 currently eligible local
track IDs and bounded title/artist/album/genre/mood/situation metadata, favorite
and play-count flags, aggregate measured play/completion/skip/replay counts,
and a small aggregate taste profile. It does not send audio, lyrics, file
paths, content URIs or event-by-event listening history. Network requests and
response bodies are not logged. Disabling consent cancels a pending preview.
Tagging requests send only the current file's filename and bounded embedded
metadata/duration. The Android adapter sends an empty audio-feature object and
an empty library-context array: it does not send lyrics or the user's library.
Connected recommendations are accepted only when their IDs were submitted and
still resolve to accessible local tracks. Saving remains an explicit action
and creates a new playlist; it never replaces an existing playlist.

Invalid, empty, rate-limited, malformed, timed-out or unavailable responses use
the offline provider. The preview identifies whether its result came from
`NEO-INT` or `OFFLINE`; a fallback is not labeled as a backend response.

## Hosting limitation

The current Neo-int server defines no client-authentication contract. The
Android adapter therefore does not invent an authorization header or embed a
shared token. The service must not be exposed as an unrestricted public
endpoint: deploy it privately or add a server-supported authentication and
abuse-control mechanism before public hosting. Once Neo-int defines that
contract, the adapter can add its client authentication without shipping the
Gemini provider key.
