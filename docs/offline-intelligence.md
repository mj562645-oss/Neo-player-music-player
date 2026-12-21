# Neo Intelligence is offline-only

Cloud AI was removed at the owner's request to avoid API/hosting costs. OpenAI/Gemini backend service code, Firebase deployment/client configuration, connected-provider settings, network adapters and the cloud-only review controls were removed. No private API keys are needed by the offline intelligence engine.

Retained: on-device recommendations, measured listening preferences, local playlist prompt filters and situation matching, weekly local discovery cache, playlist previews and explicit saves, local radio, existing metadata search/tag editing, the existing UI, and stable signing/package configuration. No Room migration, history reset, file deletion, playlist deletion or DataStore clearing was introduced. Old unused connected-consent preference values do not trigger requests.

Offline intelligence uses deterministic rules and available metadata/cached lyrics; it is not a general-purpose language model or recording-recognition service. Unknown BPM/energy remain unknown. Existing optional metadata/lyrics/catalogue requests are separate from paid cloud AI and were not disabled by this change.

## Stop any external charges separately

Removing repository code does NOT delete deployed resources, revoke keys or disable billing. No cloud deletion was performed by this agent. If the owner previously created these resources:

1. In Firebase/Google Cloud project `neo-player-android`, delete the `neoInt` deployed function if present, and inspect Cloud Run/Functions for related deployments. Do not delete unrelated apps or databases.
2. Remove any schedules created for this service, if any. This repository did not deploy a weekly cloud scheduler.
3. In Secret Manager, delete unused `OPENAI_API_KEY` / `GEMINI_API_KEY` secrets or their enabled versions after confirming no other application uses them; stored secrets may have costs.
4. Revoke unused provider API keys in the OpenAI/Google AI provider consoles. Deleting a Secret Manager copy does not revoke the provider key.
5. Inspect Firebase/Google Cloud billing reports and remaining Firestore, logs, build images/artifacts or other resources. Deleting a function does not necessarily delete all supporting resources. Avoid disabling project billing if other applications depend on it.

Keep the permanent Android keystore and GitHub signing secrets. They are required for future APK updates and are unrelated to paid AI access.
