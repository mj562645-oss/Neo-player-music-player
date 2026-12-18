import base64
import hashlib
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from ci.prepare_debug_signing import certificate_digest, decode_keystore, main as prepare
from ci.verify_apk_identity import (MAX_VERSION, debug_version, parse_badging, parse_certificate,
                                    validate_channel, validate_identity)


def identity(**changes):
    result = {"package": "com.neoplayer.app.debug", "commit": "a" * 40,
              "version_code": 1000123, "version_name": "1.0.debug.1000123",
              "certificate_sha256": "c" * 64, "apk_sha256": "d" * 64,
              "signing_mode": "persistent"}
    result.update(changes)
    return result


class UpdateIdentityTests(unittest.TestCase):
    def test_version_uses_workflow_run_number_not_the_too_large_run_id(self):
        self.assertEqual(1000123, debug_version("123"))
        self.assertLess(debug_version("123"), debug_version("124"))
        for value in ("", "0", "-1", "12.5", "50275773857", str(MAX_VERSION), "oops"):
            with self.assertRaises(ValueError):
                debug_version(value)

    def test_manifest_badging_reads_real_package_code_and_name(self):
        self.assertEqual(("com.neoplayer.app.debug", 1000123, "1.0.debug.1000123"), parse_badging(
            "package: name='com.neoplayer.app.debug' versionCode='1000123' versionName='1.0.debug.1000123' platformBuildVersionName='16'\n"))
        with self.assertRaises(ValueError):
            parse_badging("unreadable APK")

    def test_current_v2_scheme_label_and_explicit_signer_count(self):
        line = "Number of signers: 1\nV2 Signer: certificate SHA-256 digest: " + "a" * 64
        self.assertEqual("a" * 64, parse_certificate(line))
        with self.assertRaisesRegex(ValueError, "exactly one APK signer"):
            parse_certificate(line.replace("Number of signers: 1", "Number of signers: 2"))

    def test_sdk_range_signer_output_from_current_android_build_tools(self):
        line = "Signer (minSdkVersion=26, maxSdkVersion=2147483647) certificate SHA-256 digest: " + "a" * 64
        self.assertEqual("a" * 64, parse_certificate(line))
        with self.assertRaisesRegex(ValueError, "exactly one APK signer"):
            parse_certificate(line + "\n" + line.replace("26", "28", 1))

    def test_signature_parser_ignores_public_key_digest_and_requires_one_signer(self):
        line = "Signer #1 certificate SHA-256 digest: " + "A" * 64
        self.assertEqual("a" * 64, parse_certificate(line + "\nSigner #1 public key SHA-256 digest: " + "b" * 64))
        for output in ("", line + "\n" + line):
            with self.assertRaises(ValueError):
                parse_certificate(output)

    def test_successive_versions_keep_the_same_identity(self):
        previous = identity()
        new = identity(version_code=1000124, commit="b" * 40)
        self.assertEqual(new, validate_channel(new, "c" * 64, previous))

    def test_changed_certificate_is_rejected_even_if_both_secrets_were_rotated(self):
        with self.assertRaisesRegex(ValueError, "channel signer changed"):
            validate_channel(identity(certificate_sha256="e" * 64, version_code=1000124), "e" * 64, identity())

    def test_wrong_configured_certificate_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "permanent signing certificate"):
            validate_channel(identity(), "e" * 64)

    def test_downgrade_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "downgrade"):
            validate_channel(identity(version_code=1000122), "c" * 64, identity())

    def test_same_run_can_be_retried_but_not_reused_for_different_source(self):
        validate_channel(identity(), "c" * 64, identity())
        with self.assertRaisesRegex(ValueError, "reuse"):
            validate_channel(identity(commit="e" * 40), "c" * 64, identity())

    def test_pr_test_key_can_be_checked_but_never_published(self):
        test = identity(signing_mode="test-only")
        validate_identity(test)
        with self.assertRaisesRegex(ValueError, "test-only"):
            validate_channel(test, "c" * 64)

    def test_wrong_package_is_never_mistaken_for_an_update(self):
        with self.assertRaisesRegex(ValueError, "package"):
            validate_channel(identity(package="com.neoplayer.app"), "c" * 64)

    def test_invalid_identity_metadata_fails_closed(self):
        for changes in ({"commit": "abc"}, {"version_code": 1}, {"version_code": True},
                        {"version_name": ""}, {"apk_sha256": "oops"}, {"signing_mode": "unknown"}):
            with self.assertRaises(ValueError):
                validate_identity(identity(**changes))

    def test_first_persistent_build_can_bootstrap_the_new_channel(self):
        validate_channel(identity(), "c" * 64)

    def test_workflow_never_exposes_private_update_key_to_prs(self):
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        self.assertIn("github.event_name == 'workflow_dispatch' && secrets.NEO_DEBUG_KEYSTORE_BASE64", workflow)
        self.assertIn("python3 -m ci.prepare_debug_signing --ephemeral", workflow)
        self.assertIn('if [ "$GITHUB_EVENT_NAME" = workflow_dispatch ]', workflow)
        self.assertNotIn("base64 -d debug.keystore.base64", workflow)

    def test_all_build_tasks_use_the_version_and_publication_is_globally_serialized(self):
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        for task in ("testDebugUnitTest", "lintDebug", "assembleDebug"):
            self.assertIn(f'gradle -Pneo.versionCode="$NEO_DEBUG_VERSION_CODE" -Pneo.versionName="$NEO_DEBUG_VERSION_NAME" :app:{task}', workflow)
        self.assertIn("group: neo-player-debug-update-channel", workflow)
        self.assertIn("--previous previous-channel/update-channel.json", workflow)
        self.assertIn('"$ASSET.sha256" update-channel.json', workflow)


class SigningPreparationTests(unittest.TestCase):
    def test_missing_or_malformed_secret_does_not_generate_a_key(self):
        for value in ("", "   ", "not-valid-base64", "!!!!"):
            with self.assertRaises(ValueError):
                decode_keystore(value)

    def test_base64_accepts_wrapped_data_without_logging_it(self):
        encoded = base64.b64encode(b"test fixture, not a real keystore").decode()
        self.assertEqual(b"test fixture, not a real keystore", decode_keystore(encoded[:8] + "\n" + encoded[8:]))

    def test_fingerprint_accepts_standard_colon_hex_but_not_subject_names(self):
        self.assertEqual("a" * 64, certificate_digest(":".join(["AA"] * 32)))
        with self.assertRaises(ValueError):
            certificate_digest("CN=Android Debug")

    def run_prepare(self, environment, arguments=(), cert=b"public certificate fixture"):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        root = Path(temporary.name)
        original = Path.cwd()
        original_umask = os.umask(0o077)
        try:
            os.chdir(root)
            with patch.dict(os.environ, environment, clear=True), patch("sys.argv", ["prepare", *arguments]), \
                    patch("ci.prepare_debug_signing.subprocess.check_output", return_value=cert), \
                    patch("ci.prepare_debug_signing.subprocess.run") as generate, patch("builtins.print"):
                try:
                    prepare()
                except Exception:
                    self.assertFalse(generate.called)
                    raise
                return root, generate.called
        finally:
            os.chdir(original)
            os.umask(original_umask)

    def test_persistent_preparation_writes_private_file_and_public_evidence_only(self):
        cert = b"public certificate fixture"
        root, generated = self.run_prepare({
            "NEO_DEBUG_KEYSTORE_BASE64": base64.b64encode(b"test-only fixture bytes").decode(),
            "NEO_DEBUG_CERT_SHA256": hashlib.sha256(cert).hexdigest(), "GITHUB_EVENT_NAME": "workflow_dispatch"})
        self.assertFalse(generated)
        self.assertEqual(0o600, (root / "debug.keystore").stat().st_mode & 0o777)
        evidence = json.loads((root / "ci-evidence/debug-signing.json").read_text())
        self.assertEqual("persistent", evidence["mode"])
        self.assertEqual({"mode", "certificate_sha256"}, set(evidence))

    def test_missing_dispatch_secret_fails_before_key_generation(self):
        with self.assertRaisesRegex(ValueError, "missing"):
            self.run_prepare({"GITHUB_EVENT_NAME": "workflow_dispatch"})

    def test_wrong_secret_certificate_fails_before_distribution(self):
        with self.assertRaisesRegex(ValueError, "refusing key rotation"):
            self.run_prepare({"NEO_DEBUG_KEYSTORE_BASE64": base64.b64encode(b"test fixture").decode(),
                              "NEO_DEBUG_CERT_SHA256": "a" * 64, "GITHUB_EVENT_NAME": "workflow_dispatch"})

    def test_ephemeral_flag_cannot_bypass_dispatch_key_requirement(self):
        with self.assertRaisesRegex(ValueError, "only allowed"):
            self.run_prepare({"GITHUB_EVENT_NAME": "workflow_dispatch"}, ["--ephemeral"])


if __name__ == "__main__":
    unittest.main()
