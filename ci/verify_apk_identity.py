"""Verify actual signed APK identity/version and enforce a non-rotating public update channel."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

from ci.prepare_debug_signing import certificate_digest

PACKAGE = "com.neoplayer.app.debug"
VERSION_BASE = 1_000_000
MAX_VERSION = 2_100_000_000


def debug_version(run_number):
    if not re.fullmatch(r"[1-9][0-9]*", str(run_number)):
        raise ValueError("A positive GitHub workflow run number is required")
    result = VERSION_BASE + int(run_number)
    if result > MAX_VERSION:
        raise ValueError("Android versionCode limit exceeded")
    return result


def parse_badging(text):
    match = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", text, re.MULTILINE)
    if not match:
        raise ValueError("Cannot read APK package/version from aapt")
    return match[1], int(match[2]), match[3]


def parse_certificate(text):
    matches = re.findall(r"^(?:Signer (?:#[0-9]+|\(minSdkVersion=[0-9]+, maxSdkVersion=[0-9]+\))|V[123](?:\.[0-9]+)? Signer:) certificate SHA-256 digest: ([0-9a-fA-F:]+)\s*$", text, re.MULTILINE)
    signer_counts = re.findall(r"^Number of signers: ([0-9]+)\s*$", text, re.MULTILINE)
    if (len(matches) != 1 or (signer_counts and signer_counts != ["1"])):
        raise ValueError("Expected exactly one APK signer")
    return certificate_digest(matches[0])


def validate_identity(identity):
    if identity.get("package") != PACKAGE:
        raise ValueError("APK package is not the Neo Player debug update package")
    certificate_digest(identity.get("certificate_sha256", ""))
    if not re.fullmatch(r"[0-9a-f]{40}", identity.get("commit", "")):
        raise ValueError("APK identity must name its full source commit")
    code = identity.get("version_code")
    if type(code) is not int or not VERSION_BASE < code <= MAX_VERSION:
        raise ValueError("APK version code is not in the monotonic debug update range")
    if not identity.get("version_name") or not re.fullmatch(r"[0-9a-f]{64}", identity.get("apk_sha256", "")):
        raise ValueError("APK identity lacks version or integrity evidence")
    if identity.get("signing_mode") not in ("persistent", "test-only"):
        raise ValueError("Unknown APK signing mode")
    return identity


def validate_channel(identity, expected_cert, previous=None):
    validate_identity(identity)
    if identity["signing_mode"] != "persistent":
        raise ValueError("A test-only APK must never be published as an update")
    actual = certificate_digest(identity["certificate_sha256"])
    if actual != certificate_digest(expected_cert):
        raise ValueError("APK signer differs from the permanent signing certificate")
    if previous is not None:
        validate_identity(previous)
        if previous["signing_mode"] != "persistent" or previous["certificate_sha256"] != actual:
            raise ValueError("Update channel signer changed; refusing to strand existing installs")
        if identity["version_code"] < previous["version_code"]:
            raise ValueError("Update version would be a downgrade")
        if identity["version_code"] == previous["version_code"] and identity["commit"] != previous["commit"]:
            raise ValueError("Different source commits must not reuse an update version code")
    return identity


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("version")
    verify = sub.add_parser("apk")
    verify.add_argument("--apk", required=True)
    verify.add_argument("--aapt", required=True)
    verify.add_argument("--apksigner", required=True)
    channel = sub.add_parser("channel")
    channel.add_argument("--identity", required=True)
    channel.add_argument("--previous")
    channel.add_argument("--output", default="update-channel.json")
    args = parser.parse_args()
    if args.command == "version":
        code = debug_version(os.environ.get("GITHUB_RUN_NUMBER", ""))
        with open(os.environ["GITHUB_ENV"], "a") as target:
            target.write(f"NEO_DEBUG_VERSION_CODE={code}\n")
            target.write(f"NEO_DEBUG_VERSION_NAME=1.0.debug.{code}\n")
        print(f"Debug versionCode={code}")
    elif args.command == "channel":
        identity = json.loads(Path(args.identity).read_text())
        previous = json.loads(Path(args.previous).read_text()) if args.previous else None
        validate_channel(identity, os.environ.get("NEO_DEBUG_CERT_SHA256", ""), previous)
        Path(args.output).write_text(json.dumps(identity, indent=2) + "\n")
        print(f"Update channel validated: {identity['package']} versionCode={identity['version_code']}")
    else:
        apk = Path(args.apk)
        signed = subprocess.check_output([args.apksigner, "verify", "--verbose", "--print-certs", str(apk)], text=True)
        badging = subprocess.check_output([args.aapt, "dump", "badging", str(apk)], text=True)
        try:
            package, code, name = parse_badging(badging)
            cert = parse_certificate(signed)
        except ValueError as error:
            from ci.report_tests import annotation
            annotation("error", "APK tool output", (signed + "\n" + badging)[:5000])
            raise error
        signing = json.loads(Path("ci-evidence/debug-signing.json").read_text())
        from ci.report_tests import annotation
        annotation("notice", "APK actual identity", f"package={package}; versionCode={code}; versionName={name}; mode={signing['mode']}; certificate={cert}")
        if cert != signing["certificate_sha256"]:
            raise ValueError("Signed APK did not use the prepared keystore")
        if code != debug_version(os.environ.get("GITHUB_RUN_NUMBER", "")):
            raise ValueError("Built APK ignored the configured update version code")
        identity = validate_identity({"commit": os.environ.get("TESTED_SHA", ""), "package": package,
                                     "version_code": code, "version_name": name,
                                     "certificate_sha256": cert, "signing_mode": signing["mode"],
                                     "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest()})
        if signing["mode"] == "persistent":
            validate_channel(identity, os.environ.get("NEO_DEBUG_CERT_SHA256", ""))
        Path("ci-evidence/apk-identity.json").write_text(json.dumps(identity, indent=2) + "\n")
        print(f"Verified APK package={package}; versionCode={code}; signer SHA-256={cert}; mode={signing['mode']}")


if __name__ == "__main__":
    from ci.report_tests import annotation
    try:
        main()
    except (ValueError, OSError, KeyError) as error:
        annotation("error", "APK update identity", str(error))
        raise SystemExit(1)
    except subprocess.CalledProcessError as error:
        annotation("error", "APK update identity", f"APK inspection tool failed with exit code {error.returncode}")
        raise SystemExit(1)
