# Phase 5 — test and CI hardening

## Scope

CI/tooling and a test-JVM environment contract only. No playback, catalogue, schema,
UI, signing identity or user-data behavior is changed. This does not merge PR #2,
add private release secrets, certify audio/device behavior, or close P1-5's live check.

## Exact revision contract

Every source-building job (and the optional live diagnostic job) checks out the
full PR **head** SHA, or the event SHA for push/manual dispatch, rather than a moving
branch or the PR's synthetic merge commit. `ci/verify_checkout.py` fails before the
build if actual HEAD differs. PR-head validation is not merge-integration testing.

A dispatch may additionally supply `expected_sha=<full pushed SHA>`. It must match
the event revision and checkout; it does not override which revision is checked out.
This closes the race where the branch moves between push and workflow dispatch.
The verified revision is emitted as an annotation, job summary, job output and JSON.

Example (run on the current branch; no merge or release publication implied):

```sh
sha=$(git rev-parse HEAD)
git push origin arena/645014e1-neo-player-music-player &&
gh workflow run 'Android CI Build' --ref arena/645014e1-neo-player-music-player \
  -f expected_sha="$sha" -f verify_minification=true
```

Verify the resulting run's `headSha` against the same full SHA before reporting it.
A successful CI run does not imply the branch has landed in main.

## Fresh and complete test evidence

- Delete generated JUnit XML/HTML immediately before the test task and use
  `--rerun-tasks --no-build-cache`; restored build output must not stand in for execution this run.
- `ci/report_tests.py` fails closed for absent/zero/malformed/duplicate results,
  inconsistent counters, missing or reduced required suites, failures/errors/skips,
  and missing verified source provenance.
- `ci/required-test-suites.json` records the current suite minimums, including five
  database migrations, crossfade, normalization, catalogue tests and the new test-JVM
  environment contract: **119 Android/JVM tests minimum**. Update this deliberately
  when tests move or change; adding tests is allowed, silently losing suites is not.
- Totals and the full tested SHA are printed **first**, with a second bounded notice
  for suite counts. The old row-per-annotation approach could exhaust GitHub's
  per-step annotation limit before totals or later suites appeared.
- Complete Markdown, JSON and raw XML are uploaded. The debug APK artifact includes
  source/test JSON. APK publication checks its producer SHA and passing evidence
  before naming/publishing an asset. This is workflow provenance, not cryptographic
  artifact signing or an Android install/update test.

## Robolectric dependency correctness

The previous prefetch used `16-robolectric-13921718-2-i7`, taken from upstream main,
not the pinned Robolectric 4.16.1 release. That release requests
`16-robolectric-13921718-i7`. In addition, GRADLE_OPTS configures Gradle's own JVM,
not automatically the forked Test JVM. Thus prefetch success did not prove tests
used that download, and runtime Maven fetches could still flake.

`ci/prefetch_robolectric.sh` now downloads the exact SDK 36 jar, with bounded retries,
verifies a pinned SHA-256 before making it available, and fails instead of silently
falling back to a runtime download. The pin is guarded against a Robolectric version
upgrade. `app/build.gradle.kts` explicitly forwards the dependency directory and
`robolectric.offline=true` to Test tasks. `CiEnvironmentTest` verifies this from the
actual test worker; the Robolectric suites then exercise the offline jar.

Pins checked against:

- robolectric/robolectric tag `robolectric-4.16.1`, DefaultSdkProvider.java (SDK 36, i7).
- robolectric/robolectric-bazel commit `4930278330bf0595fdb5a2094fa6f1ab6866e241`,
  bazel/robolectric.bzl (SHA-256 `16f1f751643d1d3d5592008846bbdfc1e57cff15e6ec303d26584de3b6ac25ec`).

## Independent optional checks

- `verify_minification=true`: build R8 release with a throwaway key independently
  of the secret-gated production signing job. Missing apksigner now fails rather
  than skipping signature verification. Mapping/signature checks do not establish
  runtime behavior of all reflection consumers in a minified app.
- `verify_catalog=true`: still a strict, network-dependent Apple API acceptance
  check. `ci/check_catalog.py` now reports transport, HTTP, JSON, schema or absent
  expected-song failures as safe annotations/JSON, instead of only exit code 1.
  Raw provider bodies and URLs are not printed. A failed live check remains failed;
  ordinary CI does not enable it and does not claim it passed.

## Verification and boundaries

18 Python unit tests cover revision mismatches, requested-SHA mismatch, bad JUnit
and missing migration evidence, skips/failures, manifest coverage, and safe live
check diagnostics. They can run locally without Android/JDK dependencies and also
run in CI. Android/JVM, lint, debug assembly and optional R8 are verified only in CI.
Exact commits/run outcomes are recorded in the phase handoff, not predicted here.

Real signing still requires the owner's keystore secrets. Device audio, routing,
API access from Android and airplane-mode UI checks remain separate acceptance work.
No automatic merge, push to main, device result or Play Store validation is implied.
