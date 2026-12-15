import json
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

from ci.check_catalog import compare_catalog, inspect_catalog, select_artist_id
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
    def compare(self, primary, baseline, artist=None, title=None, http_status="200", curl_exit=0,
                baseline_http_status="200", baseline_curl_exit=0):
        # Unmatched queries still need valid envelopes. Every CLI response is required.
        empty = '{"resultCount":0,"results":[]}'
        return compare_catalog(
            {"title_artist": primary, "artist_only": artist if artist is not None else empty,
             "title_only": title if title is not None else empty, "comparison": baseline},
            {"title_artist": http_status, "comparison": baseline_http_status},
            {"title_artist": curl_exit, "comparison": baseline_curl_exit})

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

    def test_song_outside_top_five_passes_app_window_with_rank_evidence(self):
        rows = [{"trackName": "Unrelated", "artistName": "Other"} for _ in range(5)]
        baseline = json.dumps({"resultCount": 5, "results": rows})
        expanded = json.dumps({"resultCount": 6, "results": rows + [
            {"trackName": "Digits", "artistName": "Young Thug"}]})
        result = self.compare(expanded, baseline)
        self.assertTrue(result["passed"])
        self.assertEqual([{"query": "title_artist", "ranks": [6]}], result["expected_matches"])
        self.assertFalse(result["five_result_comparison"]["passed"])
        self.assertEqual(25, result["request_limit"])

    def test_comparison_success_cannot_excuse_failed_acceptance_query(self):
        good = json.dumps({"resultCount": 1, "results": [
            {"trackName": "Digits", "artistName": "Young Thug"}]})
        result = self.compare('{"resultCount":0,"results":[]}', good)
        self.assertFalse(result["passed"])
        self.assertTrue(result["five_result_comparison"]["passed"])
        self.assertFalse(self.compare(good, good, http_status="503")["passed"])

    def test_title_and_artist_must_match_on_the_same_row(self):
        rows = [{"trackName": "Digits", "artistName": "Other"},
                {"trackName": "Other", "artistName": "Young Thug"}]
        result = inspect_catalog(json.dumps({"resultCount": 2, "results": rows}))
        self.assertFalse(result["passed"])
        self.assertEqual(1, result["expected_title_count"])
        self.assertEqual(1, result["expected_artist_count"])

    def test_successful_app_query_does_not_hide_comparison_transport_failure(self):
        body = json.dumps({"resultCount": 1, "results": [
            {"trackName": "Digits", "artistName": "Young Thug"}]})
        result = self.compare(body, b"", baseline_http_status="000", baseline_curl_exit=28)
        self.assertTrue(result["passed"])
        self.assertEqual("transport", result["five_result_comparison"]["stage"])
        self.assertEqual("transport", result["five_result_comparison"]["stage"])

    def test_app_window_and_comparison_diagnostics_do_not_print_other_song_metadata(self):
        body = json.dumps({"resultCount": 1, "results": [
            {"trackName": "private-marker", "artistName": "private-marker"}]})
        result = self.compare(body, body)
        self.assertNotIn("private-marker", json.dumps(result))

    def test_ci_acceptance_window_matches_the_app_default(self):
        import re
        source = Path("app/src/main/java/com/neoplayer/app/data/media/EnrichmentRepository.kt").read_text()
        apple_api = source.split("interface ITunesApi {", 1)[1].split("@JsonClass", 1)[0]
        limit = int(re.search(r'@Query\("limit"\) limit: Int = (\d+)', apple_api).group(1))
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        self.assertEqual(25, limit)
        self.assertIn(f"code=$(fetch_catalog {limit} /tmp/apple-catalog.json 'Young Thug Digits')", workflow)
        self.assertIn("comparison_code=$(fetch_catalog 5 /tmp/apple-catalog-five.json 'Young Thug Digits')", workflow)

    def test_artist_and_title_fallbacks_can_verify_same_expected_song(self):
        empty = '{"resultCount":0,"results":[]}'
        good = json.dumps({"resultCount": 1, "results": [
            {"trackName": "Digits", "artistName": "Young Thug"}]})
        for label in ("artist", "title"):
            result = self.compare(empty, empty, **{label: good})
            self.assertTrue(result["passed"])
            self.assertEqual(label + "_only", result["expected_matches"][0]["query"])

    def test_every_app_query_must_have_valid_envelope_even_if_another_matches(self):
        good = json.dumps({"resultCount": 1, "results": [
            {"trackName": "Digits", "artistName": "Young Thug"}]})
        result = self.compare(good, good, title="<html>blocked</html>")
        self.assertFalse(result["passed"])
        self.assertEqual("json", result["stage"])
        self.assertFalse(compare_catalog({"title_artist": good})["passed"])

    def test_ci_uses_all_three_fixed_queries_with_app_limits_and_pacing(self):
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        for path, term in (("apple-catalog.json", "Young Thug Digits"),
                           ("apple-catalog-artist.json", "Young Thug"),
                           ("apple-catalog-title.json", "Digits")):
            self.assertIn(f"fetch_catalog 25 /tmp/{path} '{term}'", workflow)
        self.assertGreaterEqual(workflow.count("sleep 3.1"), 3)

    def test_artist_id_selection_matches_exact_unambiguous_app_rule(self):
        row = {"trackName": "Other", "artistName": "Young Thug", "artistId": 42}
        body = lambda rows: json.dumps({"resultCount": len(rows), "results": rows})
        self.assertEqual(42, select_artist_id(body([row, row])))
        for rows in ([], [{**row, "artistId": None}], [{**row, "artistId": 0}],
                     [row, {**row, "artistId": 43}], [row, {**row, "artistId": None}],
                     [{**row, "artistId": True}], [{**row, "artistName": "Young Thug Tribute"}]):
            self.assertIsNone(select_artist_id(body(rows)))
        self.assertIsNone(select_artist_id(b"<html>broken</html>"))

    def test_lookup_acceptance_validates_header_then_same_song_pair(self):
        body = json.dumps({"resultCount": 2, "results": [
            {"wrapperType": "artist", "artistName": "Young Thug", "artistId": 42},
            {"wrapperType": "track", "kind": "song", "trackName": "Digits", "artistName": "Young Thug"}]})
        result = inspect_catalog(body, lookup_artist_id=42)
        self.assertTrue(result["passed"]); self.assertEqual(1, result["result_count"])
        self.assertEqual([1], result["expected_match_ranks"])
        self.assertFalse(inspect_catalog(body.replace('"Young Thug"}', '"Other"}'), lookup_artist_id=42)["passed"])

    def test_lookup_header_and_row_types_cannot_be_filtered_to_hide_malformed_data(self):
        header = {"wrapperType": "artist", "artistName": "Young Thug", "artistId": 42}
        song = {"wrapperType": "track", "kind": "song", "trackName": "Digits", "artistName": "Young Thug"}
        for rows in ([song], [header, header, song], [{**header, "artistId": 43}, song],
                     [header, song, {"wrapperType": "collection"}], [header, {**song, "kind": "music-video"}]):
            result = inspect_catalog(json.dumps({"resultCount": len(rows), "results": rows}), lookup_artist_id=42)
            self.assertFalse(result["passed"]); self.assertEqual("schema", result["stage"])
        self.assertEqual("expected_song", inspect_catalog('{"resultCount":0,"results":[]}', lookup_artist_id=42)["stage"])

    def test_artist_slot_lookup_is_acceptance_only_with_valid_envelope(self):
        empty = '{"resultCount":0,"results":[]}'
        lookup = json.dumps({"resultCount": 2, "results": [
            {"wrapperType": "artist", "artistName": "Young Thug", "artistId": 42},
            {"wrapperType": "track", "kind": "song", "trackName": "Digits", "artistName": "Young Thug"}]})
        seed = json.dumps({"resultCount":1,"results":[{"trackName":"Other","artistName":"Young Thug","artistId":42}]})
        bodies = {"title_artist": seed, "artist_only": lookup, "title_only": empty, "comparison": empty}
        result = compare_catalog(bodies, artist_id=42)
        self.assertTrue(result["passed"])
        self.assertEqual("artist_lookup", result["queries"]["artist_only"]["request_kind"])
        self.assertEqual(200, result["queries"]["artist_only"]["request_limit"])
        self.assertFalse(compare_catalog(bodies, artist_id=43)["passed"])
        bodies["title_artist"] = empty
        self.assertEqual("artist_selection", compare_catalog(bodies, artist_id=42)["stage"])

    def test_workflow_lookup_reuses_combined_id_and_app_request_parameters(self):
        workflow = Path(".github/workflows/android-ci.yml").read_text()
        source = Path("app/src/main/java/com/neoplayer/app/data/media/EnrichmentRepository.kt").read_text()
        self.assertIn("select_artist_id(p.read_bytes())", workflow)
        self.assertIn("https://itunes.apple.com/lookup", workflow)
        self.assertIn('--data-urlencode "id=$artist_id"', workflow)
        self.assertIn("--data-urlencode 'limit=200'", workflow)
        self.assertIn('@Query("limit") limit: Int = 200', source)
        self.assertIn("--artist-id \"$artist_id\"", workflow)
        self.assertNotIn("Diagnose Apple", workflow)

    def test_blank_song_fields_are_invalid_not_successful_no_match(self):
        for row in ({"trackName": " ", "artistName": "Young Thug"}, {"trackName": "Digits", "artistName": " "}):
            self.assertEqual("schema", inspect_catalog(json.dumps({"resultCount":1,"results":[row]}))["stage"])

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


class UiContractTests(unittest.TestCase):
    def test_existing_literal_test_tags_survive_library_phase(self):
        import re
        manifest = json.loads(Path("ci/required-test-tags.json").read_text())
        current = set()
        for path in Path("app/src/main/java").rglob("*.kt"):
            current.update(re.findall(r'\.testTag\("([^"\n]+)"\)', path.read_text()))
        self.assertEqual([], sorted(set(manifest["tags"]) - current))
