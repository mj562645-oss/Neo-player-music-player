"""Validate and stage one phone-friendly APK bundle without modifying the signed APK."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import shutil
import zipfile

from ci.verify_apk_identity import validate_identity


def inspect_apk(path):
    path = Path(path)
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        names = [entry.filename for entry in entries]
        if len(names) != len(set(names)):
            raise ValueError("APK contains duplicate ZIP members")
        for entry in entries:
            name = PurePosixPath(entry.filename)
            if name.is_absolute() or ".." in name.parts or "\\" in entry.filename:
                raise ValueError("APK contains an unsafe ZIP member")
            if entry.flag_bits & 1 or entry.compress_type not in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED):
                raise ValueError("APK contains encrypted or unsupported ZIP members")
        if not {"AndroidManifest.xml", "classes.dex", "resources.arsc"}.issubset(names):
            raise ValueError("APK is missing required Android files")
        broken = archive.testzip()
        if broken:
            raise ValueError(f"APK CRC check failed: {broken}")
    return {"bytes": path.stat().st_size, "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "zip_entries": len(entries), "crc_verified": True}


def stage_apk(apks, evidence, output, commit):
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("A full source commit SHA is required")
    apks = list(apks)
    if len(apks) != 1:
        raise ValueError("Expected exactly one debug APK; missing or split/ambiguous builds cannot be published")
    evidence, output = Path(evidence), Path(output)
    checkout = json.loads((evidence / "checkout.json").read_text())
    results = json.loads((evidence / "test-results.json").read_text())
    if checkout.get("commit") != commit or checkout.get("verified") is not True:
        raise ValueError("Checkout evidence does not match the APK producer")
    if results.get("commit") != commit or results.get("passed") is not True:
        raise ValueError("APK does not have passing test evidence for its producer")
    info = inspect_apk(apks[0])
    identity = validate_identity(json.loads((evidence / "apk-identity.json").read_text()))
    if identity["commit"] != commit or identity["apk_sha256"] != info["sha256"]:
        raise ValueError("APK identity evidence does not match the signed APK")
    # Never accidentally upload stale APKs/evidence from a previous attempt.
    if output.exists() and any(output.iterdir()):
        raise ValueError("APK staging directory must be empty")
    output.mkdir(parents=True, exist_ok=True)
    filename = "neo-player-debug.apk"
    shutil.copyfile(apks[0], output / filename)
    for name in ("checkout.json", "test-results.json", "apk-identity.json"):
        shutil.copyfile(evidence / name, output / name)
    info.update({"commit": commit, "filename": filename, "identity": identity})
    (output / "distribution.json").write_text(json.dumps(info, indent=2) + "\n")
    (output / "SHA256SUMS").write_text(f"{info['sha256']}  {filename}\n")
    (output / "INSTALL.txt").write_text(
        "Neo Player debug APK\n\n"
        "If you downloaded a ZIP, choose Extract all in your Files app first.\n"
        "Open neo-player-debug.apk from the extracted folder, not from inside the ZIP.\n"
        "Do not rename the ZIP to .apk. Keep at least 200 MB free for extraction/installation.\n"
        "Alternatively download the plain .apk asset from the linked GitHub Release.\n"
        "Allow installation from the browser/Files app only if Android asks and you trust this build.\n"
        "If extraction fails again, delete only the incomplete download and download it again.\n"
        "Do not uninstall an existing Neo Player installation or clear its data to fix a ZIP error.\n"
        "If installation (after extraction) fails, report that exact Android installer message.\n"
        "A persistent-key build cannot update an old install signed with a different discarded key.\n"
        "Do not uninstall or clear data to work around a certificate mismatch without a backup.\n\n"
        f"Signing mode: {identity['signing_mode']}\nPackage: {identity['package']}\n"
        f"Version code: {identity['version_code']}\nCertificate SHA-256: {identity['certificate_sha256']}\n"
        + ("TEST-ONLY build: not an update-channel APK; do not install over your regular app.\n\n"
           if identity["signing_mode"] == "test-only" else "Persistent update-channel signing identity.\n\n") +
        f"Source commit: {commit}\nAPK bytes: {info['bytes']}\nSHA-256: {info['sha256']}\n"
    )
    return info


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk-directory", default="app/build/outputs/apk/debug")
    parser.add_argument("--evidence", default="ci-evidence")
    parser.add_argument("--output", default="app/build/outputs/installable")
    parser.add_argument("--commit", required=True)
    args = parser.parse_args()
    info = stage_apk(Path(args.apk_directory).glob("*.apk"), args.evidence, args.output, args.commit)
    print(f"::notice title=APK integrity::CRC verified; bytes={info['bytes']}; SHA-256={info['sha256']}")


if __name__ == "__main__":
    from ci.report_tests import annotation
    try:
        main()
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as error:
        annotation("error", "APK update packaging", str(error))
        raise SystemExit(1)
