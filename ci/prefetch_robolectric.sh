#!/usr/bin/env bash
set -euo pipefail
# These coordinates are from the PINNED Robolectric 4.16.1 tag, not its moving main branch:
# robolectric/robolectric: robolectric-4.16.1, DefaultSdkProvider.java (SDK 36, i7).
# SHA-256: robolectric/robolectric-bazel at 4930278330bf0595fdb5a2094fa6f1ab6866e241.
grep -q '^robolectric = "4.16.1"$' gradle/libs.versions.toml || {
  echo '::error::Robolectric changed; review and update the offline SDK pin before testing'
  exit 1
}
version=16-robolectric-13921718-i7
sha256=16f1f751643d1d3d5592008846bbdfc1e57cff15e6ec303d26584de3b6ac25ec
dir=$(mktemp -d "${RUNNER_TEMP:?}/neo-robolectric.XXXXXX")
jar="$dir/android-all-instrumented-${version}.jar"
url="https://repo.maven.apache.org/maven2/org/robolectric/android-all-instrumented/${version}/android-all-instrumented-${version}.jar"
curl_rc=0
http_code=$(curl --fail --silent --show-error --location --retry 4 --retry-delay 3 \
  --retry-all-errors --connect-timeout 15 --max-time 180 --retry-max-time 300 \
  --output "$jar.part" --write-out '%{http_code}' "$url") || curl_rc=$?
if [ "$curl_rc" -ne 0 ]; then
  echo "::error title=Offline SDK download::curl exit=$curl_rc; HTTP=$http_code"
  exit 1
fi
actual=$(sha256sum "$jar.part" | cut -d ' ' -f 1)
bytes=$(wc -c < "$jar.part")
if [ "$actual" != "$sha256" ]; then
  echo "::error title=Offline SDK checksum::Downloaded bytes=$bytes; expected SHA256=$sha256; actual SHA256=$actual"
  exit 1
fi
printf '%s  %s\n' "$sha256" "$jar.part" | sha256sum --check -
mv "$jar.part" "$jar"
echo "ROBOLECTRIC_DEPS_DIR=$dir" >> "${GITHUB_ENV:?}"
echo '::notice title=Offline Robolectric SDK::Pinned SDK 36 jar downloaded and SHA-256 verified for Robolectric 4.16.1'
