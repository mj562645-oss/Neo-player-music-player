# Combining Android and independent web history

The user approved combining the unrelated histories of the published Android branch and replacement `main` (`54b1571`), keeping the released Android app, signing checks and CI authoritative and retaining independent web/backend files without deployment/configuration.

Resolution policy:

- Preserve the Android branch's entire `app/`, Gradle configuration/catalog, schema/tests, signing workflows and Android CI. Do not reintroduce the older `com.example` tree from the replacement history: it would compile a second, incompatible legacy Android application alongside the released `com.neoplayer.app` source.
- Retain the incoming standalone React/Vite/Express sources, assets and npm manifests. They remain separate from the Android app. Root documentation identifies both applications instead of instructing users to configure external AI credentials to build the Android player.
- Keep existing `.env.example` unchanged. Add ignore patterns for web build output, dependencies and local env files so generated artifacts and credentials cannot enter the merge.
- The incoming `.github/workflows/main.yml` contains only a jobs fragment, no workflow trigger, and placeholder SSH deployment. Preserve its exact bytes in `upstream-backend-workflow.yml.disabled` rather than enable it or alter any cloud/secret/server settings. `upstream-web-readme.md` preserves the incoming README for provenance.
- Publication v1.0.1000497 completed before starting this integration. Merge verification must not publish another APK or change production/backend configuration. The saved Replay '26 design is still pending and not represented as implemented.

The integration merge is made only on the existing Arena branch, with both histories as parents. The PR is merged only after checks pass.
