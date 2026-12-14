import json
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

from ci.check_catalog import inspect_catalog
from ci.report_tests import inspect_results
from ci.verify_checkout import verify


class CheckoutTests(unittest.TestCase):
    def test_matching_event_and_requested_head(self):
        self.assertEqual("a" * 40, verify("a" * 40, "a" * 40, "a" * 40))

    def test_merge_or_base_checkout_cannot_pass_for_pr_head(self):
        with self.assertRaisesRegex(ValueError, "Checkout mismatch"):
            verify("a" * 40, "b" * 40)

    def test_wrong_dispatch_revision_cannot_pass(self):
        with self.assertRaisesRegex(ValueError, "Requested SHA mismatch"):
            verify("a" * 40, "a" * 40, "b" * 40)

    def test_missing_or_short_or_unsafe_sha_is_rejected(self):
        for sha in ("", "abc123", "z" * 40, "a" * 40 + "\n::notice::injected"):
            with self.assertRaises(ValueError):
                verify(sha, "a" * 40)
        with self.assertRaises(ValueError):
            verify("a" * 40, "a" * 40, "b" * 7)


class JunitEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.directory = Path(self.temp.name)
        self.addCleanup(self.temp.cleanup)

    def suite(self, name="required.MigrationTest", tests=5, failure=False, skipped=False):
        root = ET.Element("testsuite", name=name, tests=str(tests),
                          failures=str(int(failure)), errors="0", skipped=str(int(skipped)))
        for index in range(tests):
            case = ET.SubElement(root, "testcase", name=f"test-{index}", classname=name)
            if index == 0 and failure:
                ET.SubElement(case, "failure")
            if index == 0 and skipped:
                ET.SubElement(case, "skipped")
        path = self.directory / f"TEST-{name}.xml"
        ET.ElementTree(root).write(path)
        return path

    def inspect(self, required=None):
        return inspect_results(self.directory, required or {"required.MigrationTest": 5})

    def test_complete_suite_passes_with_actual_counts(self):
        self.suite()
        result = self.inspect()
        self.assertTrue(result["passed"])
        self.assertEqual({"tests": 5, "failures": 0, "errors": 0, "skipped": 0}, result["totals"])

    def test_missing_xml_fails_closed(self):
        self.assertFalse(self.inspect()["passed"])

    def test_zero_tests_fails_closed(self):
        self.suite(tests=0)
        self.assertFalse(self.inspect()["passed"])

    def test_missing_migration_suite_fails(self):
        self.suite(name="other.Test")
        self.assertIn("Required suite missing", " ".join(self.inspect()["problems"]))

    def test_class_method_bootstrap_failure_is_not_five_migrations(self):
        self.suite(tests=1, failure=True)
        self.assertFalse(self.inspect()["passed"])

    def test_skipped_and_failed_cases_fail_even_with_test_count_present(self):
        self.suite(skipped=True)
        self.assertFalse(self.inspect()["passed"])
        self.suite(failure=True)
        self.assertFalse(self.inspect()["passed"])

    def test_malformed_xml_and_inconsistent_counters_fail(self):
        path = self.suite()
        path.write_text("<broken")
        self.assertFalse(self.inspect()["passed"])
        path.write_text('<testsuite name="required.MigrationTest" tests="5"/>')
        self.assertFalse(self.inspect()["passed"])

    def test_duplicate_suites_cannot_inflate_coverage(self):
        path = self.suite()
        (self.directory / "TEST-duplicate.xml").write_bytes(path.read_bytes())
        self.assertFalse(self.inspect()["passed"])

    def test_new_tests_are_allowed_above_the_minimum(self):
        self.suite(tests=6)
        self.assertTrue(self.inspect()["passed"])

    def test_full_manifest_includes_every_current_kotlin_test_suite(self):
        manifest = json.loads(Path("ci/required-test-suites.json").read_text())
        for path in Path("app/src/test/java").rglob("*Test.kt"):
            text = path.read_text()
            package = next(line.split()[1] for line in text.splitlines() if line.startswith("package "))
            self.assertIn(f"{package}.{path.stem}", manifest)
            self.assertGreaterEqual(text.count("@Test"), manifest[f"{package}.{path.stem}"])


class CatalogDiagnosticTests(unittest.TestCase):
    def test_valid_expected_song_is_api_success_only(self):
        result = inspect_catalog(json.dumps({"resultCount": 1, "results": [
            {"trackName": "Digits", "artistName": "Young Thug"}]}))
        self.assertTrue(result["passed"])
        self.assertIn("not device/UI", result["message"])

    def test_valid_empty_or_unrelated_results_do_not_pass_acceptance(self):
        for rows in ([], [{"trackName": "Other", "artistName": "Other"}]):
            result = inspect_catalog(json.dumps({"resultCount": len(rows), "results": rows}))
            self.assertFalse(result["passed"])
            self.assertEqual("expected_song", result["stage"])

    def test_transport_and_http_errors_are_separate(self):
        self.assertEqual("transport", inspect_catalog(b"", "000", 28)["stage"])
        self.assertEqual("http", inspect_catalog(b"secret body", "403")["stage"])

    def test_invalid_json_and_schema_have_safe_specific_diagnostics(self):
        for body, stage in ((b"<html>secret raw response</html>", "json"), (b"{}", "schema"),
                            (b'{"resultCount":1,"results":[]}', "schema"),
                            (b'{"resultCount":1,"results":[{}]}', "schema")):
            result = inspect_catalog(body)
            self.assertEqual(stage, result["stage"])
            self.assertNotIn("secret raw response", result["message"])


if __name__ == "__main__":
    unittest.main()
