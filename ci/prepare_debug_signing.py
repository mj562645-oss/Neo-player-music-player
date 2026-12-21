"""Decode the persistent debug identity, or explicitly create a test-only PR identity.

Never log or commit a private key. Missing trusted-build secrets are a hard error, not key rotation.
"""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess


def certificate_digest(value):
    value = value.strip().lower().replace(":", "")
    if not re.fullmatch(r"[0-9a-f]{64}", value):
        raise ValueError("Expected a SHA-256 certificate fingerprint (64 hex digits)")
    return value


def decode_keystore(encoded):
    if not encoded.strip():
        raise ValueError("NEO_DEBUG_KEYSTORE_BASE64 is missing. Configure the permanent signing secret; refusing to generate a replacement key")
    try:
        result = base64.b64decode("".join(encoded.split()), validate=True)
    except (ValueError, base64.binascii.Error) as error:
        raise ValueError("Signing secret is not valid base64") from error
    if not result or len(result) > 1024 * 1024:
        raise ValueError("Signing keystore is empty or unexpectedly large")
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--ephemeral", action="store_true", help="Test-only identity; NEVER publish this APK")
    args = parser.parse_args()
    ephemeral = args.ephemeral
    if ephemeral and os.environ.get("GITHUB_EVENT_NAME") not in ("pull_request", "push") and not (
        os.environ.get("GITHUB_EVENT_NAME") == "workflow_dispatch" and os.environ.get("NEO_RELEASE_TEST_ONLY") == "true"
    ):
        raise ValueError("Ephemeral signing is only allowed for non-publishing push/PR checks")
    path = Path("debug.keystore")
    if path.exists() or path.is_symlink():
        raise ValueError("Refusing to reuse an unverified pre-existing debug.keystore")
    os.umask(0o077)
    if ephemeral:
        subprocess.run(["keytool", "-genkeypair", "-keystore", str(path), "-storepass", "android",
                        "-alias", "androiddebugkey", "-keypass", "android", "-keyalg", "RSA",
                        "-keysize", "2048", "-validity", "10000",
                        "-dname", "CN=Neo Player Test Only,O=Neo Player,C=US"],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    else:
        data = decode_keystore(os.environ.get("NEO_DEBUG_KEYSTORE_BASE64", ""))
        expected = certificate_digest(os.environ.get("NEO_DEBUG_CERT_SHA256", ""))
        with path.open("xb") as target:
            target.write(data)
    path.chmod(0o600)
    cert = subprocess.check_output(["keytool", "-exportcert", "-keystore", str(path),
                                    "-storepass", "android", "-alias", "androiddebugkey"], stderr=subprocess.DEVNULL)
    actual = hashlib.sha256(cert).hexdigest()
    if not ephemeral and actual != expected:
        path.unlink()
        raise ValueError("Signing certificate does not match NEO_DEBUG_CERT_SHA256; refusing key rotation")
    evidence = Path("ci-evidence")
    evidence.mkdir(exist_ok=True)
    (evidence / "debug-signing.json").write_text(json.dumps({
        "mode": "test-only" if ephemeral else "persistent", "certificate_sha256": actual
    }, indent=2) + "\n")
    print(f"Prepared {'TEST-ONLY (not update-safe)' if ephemeral else 'persistent'} signing identity; certificate SHA-256={actual}")


if __name__ == "__main__":
    from ci.report_tests import annotation
    try:
        main()
    except ValueError as error:
        annotation("error", "Debug signing setup", str(error))
        raise SystemExit(1)
    except (OSError, subprocess.CalledProcessError):
        annotation("error", "Debug signing setup", "keytool could not prepare/read the configured debug keystore; check its format, alias and password")
        raise SystemExit(1)
