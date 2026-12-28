"""Executable SQLite coverage of the actual additive migration and DAO SQL (no Android SDK)."""
import json
import re
import sqlite3
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LOCAL = ROOT / "app/src/main/java/com/neoplayer/app/data/local"


class ReplayLedgerSqlTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        schema = json.loads((ROOT / "app/schemas/com.neoplayer.app.data.local.NeoPlayerDatabase/7.json").read_text())
        for entity in schema["database"]["entities"]:
            self.db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
            for index in entity.get("indices", []):
                self.db.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        self.db.execute("INSERT INTO listening_history VALUES (9, 3, 'Title', 'Artist', 'Album', 'Ambient', NULL, 30000, 1234)")
        migration = (LOCAL / "NeoPlayerDatabase.kt").read_text().split("val MIGRATION_7_8 =", 1)[1].split("val ALL_MIGRATIONS", 1)[0]
        for sql in re.findall(r'db.execSQL\("([^"\n]+)"\)', migration):
            self.db.execute(sql)
        source = (LOCAL / "PlayEventEntity.kt").read_text()
        self.queries = dict((method, sql) for sql, method in re.findall(r'@Query\("([^"\n]+)"\)\s+(?:suspend )?fun (\w+)', source))

    def tearDown(self):
        self.db.close()

    def test_migration_retains_legacy_snapshot_without_fabricating_metadata(self):
        row = self.db.execute("SELECT id, title, releaseYear, playlistId, source, durationPlayedMs FROM play_events").fetchone()
        self.assertEqual((9, "Title", None, None, "LOCAL", 30000), row)
        self.assertEqual((1,), self.db.execute("SELECT COUNT(*) FROM listening_history").fetchone())

    def test_checkpoint_duration_never_regresses(self):
        query = self.queries["updateDuration"]
        for millis in (40000, 30000, 40000):
            self.db.execute(query, {"id": 9, "millis": millis})
        self.assertEqual((40000,), self.db.execute("SELECT durationPlayedMs FROM play_events").fetchone())

    def test_ledger_survives_history_and_library_removal(self):
        self.db.execute("DELETE FROM listening_history")
        self.db.execute("DELETE FROM tracks")
        self.assertEqual((1,), self.db.execute("SELECT COUNT(*) FROM play_events").fetchone())

    def test_window_is_half_open_and_totals_are_exact(self):
        result = self.db.execute(self.queries["totals"], {"start": 1234, "end": 1235}).fetchone()
        self.assertEqual((30000, 1, 1, 1, 1, 0), result)
        self.assertEqual((0, 0, 0, 0, 0, 0), self.db.execute(self.queries["totals"], {"start": 0, "end": 1234}).fetchone())

    def test_every_window_query_parses_against_actual_schema(self):
        for name, query in self.queries.items():
            if ":start" in query:
                with self.subTest(query=name):
                    self.db.execute(query, {"start": 0, "end": 5000}).fetchall()

    def test_playlist_rank_requires_five_explicit_provenance_rows(self):
        query = self.queries["topPlaylists"]
        self.assertEqual([], self.db.execute(query, {"start": 0, "end": 5000}).fetchall())
        self.db.execute("UPDATE play_events SET playlistId=6")
        for index in range(10, 14):
            self.db.execute("INSERT INTO play_events SELECT ?, trackId, title, artist, album, genre, releaseYear, playlistId, source, timestamp, durationPlayedMs FROM play_events WHERE id=9", (index,))
        self.assertEqual([("6", 5, 150000)], self.db.execute(query, {"start": 0, "end": 5000}).fetchall())

    def test_explicit_reset_deletes_ledger(self):
        self.db.execute(self.queries["clear"])
        self.assertEqual((0,), self.db.execute("SELECT COUNT(*) FROM play_events").fetchone())


if __name__ == "__main__":
    unittest.main()
