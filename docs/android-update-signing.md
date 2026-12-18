# Reliable Neo Player debug updates

## Status and limitation
The pipeline now has safeguards for one permanent debug signing identity, monotonically increasing version codes, verified APK identity evidence, and a non-rotating update channel. **A repository owner still needs to configure the signing secrets before an update-safe APK can be published.** The Arena GitHub integration returned HTTP 403 (Actions secrets not accessible), so no permanent key was created or uploaded during this change.

No reusable debug keystore was found in the repository/history inspected. Previous CI builds generated fresh keys on disposable runners. An APK contains the public certificate, not the private signing key; its private key cannot be recovered from the APK. A new permanent key fixes FUTURE updates but cannot update an old install signed by a lost key. Do not uninstall or clear app data before planning a backup/migration.

## One-time owner setup (private; never paste a key into chat)
Prefer the ORIGINAL debug keystore if it is available. The debug signing configuration expects alias `androiddebugkey` and the standard debug store/key password `android`. Do not reuse a production/release/upload key for this debuggable build.

If no original debug key exists, create ONE new key on a trusted computer with a JDK:

```sh
umask 077
keytool -genkeypair -storetype PKCS12 -keystore neo-debug.keystore \
  -alias androiddebugkey -storepass android -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Neo Player Debug,O=Neo Player,C=ZW"
```

Back up this keystore securely offline. A standard alias/password does NOT make newly generated keys equivalent. Never run this generation command again to replace the update key.

Add these **repository Actions secrets** at GitHub → repository **Settings → Secrets and variables → Actions**:

- `NEO_DEBUG_KEYSTORE_BASE64`: base64 encoding of the entire keystore, not its path.
- `NEO_DEBUG_CERT_SHA256`: the 64-hex-digit SHA-256 fingerprint of the signing certificate, not the keystore file hash.

An owner with authenticated GitHub CLI access can pipe both directly into GitHub without displaying private material (run where the keystore is saved):

```sh
python3 -c 'import base64,sys; from pathlib import Path; sys.stdout.buffer.write(base64.b64encode(Path("neo-debug.keystore").read_bytes()))' \
  | gh secret set NEO_DEBUG_KEYSTORE_BASE64 --repo mj562645-oss/Neo-player-music-player

keytool -exportcert -keystore neo-debug.keystore -alias androiddebugkey -storepass android \
  | python3 -c 'import hashlib,sys; print(hashlib.sha256(sys.stdin.buffer.read()).hexdigest())' \
  | gh secret set NEO_DEBUG_CERT_SHA256 --repo mj562645-oss/Neo-player-music-player
```

Do not commit a `.keystore`, `.jks`, `.p12`, `.pfx` or base64 key file. Do not publish a private keystore as a Release asset or Actions artifact. After these two secrets exist, run the existing **Android CI Build** workflow on the current Arena branch with the exact source SHA and `publish_apk=true`.

## New build rules
- Trusted workflow-dispatch builds REQUIRE both signing secrets. Missing, malformed or mismatched secrets stop the build; there is no fresh-key fallback.
- PR/push checks NEVER receive the permanent private key. They use an explicitly test-only identity, with that status in `INSTALL.txt` and signing evidence. Their APKs cannot pass the publication gate and are not normal app updates.
- Debug `versionCode` is `1,000,000 + GITHUB_RUN_NUMBER`, not `GITHUB_RUN_ID` (which exceeds Android's limit). The identical properties are passed into tests, lint and APK assembly. Local debug builds still default to version 1 and must not be published as channel updates.
- `apksigner` verifies the signed APK and extracts its certificate. `aapt` reads its actual package, version code and version name. These must match the prepared key, `com.neoplayer.app.debug`, the expected CI version and exact tested source.
- `apk-identity.json` and `distribution.json` bind the package, version, public certificate, signing mode and APK SHA-256 together. Packaging refuses missing/stale identity evidence.
- `update-channel.json` is a PUBLIC certificate/version checkpoint on the existing `v1.0-debug` release, never a private key. The first permanent build establishes it. Later publication rejects a changed certificate even if both secrets were replaced, and rejects downgrades or equal version codes from different commits. Retrying the same source/run is allowed.
- Publication is serialized across branches to prevent out-of-order jobs from moving the update channel backwards. If the checkpoint exists but cannot be downloaded/parsed, publication fails rather than silently bootstrapping again. Repository owners should not delete this checkpoint.

## Installation boundaries
The debug package is `com.neoplayer.app.debug`; production uses `com.neoplayer.app`. They are separate installations with separate private data and signing identities. A debug APK is not a production update.

For a compatible existing debug install, future channel APKs should update in place and retain data. Confirm on a device with two successive permanent-key builds; this workspace has no Android device/SDK. The pipeline's package/signature/version checks cover Android's identity requirements, but cannot inspect the user's installed signing certificate or replace a lost old private key. Existing database migration tests remain in the Android CI gate.

## Validation
Local Python regression tests cover secret decoding/fail-closed behavior, private-file permissions, fingerprint parsing, monotonic versions, APK manifest parsing, signer mismatch, key rotation, downgrade and duplicate-version rejection, same-source retry, test-key publication rejection, workflow secret scoping/version propagation, and stale/missing packaged APK identity. The existing Android suite is unchanged (680 tests); run exact-SHA PR CI to exercise real keytool/apksigner/aapt and APK assembly without exposing a permanent key.
