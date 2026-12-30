# APK download / Huawei Files extraction

The reported screenshot shows Huawei Files browsing inside
`neo-player-debug-apk (7).zip/app/build/outputs/apk/debug/` and displaying
“Extraction error. Please check the files.” when opening the APK. This is an archive/file-manager
error before Neo Player runs, not evidence of a crash in music scanning or Android backup rules.
The exact old download could not be fetched in the sandbox because the artifact's redirected blob
host is unavailable here, so neither corruption nor a Huawei-specific ZIP defect is claimed proven.

## Delivery changes

- CI verifies the built APK's Android signature with SDK `apksigner` before upload.
- `ci/package_apk.py` checks ZIP entry uniqueness/path safety, supported compression, required APK
  entries and every entry's CRC. It rejects truncated/corrupt APKs and missing/ambiguous builds.
- Packaging requires passing tests and verified checkout evidence for the exact producer commit.
- The phone download now has `neo-player-debug.apk` at the ZIP root, alongside `INSTALL.txt`,
  `SHA256SUMS`, `distribution.json` and source/test evidence; no deep `app/build/...` navigation.
- The outer GitHub artifact uses compression level 0 (stored ZIP). The signed APK's bytes are never
  rewritten, recompressed or repacked; its signature remains intact.
- The opt-in existing release-publication job checks the downloaded APK against its producer's size,
  SHA-256 and CRC evidence. It publishes a plain `neo-player-<commit>.apk` and matching `.apk.sha256`
  asset, bypassing phone ZIP extraction altogether. Older assets are not deleted.

## Install on a phone

1. Prefer the exact **plain .apk link** supplied with the verified build. Let the download finish.
2. Open that `.apk` with Android's package installer. Do not extract the APK itself.
3. If Android requests it, allow installation from that browser/Files app only if you trust the build.
   Do not disable system-wide security protections.
4. If using the GitHub artifact ZIP instead, choose **Extract all** into Downloads first, then open
   `neo-player-debug.apk` from the extracted folder (not while browsing the ZIP).
5. Do not rename a `.zip` to `.apk`. Keep roughly 200 MB free for download/extraction/installation.
6. If extraction still fails, remove only the incomplete ZIP/download and download it again. Do not
   uninstall Neo Player, clear its data, or remove your music to resolve a ZIP extraction error.
7. If the Android installer subsequently reports a different error, capture that exact message.
   Signing/version compatibility errors are different from extraction errors; debug and production
   packages/keys are not interchangeable.

## Verification

Thirteen new Python regressions cover flat stored-ZIP round trips, unchanged APK bytes/checksums,
corrupt/truncated payloads, unsafe/duplicate members, unsupported compression, stale staging,
missing/ambiguous APKs and invalid producer/test evidence, plus the workflow packaging contract.
The CI-tool suite has 50 tests; the unchanged Android suite remains 505 tests / 49 suites.
The final response supplies exact-SHA CI, signature/CRC evidence and the plain APK download link.
Physical Huawei Files behavior and installation on the user's phone remain device acceptance.
No app code, Android extraction/backup XML, database schema, permissions or signing configuration
is changed to work around this file-manager problem.
