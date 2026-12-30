# Neo Player

This repository contains two independent applications:

- **Android player** — `app/`, Kotlin/Compose, package `com.neoplayer.app`, Android 10+. The Android source, Room migrations, permanent signing checks and `.github/workflows/android-ci.yml` remain authoritative for APK releases. See `AGENTS.md` and `docs/android-update-signing.md` before changing release behavior.
- **Web/backend project** — `src/`, `server.ts`, `public/`, Vite/React/Express and the root npm manifests. Retained from the replacement `main` history; it is not the Android app's backend and does not replace Android playback or local storage.

## Web checks

Use Node 22.12+ and run `npm ci`, `npm run lint`, then `npm run build`. These checks do not start the server, provision cloud infrastructure or require configuring API credentials. Some optional server features reference external AI services; no keys or cloud configuration were added during this integration. Do not expose or deploy those endpoints without a separate security/configuration review.

## Integration

See `docs/integration/combined-projects.md` for the unrelated-history merge policy. The upstream incomplete backend deployment snippet is preserved as inert documentation, **not** as an enabled GitHub workflow. No backend deployment is configured by this merge.
