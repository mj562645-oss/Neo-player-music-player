package com.neoplayer.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class, PlayEventEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        QueueItemEntity::class,
        LyricsEntity::class,
        ListeningHistoryEntity::class,
        ArtistRadarEntity::class,
        DownloadRecordEntity::class,
        LibrarySyncCheckpoint::class,
        FileOperationEntity::class,
        ListeningStatsEntity::class, MeasuredSessionEntity::class, TrackFeatureEntity::class,
        GenerationRunEntity::class, RadioSessionEntity::class, IntelligenceStateEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class NeoPlayerDatabase : RoomDatabase() {
    abstract fun playEventDao(): PlayEventDao
    abstract fun trackDao(): TrackDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao
    abstract fun artistRadarDao(): ArtistRadarDao
    abstract fun downloadDao(): DownloadDao
    abstract fun librarySyncDao(): LibrarySyncDao

    abstract fun fileOperationDao(): FileOperationDao

    abstract fun intelligenceDao(): IntelligenceDao

    companion object {
        @Volatile
        private var INSTANCE: NeoPlayerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN originalFileName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN currentFileName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN situationTag TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE artists ADD COLUMN bio TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE artists ADD COLUMN deezerArtistId INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Only adds a brand-new table, so existing libraries are untouched.
         *
         * There is deliberately no destructive fallback on upgrade: a missing migration must fail
         * loudly (see the builder below) rather than silently drop the user's library.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `download_records` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`requestKey` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, " +
                        "`album` TEXT NOT NULL, " +
                        "`providerId` TEXT NOT NULL, " +
                        "`providerName` TEXT NOT NULL, " +
                        "`licenseLabel` TEXT NOT NULL, " +
                        "`licenseUrl` TEXT NOT NULL, " +
                        "`permalink` TEXT NOT NULL, " +
                        "`artworkUrl` TEXT NOT NULL, " +
                        "`audioUrl` TEXT NOT NULL, " +
                        "`refreshToken` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`progressPercent` INTEGER NOT NULL, " +
                        "`statusMessage` TEXT NOT NULL, " +
                        "`bytesDownloaded` INTEGER NOT NULL, " +
                        "`totalBytes` INTEGER NOT NULL, " +
                        "`fileExtension` TEXT NOT NULL, " +
                        "`mimeType` TEXT NOT NULL, " +
                        "`savedFileName` TEXT NOT NULL, " +
                        "`savedUri` TEXT NOT NULL, " +
                        "`savedPath` TEXT NOT NULL, " +
                        "`collectionLabel` TEXT NOT NULL, " +
                        "`trackId` INTEGER NOT NULL, " +
                        "`isDuplicate` INTEGER NOT NULL, " +
                        "`errorMessage` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "`completedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_download_records_requestKey` ON `download_records` (`requestKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_download_records_createdAt` " +
                        "ON `download_records` (`createdAt`)"
                )
            }
        }

        /**
         * Every migration the app can currently apply, in order. Kept in one place so the runtime
         * builder and the migration tests can never drift apart.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN availability TEXT NOT NULL DEFAULT 'AVAILABLE'")
                for (column in listOf("mediaVolume", "mediaVersion", "relativePath", "audioFingerprint")) {
                    db.execSQL("ALTER TABLE tracks ADD COLUMN $column TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE tracks ADD COLUMN dateModifiedSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN mediaGeneration INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS library_sync_checkpoints (volume TEXT NOT NULL PRIMARY KEY, version TEXT NOT NULL, generation INTEGER NOT NULL)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN isExcluded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS file_operations (operationId TEXT NOT NULL, trackId INTEGER NOT NULL, contentUri TEXT NOT NULL, action TEXT NOT NULL, position INTEGER NOT NULL, state TEXT NOT NULL, message TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(operationId, trackId))")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS listening_stats (trackId INTEGER NOT NULL PRIMARY KEY, plays INTEGER NOT NULL, completions INTEGER NOT NULL, skips INTEGER NOT NULL, replays INTEGER NOT NULL, listenedMs INTEGER NOT NULL, lastPlayedAt INTEGER NOT NULL, lastSkippedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS measured_sessions (token TEXT NOT NULL PRIMARY KEY, trackId INTEGER NOT NULL, epoch INTEGER NOT NULL, startedAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, listenedMs INTEGER NOT NULL, coveredMs INTEGER NOT NULL, qualified INTEGER NOT NULL, completed INTEGER NOT NULL, skipped INTEGER NOT NULL, replay INTEGER NOT NULL, finished INTEGER NOT NULL, endReason TEXT NOT NULL, historyId INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS track_features (trackId INTEGER NOT NULL PRIMARY KEY, signature TEXT NOT NULL, tempoBpm REAL, energy REAL, mood TEXT NOT NULL, provenance TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS generation_runs (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, context TEXT NOT NULL, createdAt INTEGER NOT NULL, algorithm TEXT NOT NULL, inputSignature TEXT NOT NULL, trackIdsJson TEXT NOT NULL, explanationsJson TEXT NOT NULL, description TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_generation_runs_kind_context_createdAt ON generation_runs (kind, context, createdAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS radio_sessions (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, seed TEXT NOT NULL, seenIdsJson TEXT NOT NULL, active INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS intelligence_state (id INTEGER NOT NULL PRIMARY KEY, epoch INTEGER NOT NULL)")
                db.execSQL("INSERT INTO intelligence_state (id, epoch) VALUES (1, 0)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN catchyStartMs INTEGER")
            }
        }

        /** Additive durable Replay ledger. Legacy metadata years/provenance were not captured. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE measured_sessions ADD COLUMN playlistId INTEGER DEFAULT NULL")
                db.execSQL("CREATE TABLE IF NOT EXISTS play_events (id INTEGER NOT NULL PRIMARY KEY, trackId INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, genre TEXT NOT NULL, releaseYear INTEGER, playlistId INTEGER, source TEXT NOT NULL, timestamp INTEGER NOT NULL, durationPlayedMs INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_timestamp ON play_events (timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_trackId ON play_events (trackId)")
                // Preserve retained history only; never fabricate missing historical events or years.
                db.execSQL("INSERT INTO play_events SELECT id, trackId, trackTitle, artistName, albumName, genre, NULL, NULL, 'LOCAL', playedAt, durationListenedMs FROM listening_history")
            }
        }

        /** Pin the provider target before consent, without altering any song/library data. */
        val MIGRATION_8_9 = object : Migration(8,9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE file_operations ADD COLUMN targetUri TEXT NOT NULL DEFAULT ''")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)

        fun getInstance(context: Context): NeoPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeoPlayerDatabase::class.java,
                    "neo_player.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    // Never drop user data on an upgrade. A missing migration path must throw
                    // (IllegalStateException from Room) so it is caught in CI/dev instead of
                    // silently wiping every track, playlist, lyric and play history row.
                    // Downgrades also fail closed; never erase a user's library to open an older APK.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
