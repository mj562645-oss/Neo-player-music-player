"""Parse fresh Gradle JUnit XML; publish bounded annotations, complete JSON and Markdown evidence."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET


def inspect_results(directory, required):
    suites, problems = {}, []
    files = sorted(Path(directory).glob("TEST-*.xml"))
    if not files:
        problems.append("No JUnit XML results were produced")
    for path in files:
        try:
            root = ET.parse(path).getroot()
            name = root.attrib["name"]
            if root.tag != "testsuite" or name in suites:
                raise ValueError("Invalid or duplicate test suite")
            counts = {key: int(root.attrib.get(key, 0)) for key in ("tests", "failures", "errors", "skipped")}
            cases = root.findall("testcase")
            actual = {"tests": len(cases),
                      "failures": sum(case.find("failure") is not None for case in cases),
                      "errors": sum(case.find("error") is not None for case in cases),
                      "skipped": sum(case.find("skipped") is not None for case in cases)}
            if counts != actual or any(value < 0 for value in counts.values()):
                raise ValueError("JUnit counters disagree with test cases")
            suites[name] = counts
        except (ET.ParseError, KeyError, ValueError) as error:
            problems.append(f"Invalid JUnit XML {path.name}: {error}")
    totals = {key: sum(row[key] for row in suites.values())
              for key in ("tests", "failures", "errors", "skipped")}
    if totals["tests"] == 0:
        problems.append("Zero executed tests is not a passing suite")
    if any(totals[key] for key in ("failures", "errors", "skipped")):
        problems.append("Failed, errored or skipped tests require attention")
    for name, minimum in required.items():
        if name not in suites:
            problems.append(f"Required suite missing: {name}")
        elif suites[name]["tests"] - suites[name]["skipped"] < minimum:
            problems.append(f"Required suite too small: {name} (minimum {minimum})")
    return {"totals": totals, "suites": suites, "problems": problems, "passed": not problems}


def annotation(level, title, text):
    def escape(value):
        return str(value).replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    print(f"::{level} title={escape(title)}::{escape(text)}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--results", default="app/build/test-results/testDebugUnitTest")
    parser.add_argument("--required", default="ci/required-test-suites.json")
    parser.add_argument("--checkout", default="ci-evidence/checkout.json")
    parser.add_argument("--output", default="ci-evidence/test-results.json")
    args = parser.parse_args()
    required = json.loads(Path(args.required).read_text())
    checkout = json.loads(Path(args.checkout).read_text())
    actual = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    if checkout.get("verified") is not True or checkout.get("commit") != actual:
        raise ValueError("Test evidence lacks verified checkout provenance")
    result = inspect_results(args.results, required)
    result.update({"commit": actual, "run_id": os.environ.get("GITHUB_RUN_ID"),
                   "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT"), "checkout": checkout})
    target = Path(args.output)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(result, indent=2) + "\n")
    totals = "Totals: " + " ".join(f"{key}={value}" for key, value in result["totals"].items())
    # Totals FIRST and only two notices: GitHub caps annotations per step. Never hide totals
    # behind an expanding suite table. The full table and machine-readable JSON are preserved.
    annotation("notice", "Test totals", f"{totals}; commit={actual}")
    annotation("notice", "Test suites", "; ".join(
        f"{name.split('.')[-1]}={row['tests']}" for name, row in result["suites"].items()))
    for problem in result["problems"][:5]:
        annotation("error", "Invalid test evidence", problem)
    # Bounded synthetic test diagnostics remain visible when remote log downloads are unavailable.
    failures = []
    for path in sorted(Path(args.results).glob("TEST-*.xml")):
        try:
            for case in ET.parse(path).getroot().findall("testcase"):
                for kind in ("failure", "error"):
                    detail = case.find(kind)
                    if detail is not None:
                        failures.append((case.get("name", "test"), detail.get("message", kind)))
        except ET.ParseError:
            pass  # inspect_results already failed closed on the malformed file.
    for name, message in failures[:4]:
        annotation("error", "Failing test", f"{name}: {message}"[:1500])
    def cell(value):
        return str(value).replace("|", "\\|").replace("\n", " ").replace("\r", " ")
    lines = ["### Unit test evidence", f"\nCommit: `{actual}`", f"\n{totals}\n",
             "| Suite | Tests | Failures | Errors | Skipped |", "| --- | --- | --- | --- | --- |"]
    for name, row in result["suites"].items():
        lines.append("| " + " | ".join([cell(name)] + [str(row[k]) for k in result["totals"]]) + " |")
    lines += ["\n" + cell(problem) for problem in result["problems"]]
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write("\n".join(lines) + "\n")
    return 0 if result["passed"] else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        annotation("error", "Invalid test evidence", str(error))
        raise SystemExit(1)
