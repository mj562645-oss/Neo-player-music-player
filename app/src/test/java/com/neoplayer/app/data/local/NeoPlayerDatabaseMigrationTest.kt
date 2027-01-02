package com.neoplayer.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Guards P0-1: removing the destructive migration fallback must never cost a user a single row.
 *
 * Each test builds a database exactly as an older build of the app shipped it (verbatim v1 DDL,
 * captured from the historical entity definitions), writes realistic rows, then opens it through a
 * Room builder wired with the same migration list and the same "no destructive fallback on
 * upgrade" policy as [NeoPlayerDatabase.getInstance]. Room validates the migrated schema itself,
 * so a hand-written migration that drifts from the entities fails here rather than on a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NeoPlayerDatabaseMigrationTest {

    private lateinit var context: Context
    private val openedDatabases = mutableListOf<NeoPlayerDatabase>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        openedDatabases.forEach { runCatching { it.close() } }
        openedDatabases.clear()
    }

    // ---------------------------------------------------------------------------------------
    // Historical schemas
    // ---------------------------------------------------------------------------------------

    /** Verbatim v1 schema (commit 5cd239e), including the index names Room generated for it. */
    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `tracks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`mediaStoreId` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
            "`album` TEXT NOT NULL, `albumArtist` TEXT NOT NULL, `genre` TEXT NOT NULL, " +
            "`year` INTEGER NOT NULL, `trackNumber` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, " +
            "`contentUri` TEXT NOT NULL, `filePath` TEXT NOT NULL, `artworkUri` TEXT, " +
            "`mimeType` TEXT NOT NULL, `bitrate` INTEGER NOT NULL, `sampleRate` INTEGER NOT NULL, " +
            "`sizeBytes` INTEGER NOT NULL, `dateAdded` INTEGER NOT NULL, `playCount` INTEGER NOT NULL, " +
            "`lastPlayedAt` INTEGER NOT NULL, `isFavourite` INTEGER NOT NULL, `moodTag` TEXT NOT NULL, " +
            "`dominantColorArgb` INTEGER NOT NULL, `secondaryColorArgb` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_tracks_contentUri` ON `tracks` (`contentUri`)",
        "CREATE INDEX IF NOT EXISTS `index_tracks_album` ON `tracks` (`album`)",
        "CREATE INDEX IF NOT EXISTS `index_tracks_artist` ON `tracks` (`artist`)",
        "CREATE TABLE IF NOT EXISTS `albums` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, `year` INTEGER NOT NULL, " +
            "`trackCount` INTEGER NOT NULL, `artworkUri` TEXT, `dominantColorArgb` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_albums_title_artist` ON `albums` (`title`, `artist`)",
        "CREATE TABLE IF NOT EXISTS `artists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, `trackCount` INTEGER NOT NULL, `albumCount` INTEGER NOT NULL, " +
            "`artworkUri` TEXT, `isFollowed` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_artists_name` ON `artists` (`name`)",
        "CREATE TABLE IF NOT EXISTS `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `artworkUri` TEXT, " +
            "`isSmart` INTEGER NOT NULL, `moodCategory` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `playlist_track_cross_ref` (`playlistId` INTEGER NOT NULL, " +
            "`trackId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
            "PRIMARY KEY(`playlistId`, `trackId`))",
        "CREATE INDEX IF NOT EXISTS `index_playlist_track_cross_ref_trackId` " +
            "ON `playlist_track_cross_ref` (`trackId`)",
        "CREATE TABLE IF NOT EXISTS `queue_items` (`queueId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`trackId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_queue_items_position` ON `queue_items` (`position`)",
        "CREATE TABLE IF NOT EXISTS `lyrics` (`trackId` INTEGER NOT NULL, `plainLyrics` TEXT NOT NULL, " +
            "`syncedLrc` TEXT NOT NULL, `source` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
            "PRIMARY KEY(`trackId`))",
        "CREATE TABLE IF NOT EXISTS `listening_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`trackId` INTEGER NOT NULL, `trackTitle` TEXT NOT NULL, `artistName` TEXT NOT NULL, " +
            "`albumName` TEXT NOT NULL, `genre` TEXT NOT NULL, `artworkUri` TEXT, " +
            "`durationListenedMs` INTEGER NOT NULL, `playedAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_listening_history_playedAt` ON `listening_history` (`playedAt`)",
        "CREATE INDEX IF NOT EXISTS `index_listening_history_trackId` ON `listening_history` (`trackId`)",
        "CREATE TABLE IF NOT EXISTS `artist_radar` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`artistName` TEXT NOT NULL, `title` TEXT NOT NULL, `releaseType` TEXT NOT NULL, " +
            "`releaseDate` TEXT NOT NULL, `artworkUri` TEXT, `previewUrl` TEXT, `region` TEXT NOT NULL, " +
            "`isTrending` INTEGER NOT NULL, `chartRank` INTEGER NOT NULL, `isRead` INTEGER NOT NULL, " +
            "`discoveredAt` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_radar_artistName_title` " +
            "ON `artist_radar` (`artistName`, `title`)"
    )

    /** The five columns MIGRATION_1_2 adds — applied to build an authentic v2 database. */
    private val schema1To2 = listOf(
        "ALTER TABLE tracks ADD COLUMN originalFileName TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE tracks ADD COLUMN currentFileName TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE tracks ADD COLUMN situationTag TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE artists ADD COLUMN bio TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE artists ADD COLUMN deezerArtistId INTEGER NOT NULL DEFAULT 0"
    )

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private fun createLegacyDatabase(name: String, version: Int, statements: List<String>): File {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            statements.forEach { db.execSQL(it) }
            db.version = version
        } finally {
            db.close()
        }
        return file
    }

    /** Opens with the exact migration list and upgrade policy the shipped app uses. */
    private fun openCurrent(name: String): NeoPlayerDatabase {
        val database = Room.databaseBuilder(context, NeoPlayerDatabase::class.java, name)
            .addMigrations(*NeoPlayerDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        openedDatabases += database
        return database
    }

    /** Raw row count so the assertions do not depend on Flow/executor timing under Robolectric. */
    private fun rowCount(database: NeoPlayerDatabase, table: String): Int {
        var count = -1
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0)
            }
        }
        return count
    }

    private fun rawString(database: NeoPlayerDatabase, sql: String): String? {
        var value: String? = null
        database.openHelper.readableDatabase.query(sql).use { cursor ->
            if (cursor.moveToFirst()) {
                value = cursor.getString(0)
            }
        }
        return value
    }

    private fun seedV1Rows(file: File, includeV2Columns: Boolean = false) {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            val extraTrackColumns = if (includeV2Columns) ", originalFileName, currentFileName, situationTag" else ""
            val extraTrackValues = if (includeV2Columns) ", 'city.mp3', 'city.mp3', ''" else ""
            val extraArtistColumns = if (includeV2Columns) ", bio, deezerArtistId" else ""
            val extraArtistValues = if (includeV2Columns) ", '', 0" else ""
            db.execSQL(
                "INSERT INTO tracks (id, mediaStoreId, title, artist, album, albumArtist, genre, year, " +
                    "trackNumber, durationMs, contentUri, filePath, artworkUri, mimeType, bitrate, " +
                    "sampleRate, sizeBytes, dateAdded, playCount, lastPlayedAt, isFavourite, moodTag, " +
                    "dominantColorArgb, secondaryColorArgb$extraTrackColumns) VALUES " +
                    "(7, 7007, 'City Boys', 'Burna Boy', 'I Told Them...', 'Burna Boy', 'Afrobeats', 2023, " +
                    "4, 178000, 'content://media/external/audio/media/7007', '/storage/emulated/0/Music/city.mp3', " +
                    "NULL, 'audio/mpeg', 320, 44100, 4096, 1700000000000, 12, 1700000500000, 1, 'energetic', " +
                    "-1234567, -7654321$extraTrackValues)"
            )
            db.execSQL(
                "INSERT INTO artists (id, name, trackCount, albumCount, artworkUri, isFollowed$extraArtistColumns) " +
                    "VALUES (3, 'Burna Boy', 14, 2, NULL, 1$extraArtistValues)"
            )
            db.execSQL(
                "INSERT INTO albums (id, title, artist, year, trackCount, artworkUri, dominantColorArgb) " +
                    "VALUES (2, 'I Told Them...', 'Burna Boy', 2023, 12, NULL, -1234567)"
            )
            db.execSQL(
                "INSERT INTO playlists (id, name, description, artworkUri, isSmart, moodCategory, createdAt) " +
                    "VALUES (5, 'Late Night', 'kept', NULL, 0, 'chill', 1700000000100)"
            )
            db.execSQL(
                "INSERT INTO playlist_track_cross_ref (playlistId, trackId, position) VALUES (5, 7, 0)"
            )
            db.execSQL(
                "INSERT INTO queue_items (queueId, trackId, position, addedAt) VALUES (1, 7, 0, 1700000000200)"
            )
            db.execSQL(
                "INSERT INTO lyrics (trackId, plainLyrics, syncedLrc, source, updatedAt) " +
                    "VALUES (7, 'sing it', '[00:01.00]sing it', 'LRCLIB', 1700000000300)"
            )
            db.execSQL(
                "INSERT INTO listening_history (id, trackId, trackTitle, artistName, albumName, genre, " +
                    "artworkUri, durationListenedMs, playedAt) VALUES " +
                    "(9, 7, 'City Boys', 'Burna Boy', 'I Told Them...', 'Afrobeats', NULL, 174000, 1700000000400)"
            )
            db.execSQL(
                "INSERT INTO artist_radar (id, artistName, title, releaseType, releaseDate, artworkUri, " +
                    "previewUrl, region, isTrending, chartRank, isRead, discoveredAt) VALUES " +
                    "(4, 'Burna Boy', 'New Single', 'Single', '2024-01-01', NULL, NULL, 'US', 1, 3, 0, 1700000000500)"
            )
        } finally {
            db.close()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Tests
    // ---------------------------------------------------------------------------------------

    @Test
    fun `migration list covers every step up to the current version`() {
        // If a version 4 ever ships without MIGRATION_3_4, this list and the @Database version
        // drift apart and this guardrail fails before a user ever sees a crash or a wipe.
        val pairs = NeoPlayerDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }.toSet()
        assertEquals(
            "every step up to the current version needs a migration",
            setOf(1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9),
            pairs
        )

        // The database opens at the version this migration chain ends on: reaching it from v1
        // proves the chain is complete for the shipped builder configuration.
        val name = "migration-chain.db"
        createLegacyDatabase(name, 1, v1Schema)
        val database = openCurrent(name)
        val currentVersion = database.openHelper.readableDatabase.version
        assertEquals(
            "the migration chain must land on the newest migration's end version",
            NeoPlayerDatabase.ALL_MIGRATIONS.maxOf { it.endVersion },
            currentVersion
        )
    }

    @Test
    fun `migrating version 1 to latest keeps every row and adds the new columns`() = runBlocking {
        val name = "migration-v1.db"
        val file = createLegacyDatabase(name, 1, v1Schema)
        seedV1Rows(file)

        val database = openCurrent(name)

        // Tracks survived, including play history and favourite state.
        val track = database.trackDao().getTrackById(7)
        assertNotNull("the user's track must survive the upgrade", track)
        assertEquals("City Boys", track!!.title)
        assertEquals("Burna Boy", track.artist)
        assertEquals(12, track.playCount)
        assertEquals(1_700_000_500_000L, track.lastPlayedAt)
        assertTrue(track.isFavourite)
        // Columns added by MIGRATION_1_2 take their defaults, never null.
        assertEquals("", track.originalFileName)
        assertEquals("", track.currentFileName)
        assertEquals("", track.situationTag)

        // Playlists, lyrics, queue, history and radar all survive.
        assertNotNull(database.playlistDao().getPlaylistByName("Late Night"))
        assertEquals("sing it", database.lyricsDao().getLyricsForTrack(7)?.plainLyrics)
        assertEquals(listOf(7L), database.queueDao().getQueueTracksOnce().map { it.id })
        assertEquals(1, database.listeningHistoryDao().getAllHistoryOnce().size)
        assertEquals(1, rowCount(database, "artist_radar"))

        // Playlist membership still points at the surviving track.
        assertEquals(
            "7",
            rawString(
                database,
                "SELECT trackId FROM playlist_track_cross_ref WHERE playlistId = 5 LIMIT 1"
            )
        )

        // Artist row is present with the defaults from MIGRATION_1_2.
        val artist = database.artistDao().getArtistByName("Burna Boy")
        assertNotNull(artist)
        assertEquals("", artist!!.bio)
        assertEquals(0L, artist.deezerArtistId)
        assertTrue(artist.isFollowed)

        // download_records exists and is empty after MIGRATION_2_3.
        assertEquals(0, database.downloadDao().getRecordsOnce().size)
    }

    @Test
    fun `migrating version 2 to latest keeps artist profile data and adds download records`() = runBlocking {
        val name = "migration-v2.db"
        val file = createLegacyDatabase(name, 2, v1Schema + schema1To2)
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL(
                "INSERT INTO artists (id, name, trackCount, albumCount, artworkUri, isFollowed, bio, " +
                    "deezerArtistId) VALUES (1, 'Drake', 9, 1, NULL, 0, 'Toronto rapper', 246791)"
            )
            db.execSQL(
                "INSERT INTO tracks (id, mediaStoreId, title, artist, album, albumArtist, genre, year, " +
                    "trackNumber, durationMs, contentUri, filePath, originalFileName, currentFileName, " +
                    "artworkUri, mimeType, bitrate, sampleRate, sizeBytes, dateAdded, playCount, " +
                    "lastPlayedAt, isFavourite, moodTag, situationTag, dominantColorArgb, secondaryColorArgb) " +
                    "VALUES (11, 8001, 'Rich Flex', 'Drake', 'Her Loss', 'Drake', 'Hip-Hop', 2022, 1, 231000, " +
                    "'content://media/external/audio/media/8001', '/storage/emulated/0/Music/rich.mp3', " +
                    "'rich.mp3', 'rich.mp3', NULL, 'audio/mpeg', 320, 44100, 5000, 1700000000000, 3, " +
                    "1700000100000, 0, '', 'workout', -1, -2)"
            )
        } finally {
            db.close()
        }

        val database = openCurrent(name)

        val artist = database.artistDao().getArtistByName("Drake")
        assertNotNull(artist)
        assertEquals("Toronto rapper", artist!!.bio)
        assertEquals(246791L, artist.deezerArtistId)

        val track = database.trackDao().getTrackById(11)
        assertNotNull(track)
        assertEquals("rich.mp3", track!!.currentFileName)
        assertEquals("workout", track.situationTag)

        // The brand-new table from MIGRATION_2_3 is usable straight away.
        assertEquals(0, database.downloadDao().getRecordsOnce().size)
    }

    @Test
    fun `migrating from version 1 all the way to the current version works in one hop`() = runBlocking {
        val name = "migration-v1-to-latest.db"
        createLegacyDatabase(name, 1, v1Schema)

        // Fresh install path for a user whose phone was on the very first release.
        val database = openCurrent(name)
        database.trackDao().insertTrack(
            TrackEntity(
                title = "Brand New",
                artist = "Someone",
                album = "Somewhere",
                contentUri = "content://media/external/audio/media/999"
            )
        )
        assertEquals(1, database.trackDao().getAllTracksOnce().size)
    }

    @Test
    fun `a missing upgrade migration fails loudly instead of wiping the library`() {
        val name = "migration-missing.db"
        val file = createLegacyDatabase(name, 1, v1Schema)
        seedV1Rows(file)

        // Same policy as NeoPlayerDatabase.getInstance, but deliberately without MIGRATION_1_2.
        val database = Room.databaseBuilder(context, NeoPlayerDatabase::class.java, name)
            .addMigrations(NeoPlayerDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        openedDatabases += database

        try {
            database.openHelper.writableDatabase
            fail("Room must throw when an upgrade migration is missing, not drop the user's data")
        } catch (expected: Exception) {
            // Expected: Room refuses to open rather than silently rebuilding the schema. Check the
            // message so an unrelated failure cannot masquerade as the guardrail working.
            val message = expected.message.orEmpty()
            assertTrue(
                "expected a missing-migration failure, got: $message",
                message.contains("migration", ignoreCase = true)
            )
        }

        // The user's rows are still on disk after the failure.
        val check = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            check.rawQuery("SELECT COUNT(*) FROM tracks WHERE id = 7", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("track row must still exist after the failed upgrade", 1, cursor.getInt(0))
            }
        } finally {
            check.close()
        }
    }
    @Test fun `version 3 migration preserves every legacy table and initializes availability`() = runBlocking {
        val statements = javaClass.getResource("/schema-v3.sql")!!.readText().lines().filter { it.isNotBlank() }
        val name = "migration-v3-v4.db"
        val file = createLegacyDatabase(name, 3, statements)
        seedV1Rows(file, includeV2Columns = true)
        val raw = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            val names = mutableListOf<String>(); val values = mutableListOf<String>()
            raw.rawQuery("PRAGMA table_info(download_records)", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val column = cursor.getString(1); names += "`$column`"
                    values += if (column == "id") "55" else if (cursor.getString(2) == "INTEGER") "0" else "'kept'"
                }
            }
            raw.execSQL("INSERT INTO download_records (${names.joinToString()}) VALUES (${values.joinToString()})")
        } finally { raw.close() }
        val current = openCurrent(name)
        val row = current.trackDao().getTrackById(7)!!
        assertEquals("AVAILABLE", row.availability); assertEquals("", row.mediaVolume)
        assertEquals("", row.audioFingerprint); assertTrue(row.isFavourite); assertEquals(12, row.playCount)
        assertEquals(listOf(7L), current.queueDao().getQueueTracksOnce().map { it.id })
        assertEquals(1, current.listeningHistoryDao().getAllHistoryOnce().size)
        assertEquals("sing it", current.lyricsDao().getLyricsForTrack(7)!!.plainLyrics)
        assertNotNull(current.playlistDao().getPlaylistByName("Late Night"))
        assertEquals("kept", current.downloadDao().getRecordsOnce().single().requestKey)
        assertTrue(current.librarySyncDao().checkpoints().isEmpty())
    }

    @Test fun `unsupported downgrade fails without erasing existing rows`() {
        val statements = javaClass.getResource("/schema-v3.sql")!!.readText().lines().filter { it.isNotBlank() }
        val name = "migration-downgrade.db"
        val file = createLegacyDatabase(name, NeoPlayerDatabase.ALL_MIGRATIONS.maxOf { it.endVersion } + 1, statements)
        seedV1Rows(file, includeV2Columns = true)
        try { openCurrent(name).openHelper.writableDatabase; fail("downgrade was allowed to erase data") }
        catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("migration", ignoreCase = true))
        }
        val raw = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try { raw.rawQuery("SELECT title FROM tracks WHERE id=7", null).use { assertTrue(it.moveToFirst()); assertEquals("City Boys", it.getString(0)) } }
        finally { raw.close() }
    }

    @Test fun `version 4 migration preserves identities and adds empty operation ledger and exclusions`() = runBlocking {
        val statements = javaClass.getResource("/schema-v4.sql")!!.readText().lines().filter { it.isNotBlank() }
        val name = "migration-v4-v5.db"
        val file = createLegacyDatabase(name, 4, statements)
        seedV1Rows(file, includeV2Columns = true)
        val current = openCurrent(name)
        val row = current.trackDao().getTrackById(7)!!
        assertEquals(false, row.isExcluded)
        assertEquals(12, row.playCount)
        assertTrue(row.isFavourite)
        assertEquals("sing it", current.lyricsDao().getLyricsForTrack(7)!!.plainLyrics)
        assertEquals("7", rawString(current, "SELECT trackId FROM playlist_track_cross_ref WHERE playlistId=5"))
        assertEquals(1, current.listeningHistoryDao().getAllHistoryOnce().size)
        assertTrue(current.fileOperationDao().active().isEmpty())
        current.trackDao().setExcluded(listOf(7), true)
        current.fileOperationDao().insert(listOf(FileOperationEntity("durable",7,row.contentUri,"DELETE",0,"AWAITING_CONSENT")))
        current.close()
        val reopened = openCurrent(name)
        assertTrue(reopened.trackDao().getTrackById(7)!!.isExcluded)
        assertEquals("durable", reopened.fileOperationDao().active().single().operationId)
    }

    @Test fun `version 5 to 6 preserves legacy history operations and playlists without fabricated measured stats`() = runBlocking {
        val statements = javaClass.getResource("/schema-v5.sql")!!.readText().lines().filter { it.isNotBlank() }
        val name = "migration-v5-v6.db"
        val file = createLegacyDatabase(name, 5, statements)
        seedV1Rows(file, includeV2Columns = true)
        val current = openCurrent(name)
        assertEquals(12,current.trackDao().getTrackById(7)!!.playCount)
        assertEquals(1,current.listeningHistoryDao().getAllHistoryOnce().size)
        assertEquals("7",rawString(current,"SELECT trackId FROM playlist_track_cross_ref WHERE playlistId=5"))
        assertTrue(current.intelligenceDao().stats().isEmpty())
        assertTrue(current.intelligenceDao().features().isEmpty())
        assertEquals(0L,current.intelligenceDao().epoch())
        current.intelligenceDao().saveStats(ListeningStatsEntity(7,plays=2,completions=1,skips=1,listenedMs=30000))
        current.close()
        assertEquals(30000L,openCurrent(name).intelligenceDao().stat(7)!!.listenedMs)
    }

    @Test fun `version 6 to 7 preserves songs and queue with nullable hook cache`() = runBlocking {
        val statements = javaClass.getResource("/schema-v6.sql")!!.readText().lines().filter { it.isNotBlank() }
        val name = "migration-v6-v7.db"
        val file = createLegacyDatabase(name, 6, statements)
        seedV1Rows(file, includeV2Columns = true)
        val current = openCurrent(name)
        val track = current.trackDao().getTrackById(7)!!
        assertNull(track.catchyStartMs)
        assertEquals(12, track.playCount)
        assertEquals(listOf(7L), current.queueDao().getQueueTracksOnce().map { it.id })
        current.trackDao().cacheHook(7, track.contentUri, track.durationMs, track.dateModifiedSeconds, track.sizeBytes, 30_000)
        current.close()
        assertEquals(30_000L, openCurrent(name).trackDao().getTrackById(7)!!.catchyStartMs)
    }

    @Test fun `durable replay migration preserves retained events without inventing release years`() = runBlocking {
        val name = "migration-replay-ledger.db"
        val file = createLegacyDatabase(name, 1, v1Schema)
        seedV1Rows(file, includeV2Columns = false)
        val current = openCurrent(name)
        val event = current.playEventDao().introTrack(0, Long.MAX_VALUE)!!
        assertEquals(9L, event.id); assertEquals("City Boys", event.title)
        assertNull(event.releaseYear); assertNull(event.playlistId)
        assertEquals(174000L, event.durationPlayedMs)
        assertEquals(1, current.listeningHistoryDao().getAllHistoryOnce().size)
    }

    @Test fun `version8 migration pins default target without losing pending operations or favourites`() = runBlocking {
        val schema=org.json.JSONObject(javaClass.getResource("/schema-v8.json")!!.readText()).getJSONObject("database")
        val entities=schema.getJSONArray("entities")
        val statements=mutableListOf<String>()
        for(index in 0 until entities.length()) {
            val entity=entities.getJSONObject(index)
            statements+=entity.getString("createSql").replace("\${TABLE_NAME}",entity.getString("tableName"))
            val indices=entity.optJSONArray("indices") ?: org.json.JSONArray()
            for(j in 0 until indices.length()) statements+=indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}",entity.getString("tableName"))
        }
        val name="migration8-delete.db"
        val file=createLegacyDatabase(name,8,statements)
        SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READWRITE).use { old ->
            old.execSQL("INSERT INTO file_operations(operationId,trackId,contentUri,action,position,state,message,createdAt) VALUES('pending',42,'content://media/external/audio/media/42','DELETE',0,'AWAITING_CONSENT','token',1)")
        }
        val current=openCurrent(name)
        val pending=current.fileOperationDao().active().single()
        assertEquals("pending",pending.operationId);assertEquals("token",pending.message)
        assertEquals("",pending.targetUri);assertEquals("AWAITING_CONSENT",pending.state)
        assertEquals(9,current.openHelper.readableDatabase.version)
    }

}
