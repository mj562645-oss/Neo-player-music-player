"""Exercise the real SDK shell failure paths with an offline curl stub; no JDK/network."""
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "prefetch_robolectric.sh"


class SdkPrefetchTests(unittest.TestCase):
    def run_prefetch(self, curl_exit=0, version="4.16.1"):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "gradle").mkdir()
            (root / "gradle/libs.versions.toml").write_text(f'robolectric = "{version}"\n')
            (root / "bin").mkdir()
            curl = root / "bin/curl"
            curl.write_text('''#!/usr/bin/env python3
import os, sys
from pathlib import Path
args = sys.argv[1:]
Path(args[args.index("--output") + 1]).write_bytes(b"bad")
print("403" if os.environ["STUB_CURL_EXIT"] != "0" else "200", end="")
sys.exit(int(os.environ["STUB_CURL_EXIT"]))
''')
            curl.chmod(0o755)
            env_file = root / "github-env"
            env_file.touch()
            result = subprocess.run(["bash", str(SCRIPT)], cwd=root, capture_output=True, text=True,
                                    env={**os.environ, "PATH": str(root / "bin") + os.pathsep + os.environ["PATH"],
                                         "RUNNER_TEMP": str(root), "GITHUB_ENV": str(env_file),
                                         "STUB_CURL_EXIT": str(curl_exit)})
            # Neither failed download nor failed integrity checks can publish an SDK directory.
            self.assertEqual("", env_file.read_text())
            self.assertEqual([], list(root.glob("neo-robolectric.*/*.jar")))
            self.assertNotEqual(0, result.returncode)
            return result.stdout + result.stderr

    def test_download_failure_has_status_and_does_not_install(self):
        output = self.run_prefetch(curl_exit=22)
        self.assertIn("curl exit=22; HTTP=403", output)
        self.assertNotIn("::notice", output)

    def test_corrupt_download_has_size_and_hash_and_does_not_install(self):
        output = self.run_prefetch()
        self.assertIn("Downloaded bytes=3", output)
        self.assertIn("actual SHA256=" + hashlib.sha256(b"bad").hexdigest(), output)
        self.assertNotIn("::notice", output)

    def test_robolectric_version_change_requires_pin_review(self):
        output = self.run_prefetch(version="99.0.0")
        self.assertIn("review and update the offline SDK pin", output)
        self.assertNotIn("Offline SDK download", output)
