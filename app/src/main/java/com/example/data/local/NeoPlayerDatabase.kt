package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        QueueItemEntity::class,
        LyricsEntity::class,
        ListeningHistoryEntity::class,
        ArtistRadarEntity::class,
        DownloadRecordEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NeoPlayerDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao
    abstract fun artistRadarDao(): ArtistRadarDao
    abstract fun downloadDao(): DownloadDao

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
         * Only adds a brand-new table, so existing libraries are untouched. Destructive fallback
         * still covers users who skipped a version.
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

        fun getInstance(context: Context): NeoPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeoPlayerDatabase::class.java,
                    "neo_player.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
