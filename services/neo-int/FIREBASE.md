# Firebase deployment (not deployed yet)

## What this adds

`firebase.json` deploys `neoInt`, a second-generation HTTP Cloud Function in `us-central1`, using Node 22. The native Android design and package ID remain unchanged.

The gateway verifies BOTH Firebase Authentication ID tokens (including revocation checks) and Firebase App Check tokens before calling OpenAI. A Firestore transaction enforces attempt limits: 5/user/minute, 50/user/day and 500/project/day (UTC buckets). Limits are deliberately conservative starting values, not a billing guarantee. Function instances are bounded to 2 with concurrency 4 each. All failures in authentication/quota storage fail closed.

The OpenAI key lives in Secret Manager. A random internal operator token only exists inside each function instance; Android never receives it. Do not configure `NEO_SERVICE_TOKEN` for this deployment.

The root Firestore rules deny direct client access. Admin SDK calls use the function service account. **If deploying into a project with existing Firestore collections, merge/review rules first rather than replacing unrelated app rules.** No mobile client should read `_neoIntQuota`.

## Owner setup

The repository default project is `neo-player-android` in `.firebaserc`, as supplied by the owner. This is configuration only: project existence, ownership, billing and service activation have not been verified from this workspace.

Use a Firebase project you control with Cloud Functions/Secret Manager/Firestore enabled and billing configured as required by Firebase. Configure budget alerts, OpenAI provider quotas and monitoring; alerts alone do not cap spend. Enable only the Authentication providers needed by your app. Register the release Android application `com.neoplayer.app` and configure App Check (e.g. Play Integrity for distributed Android builds). Use restricted debug App Check tokens only for local testing, never ship debug enforcement bypasses.

From an authenticated developer computer at the repository root:

```sh
npm ci --prefix services/neo-int
npm test --prefix services/neo-int
firebase functions:secrets:set OPENAI_API_KEY --project neo-player-android
firebase deploy --only functions:neo-int --project neo-player-android
```

Install the Firebase CLI separately if needed. CLI authentication and your OpenAI secret must be entered privately on your own computer/provider console, never pasted into chat or committed. Deployment asks for `OPENAI_MODEL`; enter a real API model ID available to your project. No alias such as `the previously supplied model alias` is assumed.

Create the default Firestore database if not already present. Review and deploy the supplied deny-client rules (only safe without merging if this is a dedicated backend project):

```sh
firebase deploy --only firestore:rules --project neo-player-android
```

Enable a Firestore TTL policy on collection group `_neoIntQuota`, field `expiresAt`, to prune expired counters. Until TTL is configured, enforcement works but documents accumulate. Counter document names contain a hash of the authenticated UID, not the raw UID; treat them as pseudonymous user data in privacy/retention documentation. Firestore/Functions logs may contain platform request metadata; bodies are not logged by this implementation.

Pinning `@firebase/util` to 1.13.0 preserves compatibility with Node 22; the resolved newer util release requires Node 24. Dependencies are locked. Re-evaluate the override on upgrades. Current local npm audit reports zero known vulnerabilities; this is not a security certification.

## Request contract

Use the deployed function URL printed by Firebase, followed by:

- `/api/tagging/identify`
- `/api/playlists/generate`
- `/api/playlists/weekly-refresh`

Headers:

```
Authorization: Bearer <fresh Firebase Authentication ID token>
X-Firebase-AppCheck: <fresh App Check token>
Content-Type: application/json
```

These are user/app tokens, NOT OpenAI keys or shared hardcoded service passwords. The Kotlin client's configured base URL would be the function root (ending in `/neoInt` on the traditional Functions URL), because it appends `/api/...` itself. No Firebase Hosting rewrite is required for this native-app API.

## Remaining Android work / live status

The current `NeoIntBackendProvider` does NOT yet obtain or send Firebase Auth/App Check tokens. **Do not enable the deployed URL in a public APK until this client work is added.** It will receive 401 and fall back offline, by design. Next step requires your Firebase project configuration and an agreed sign-in flow; no user account, project ID, Firebase app ID or live endpoint has been invented.

After registering Android in your project, provide its Firebase client configuration through the normal project setup, configure release signing certificate fingerprints with the chosen Firebase providers, then integrate consent-aware sign-in and automatic token refresh. User approval of data sharing must still be separate from sign-in. Disabling connected intelligence must cancel outgoing requests. The server is not a weekly scheduler and never mutates a user's playlists.

Test with Firebase emulators/a dedicated test project, then verify real Authentication, App Check, Firestore concurrency/quota enforcement, provider access, 401/429/offline fallback and release Android clients. Existing unit tests mock Firebase verification; no deployment, real credentials, live OpenAI call or emulator validation was performed here.

## Provider switch

The active backend now uses OpenAI, not Gemini. Set `OPENAI_API_KEY` in Secret Manager and choose `OPENAI_MODEL` during deployment (a model available to your OpenAI project that supports the Responses API and JSON-object output). An existing `GEMINI_API_KEY` secret is not used by this function. Do not delete unrelated project secrets. Redeploy to apply this provider change.

Requests set `store: false`; this disables Responses application-state storage, but does not promise zero provider retention or override provider abuse-monitoring policies. Consent/privacy text must identify OpenAI as the external processor. OpenAI API billing is separate from ChatGPT subscriptions.
