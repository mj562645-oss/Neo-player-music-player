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
        ArtistRadarEntity::class
    ],
    version = 2,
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

        fun getInstance(context: Context): NeoPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeoPlayerDatabase::class.java,
                    "neo_player.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
