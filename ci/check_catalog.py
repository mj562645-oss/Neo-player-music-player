"""Safe diagnostics for the opt-in live API check; never print provider bodies or URLs."""
import argparse
import json
import os
from pathlib import Path


def inspect_catalog(body, http_status="200", curl_exit=0):
    def failed(stage, message, **extra):
        return {"passed": False, "stage": stage, "message": message, **extra}
    if curl_exit:
        return failed("transport", f"Apple live check: transport failed (curl exit {int(curl_exit)}); acceptance unverified")
    if http_status != "200":
        code = http_status if http_status.isdigit() and len(http_status) == 3 else "unknown"
        return failed("http", f"Apple live check: HTTP {code}; acceptance unverified")
    try:
        root = json.loads(body)
    except (ValueError, UnicodeDecodeError):
        return failed("json", "Apple live check: HTTP 200 but invalid/empty JSON; acceptance unverified")
    if not isinstance(root, dict) or not isinstance(root.get("results"), list):
        return failed("schema", "Apple live check: HTTP 200 but missing song results array; acceptance unverified")
    rows = root["results"]
    if type(root.get("resultCount")) is not int or root["resultCount"] != len(rows):
        return failed("schema", "Apple live check: result count mismatch; acceptance unverified")
    if not all(isinstance(row, dict) and isinstance(row.get("trackName"), str)
               and isinstance(row.get("artistName"), str) for row in rows):
        return failed("schema", "Apple live check: invalid song identity fields; acceptance unverified")
    matches = [row for row in rows if "digits" in row["trackName"].casefold()
               and "young thug" in row["artistName"].casefold()]
    if not matches:
        return failed("expected_song", f"Apple live check: valid envelope with {len(rows)} result(s), but expected title/artist absent; acceptance unverified",
                      result_count=len(rows))
    return {"passed": True, "stage": "verified", "result_count": len(rows),
            "message": f"Apple live catalogue: HTTP 200; {len(rows)} result(s); expected song title/artist verified (API only, not device/UI)"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--body", required=True)
    parser.add_argument("--http-status", required=True)
    parser.add_argument("--curl-exit", type=int, required=True)
    args = parser.parse_args()
    path = Path(args.body)
    # The HTTP transfer is capped by curl as well; do not parse an unexpectedly large response.
    body = path.read_bytes() if path.exists() and path.stat().st_size <= 2_000_000 else b""
    result = inspect_catalog(body, args.http_status, args.curl_exit)
    checkout = json.loads(Path("ci-evidence/checkout.json").read_text())
    result["commit"] = checkout["commit"]
    Path("ci-evidence/catalog-check.json").write_text(json.dumps(result, indent=2) + "\n")
    level = "notice" if result["passed"] else "error"
    print(f"::{level} title=Live catalogue ({result['stage']})::{result['message']}")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write(f"### Live catalogue diagnostic\n\nCommit: `{checkout['commit']}`\n\n{result['message']}\n")
    return 0 if result["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
