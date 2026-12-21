# Neo Intelligence OpenAI service — integration foundation

**Firebase deployment option:** see [FIREBASE.md](FIREBASE.md) for the new authenticated Cloud Functions entry point. The generic operator setup below applies to the standalone server, not Firebase.

Native Neo Player already has a consent-gated Kotlin adapter (`NeoIntBackendProvider`), Settings toggle, playlist preview and reviewed tagging integration. This directory implements the corresponding server contract without replacing Compose UI, Room, playback or the offline engine.

## Implemented

- `POST /api/playlists/generate`: bounded local candidate metadata and aggregate track habits → sequenced, validated local IDs.
- `POST /api/tagging/identify`: filename/embedded metadata → explicitly **unverified** tag suggestions for review. Model confidence is not proof of identity.
- `POST /api/playlists/weekly-refresh`: stateless refresh **proposal**, with added/removed IDs computed by the server, including removed tracks no longer accessible.
- Server-only OpenAI key; configurable model; request/output size bounds, timeout, strict ID/score checks, maximum concurrency and operator quota; no request/body logging.
- No dependencies, audio upload, arbitrary model URL, file modification or playlist database writes.

## Local operator setup

Requires Node 22+. Set these through your hosting provider's secret configuration or private local environment (never commit them):

- `OPENAI_API_KEY`: OpenAI provider credential.
- `OPENAI_MODEL`: an actual model identifier enabled for your OpenAI account. `the previously supplied model alias` from the supplied sample is **not assumed to be an available public API identifier**. This service uses the OpenAI Responses API contract; live API availability has not been tested.
- `NEO_SERVICE_TOKEN`: private operator/gateway bearer token. Never compile this shared token into the Android APK.

Run `npm test` and `npm start` in this directory. Default listening address is loopback port 8080. For a container/private network, explicitly set `HOST=0.0.0.0`. Expose only `/health` for liveness checks; it says nothing about provider configuration/readiness.

Requests require `Authorization: Bearer <operator token>` and JSON content type. Missing token configuration fails closed. Keep provider keys out of URLs, shell history and source files. No `.env` loader is included.

## Hosting/authentication is NOT complete

Do not expose this paid-provider service as an unrestricted public endpoint. TLS, proper per-user authentication, user budgets, distributed rate limiting and deployment secret management are required before commercial use. The in-memory quota is per process and does not replace account-level spend limits.

The existing Android client has no authenticated-session contract and deliberately ships no shared token. It therefore **cannot directly use this protected server yet**. A trusted authenticated gateway/session integration is the next deployment milestone; it must strip incoming operator credentials, validate the user and enforce quotas before forwarding with the private service token. Merely placing a proxy in front is NOT sufficient. Until that integration exists, keep the app's backend URL unset and use offline intelligence. Do not disable this server's authentication to make the client connect.

Once secure access is integrated, configure the app's public HTTPS endpoint with `NEO_INT_BASE_URL` / `-PneoInt.baseUrl=...`; users must opt in to connected intelligence. The Kotlin client already validates responses and falls back to labelled offline results. No cloud call should occur with consent disabled.

## Deliberate limits — not shipped features

- No independent MusicBrainz/ISRC/fingerprint verification here. Android's existing metadata-search flow remains available. This server never calls AI tags verified and clears generated artwork URLs. Unknown identity is unknown; a totally mislabeled recording cannot reliably be identified from filename text alone.
- No new audio analyzer, fingerprinting library, BPM/energy detector or ONNX model. Supplied numeric measurements are optional and must have genuine provenance. Broad output intent ranges describe search constraints, not measured features.
- No weekly Android scheduler, durable managed-playlist settings or automatic replacement of user playlists. This endpoint is a proposal generator, not a scheduler. Future opt-in WorkManager integration needs consent checks, persistence, retries, version/conflict guards and protection of manual edits.
- No live OpenAI call, deployment, production authentication, automatic cloud scheduling or device acceptance was completed in this workspace.

## Validation

`node --test` uses injected fake model responses and a loopback HTTP server: malformed inputs, payload privacy, small libraries, invented/duplicate IDs, invalid scores, weekly deltas, unverified tags/artwork, configuration, authentication and sanitized upstream errors. No actual key or provider is used by tests.
