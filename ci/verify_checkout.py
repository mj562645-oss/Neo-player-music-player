"""Fail before building if checkout/event/requested revision disagree. No network required."""
import json
import os
from pathlib import Path
import re
import subprocess


def verify(actual, event_sha, requested_sha=""):
    for value in (actual, event_sha):
        if not re.fullmatch(r"[0-9a-f]{40}", value):
            raise ValueError("Missing or invalid full commit SHA")
    if actual != event_sha:
        raise ValueError(f"Checkout mismatch: actual={actual}, event head={event_sha}")
    if requested_sha and not re.fullmatch(r"[0-9a-f]{40}", requested_sha):
        raise ValueError("Requested SHA must be a full lowercase commit SHA")
    if requested_sha and requested_sha != actual:
        raise ValueError(f"Requested SHA mismatch: requested={requested_sha}, actual={actual}")
    return actual


def main():
    actual = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    requested = os.environ.get("REQUESTED_SHA", "")
    event_sha = os.environ.get("EVENT_HEAD_SHA", "")
    sha = verify(actual, event_sha, requested)
    output = Path("ci-evidence")
    output.mkdir(exist_ok=True)
    evidence = {"commit": sha, "event_head_sha": event_sha, "requested_sha": requested,
                "run_id": os.environ.get("GITHUB_RUN_ID"),
                "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT"), "verified": True}
    (output / "checkout.json").write_text(json.dumps(evidence, indent=2) + "\n")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as target:
            target.write(f"tested_sha={sha}\n")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as target:
            target.write(f"### Verified source revision\n\n`{sha}`\n\n")
    print(f"::notice title=Verified source::Checkout and event head match {sha}")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        print(f"::error title=Source verification::{str(error).replace(chr(10), ' ')}")
        raise SystemExit(1)
