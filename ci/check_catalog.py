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


APP_QUERIES = ("title_artist", "artist_only", "title_only")


def compare_catalog(bodies, http_statuses=None, curl_exits=None):
    """Validate all three app query envelopes and require the same exact expected pair.

    The old five-row request is retained only as comparison evidence. It can never
    supply the acceptance match or excuse any failed app-sized request.
    """
    http_statuses = http_statuses or {}
    curl_exits = curl_exits or {}
    def inspect(label):
        return inspect_catalog(bodies.get(label, b""), http_statuses.get(label, "200"),
                               curl_exits.get(label, 0))
    queries = {label: inspect(label) for label in APP_QUERIES}
    baseline = inspect("comparison")
    baseline["request_limit"] = 5
    matches = [{"query": label, "ranks": query["expected_match_ranks"]}
               for label, query in queries.items() if query["passed"]]
    invalid = [(label, query) for label, query in queries.items()
               if query["stage"] not in ("verified", "expected_song")]
    result = {"passed": False, "stage": "expected_song", "request_limit": 25,
              "queries": queries, "five_result_comparison": baseline,
              "expected_matches": matches,
              "result_count": sum(query.get("result_count", 0) for query in queries.values())}
    if invalid:
        label, query = invalid[0]
        result.update(stage=query["stage"],
                      message=f"Apple live app query {label} failed ({query['stage']}); acceptance unverified")
    elif not matches:
        result["message"] = "Apple live check: all three app queries returned valid song envelopes but the expected title/artist was absent; acceptance unverified"
    else:
        first = matches[0]
        result.update(passed=True, stage="verified",
                      message=f"Apple live catalogue: all three app queries returned valid song envelopes; expected song title/artist verified via {first['query']} at rank {first['ranks'][0]} (API only, not device/UI)")
    return result


def main():
    parser = argparse.ArgumentParser()
    for prefix in ("", "artist-", "title-", "comparison-"):
        parser.add_argument(f"--{prefix}body", required=True)
        parser.add_argument(f"--{prefix}http-status", required=True)
        parser.add_argument(f"--{prefix}curl-exit", type=int, required=True)
    args = vars(parser.parse_args())
    # Curl caps every transfer too. Keep diagnostics independent of raw catalogue metadata.
    def read_body(filename):
        path = Path(filename)
        return path.read_bytes() if path.exists() and path.stat().st_size <= 2_000_000 else b""
    prefixes = {"title_artist": "", "artist_only": "artist_",
                "title_only": "title_", "comparison": "comparison_"}
    result = compare_catalog(
        {label: read_body(args[prefix + "body"]) for label, prefix in prefixes.items()},
        {label: args[prefix + "http_status"] for label, prefix in prefixes.items()},
        {label: args[prefix + "curl_exit"] for label, prefix in prefixes.items()})
    checkout = json.loads(Path("ci-evidence/checkout.json").read_text())
    result["commit"] = checkout["commit"]
    Path("ci-evidence/catalog-check.json").write_text(json.dumps(result, indent=2) + "\n")
    level = "notice" if result["passed"] else "error"
    print(f"::{level} title=Live catalogue ({result['stage']})::{result['message']}")
    for label, query in list(result["queries"].items()) + [("five_result_comparison", result["five_result_comparison"])]:
        print(f"::notice title=Query diagnostic ({label})::stage={query['stage']}; "
              f"results={query.get('result_count', 'unavailable')}; "
              f"expected title matches={query.get('expected_title_count', 'unavailable')}; "
              f"expected artist matches={query.get('expected_artist_count', 'unavailable')}; "
              f"expected ranks={query.get('expected_match_ranks', [])}")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write(f"### Live catalogue diagnostic\n\nCommit: `{checkout['commit']}`\n\n{result['message']}\n")
    return 0 if result["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
