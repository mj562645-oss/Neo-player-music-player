import hashlib
import io
import json
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile

from ci.package_apk import inspect_apk, stage_apk


class ApkPackageTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.apk = self.root / "app-debug.apk"
        self.output = self.root / "installable"
        self.evidence = self.root / "evidence"
        self.evidence.mkdir()
        self.sha = "a" * 40
        self.write_evidence()
        self.write_apk()
        self.write_identity()

    def write_evidence(self, passed=True, commit=None):
        commit = commit or self.sha
        (self.evidence / "checkout.json").write_text(json.dumps({"verified": True, "commit": commit}))
        (self.evidence / "test-results.json").write_text(json.dumps({"passed": passed, "commit": commit}))

    def write_apk(self, extra=None, missing=False, compression=zipfile.ZIP_STORED):
        with zipfile.ZipFile(self.apk, "w", compression=compression) as archive:
            archive.writestr("AndroidManifest.xml", b"manifest-test-bytes")
            archive.writestr("classes.dex", b"dex-test-bytes")
            if not missing:
                archive.writestr("resources.arsc", b"resource-test-bytes")
            if extra:
                archive.writestr(extra, b"extra")

    def write_identity(self):
        (self.evidence / "apk-identity.json").write_text(json.dumps({
            "commit": self.sha, "package": "com.neoplayer.app.debug", "version_code": 1000123,
            "version_name": "1.0.debug.1000123", "certificate_sha256": "c" * 64,
            "signing_mode": "persistent", "apk_sha256": hashlib.sha256(self.apk.read_bytes()).hexdigest()
        }))

    def stage(self, apks=None):
        return stage_apk([self.apk] if apks is None else apks, self.evidence, self.output, self.sha)

    def test_staging_keeps_signed_input_bytes_unchanged_and_flat(self):
        original = self.apk.read_bytes()
        info = self.stage()
        self.assertEqual(original, (self.output / "neo-player-debug.apk").read_bytes())
        self.assertTrue(info["crc_verified"])
        self.assertEqual(hashlib.sha256(original).hexdigest(), info["sha256"])
        self.assertEqual(7, len(list(self.output.iterdir())))
        self.assertTrue(all(path.is_file() for path in self.output.iterdir()))
        self.assertEqual(f"{info['sha256']}  neo-player-debug.apk\n", (self.output / "SHA256SUMS").read_text())
        self.assertIn("Do not uninstall", (self.output / "INSTALL.txt").read_text())

    def test_stored_outer_zip_round_trip_preserves_inner_apk_and_crc(self):
        info = self.stage()
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, "w", compression=zipfile.ZIP_STORED) as outer:
            for path in self.output.iterdir():
                outer.write(path, arcname=path.name)
        with zipfile.ZipFile(io.BytesIO(stream.getvalue())) as outer:
            self.assertIsNone(outer.testzip())
            self.assertIn("neo-player-debug.apk", outer.namelist())
            self.assertTrue(all("/" not in name for name in outer.namelist()))
            self.assertTrue(all(entry.compress_type == zipfile.ZIP_STORED for entry in outer.infolist()))
            apk = outer.read("neo-player-debug.apk")
            self.assertEqual(info["sha256"], hashlib.sha256(apk).hexdigest())
            with zipfile.ZipFile(io.BytesIO(apk)) as inner:
                self.assertIsNone(inner.testzip())

    def test_failed_tests_cannot_produce_an_installable_bundle(self):
        self.write_evidence(passed=False)
        with self.assertRaisesRegex(ValueError, "passing test evidence"):
            self.stage()
        self.assertFalse(self.output.exists())

    def test_wrong_source_evidence_is_rejected(self):
        self.write_evidence(commit="b" * 40)
        with self.assertRaisesRegex(ValueError, "Checkout evidence"):
            self.stage()

    def test_missing_multiple_or_short_sha_builds_are_rejected(self):
        for apks in ([], [self.apk, self.apk]):
            with self.assertRaisesRegex(ValueError, "exactly one"):
                self.stage(apks)
        with self.assertRaisesRegex(ValueError, "full source commit"):
            stage_apk([self.apk], self.evidence, self.output, "short")

    def test_non_apk_zip_is_rejected(self):
        self.write_apk(missing=True)
        with self.assertRaisesRegex(ValueError, "required Android files"):
            self.stage()

    def test_truncated_download_is_rejected(self):
        self.apk.write_bytes(self.apk.read_bytes()[:-20])
        with self.assertRaises(zipfile.BadZipFile):
            self.stage()

    def test_payload_corruption_is_rejected_by_crc(self):
        self.apk.write_bytes(self.apk.read_bytes().replace(b"dex-test-bytes", b"bad-test-bytes", 1))
        with self.assertRaisesRegex(ValueError, "CRC check failed"):
            self.stage()

    def test_unsafe_paths_cannot_be_packaged(self):
        for name in ("../escape", "/absolute", "bad\\path"):
            self.write_apk(extra=name)
            with self.assertRaisesRegex(ValueError, "unsafe"):
                self.stage()

    def test_duplicate_members_cannot_be_packaged(self):
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            self.write_apk(extra="classes.dex")
        with self.assertRaisesRegex(ValueError, "duplicate"):
            self.stage()

    def test_deflated_apk_is_supported_but_exotic_compression_is_rejected(self):
        self.write_apk(compression=zipfile.ZIP_DEFLATED)
        self.write_identity()
        self.assertTrue(inspect_apk(self.apk)["crc_verified"])
        self.write_apk(compression=zipfile.ZIP_BZIP2)
        with self.assertRaisesRegex(ValueError, "unsupported ZIP"):
            self.stage()

    def test_stale_apk_identity_cannot_be_staged(self):
        info = json.loads((self.evidence / "apk-identity.json").read_text())
        info["apk_sha256"] = "e" * 64
        (self.evidence / "apk-identity.json").write_text(json.dumps(info))
        with self.assertRaisesRegex(ValueError, "identity evidence"):
            self.stage()

    def test_missing_signing_evidence_cannot_be_staged(self):
        (self.evidence / "apk-identity.json").unlink()
        with self.assertRaises(FileNotFoundError):
            self.stage()

    def test_nonempty_staging_directory_fails_closed(self):
        self.output.mkdir()
        (self.output / "stale.apk").write_bytes(b"stale")
        with self.assertRaisesRegex(ValueError, "must be empty"):
            self.stage()

    def test_workflow_uploads_flat_stored_bundle_and_verifies_signatures(self):
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        upload = workflow.split("- name: Upload Debug APK\n", 1)[1].split("- name:", 1)[0]
        self.assertIn("compression-level: 0", upload)
        self.assertIn("path: app/build/outputs/installable/", upload)
        self.assertIn('"$apksigner" verify --verbose "$apk"', workflow)
        self.assertIn('"$ASSET.sha256"', workflow)


if __name__ == "__main__":
    unittest.main()
