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
    match_ranks = [rank for rank, row in enumerate(rows, 1)
                   if "digits" in row["trackName"].casefold()
                   and "young thug" in row["artistName"].casefold()]
    title_count = sum("digits" in row["trackName"].casefold() for row in rows)
    artist_count = sum("young thug" in row["artistName"].casefold() for row in rows)
    if not match_ranks:
        return failed("expected_song", f"Apple live check: valid envelope with {len(rows)} result(s), but expected title/artist absent; acceptance unverified",
                      result_count=len(rows), expected_title_count=title_count,
                      expected_artist_count=artist_count, expected_match_ranks=[])
    return {"passed": True, "stage": "verified", "result_count": len(rows),
            "expected_match_ranks": match_ranks, "expected_title_count": title_count,
            "expected_artist_count": artist_count,
            "message": f"Apple live catalogue: HTTP 200; {len(rows)} result(s); expected song title/artist verified at rank {match_ranks[0]} (API only, not device/UI)"}


def compare_catalog(body, baseline_body, http_status="200", curl_exit=0,
                    baseline_http_status="200", baseline_curl_exit=0):
    # Acceptance depends ONLY on the app-sized request, never on a weaker baseline.
    result = inspect_catalog(body, http_status, curl_exit)
    result["request_limit"] = 25
    baseline = inspect_catalog(baseline_body, baseline_http_status, baseline_curl_exit)
    baseline["request_limit"] = 5
    result["five_result_comparison"] = baseline
    if result["passed"]:
        detail = "also contained the expected song" if baseline["passed"] else f"did not pass ({baseline['stage']})"
        result["message"] += f"; app limit=25; five-result comparison {detail}"
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--body", required=True)
    parser.add_argument("--http-status", required=True)
    parser.add_argument("--curl-exit", type=int, required=True)
    parser.add_argument("--comparison-body", required=True)
    parser.add_argument("--comparison-http-status", required=True)
    parser.add_argument("--comparison-curl-exit", type=int, required=True)
    args = parser.parse_args()
    # The HTTP transfer is capped by curl as well; do not parse an unexpectedly large response.
    def read_body(filename):
        path = Path(filename)
        return path.read_bytes() if path.exists() and path.stat().st_size <= 2_000_000 else b""
    result = compare_catalog(read_body(args.body), read_body(args.comparison_body),
                             args.http_status, args.curl_exit,
                             args.comparison_http_status, args.comparison_curl_exit)
    checkout = json.loads(Path("ci-evidence/checkout.json").read_text())
    result["commit"] = checkout["commit"]
    Path("ci-evidence/catalog-check.json").write_text(json.dumps(result, indent=2) + "\n")
    level = "notice" if result["passed"] else "error"
    print(f"::{level} title=Live catalogue ({result['stage']})::{result['message']}")
    baseline = result["five_result_comparison"]
    print(f"::notice title=Five-result comparison::stage={baseline['stage']}; "
          f"results={baseline.get('result_count', 'unavailable')}; "
          f"expected title matches={baseline.get('expected_title_count', 'unavailable')}; "
          f"expected artist matches={baseline.get('expected_artist_count', 'unavailable')}; "
          f"expected ranks={baseline.get('expected_match_ranks', [])}")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write(f"### Live catalogue diagnostic\n\nCommit: `{checkout['commit']}`\n\n{result['message']}\n")
    return 0 if result["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
