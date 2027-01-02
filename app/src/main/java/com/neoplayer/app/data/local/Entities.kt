package com.neoplayer.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["contentUri"], unique = true),
        Index(value = ["album"]),
        Index(value = ["artist"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaStoreId: Long = 0L,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val genre: String = "Other",
    val year: Int = 0,
    val trackNumber: Int = 0,
    val durationMs: Long = 0L,
    val contentUri: String,
    val catchyStartMs: Long? = null,
    val filePath: String = "",
    val originalFileName: String = "",
    val currentFileName: String = "",
    val artworkUri: String? = null,
    val mimeType: String = "audio/mpeg",
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val sizeBytes: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val isFavourite: Boolean = false,
    val moodTag: String = "",
    val situationTag: String = "",
    val dominantColorArgb: Int = 0xFF2B1B24.toInt(),
    val secondaryColorArgb: Int = 0xFF1A1E2E.toInt(),
    // Unavailable identities remain for playlist/history recovery, never in playable queries.
    @ColumnInfo(defaultValue = "'AVAILABLE'") val availability: String = "AVAILABLE",
    @ColumnInfo(defaultValue = "''") val mediaVolume: String = "",
    @ColumnInfo(defaultValue = "''") val mediaVersion: String = "",
    @ColumnInfo(defaultValue = "''") val relativePath: String = "",
    @ColumnInfo(defaultValue = "0") val dateModifiedSeconds: Long = 0,
    @ColumnInfo(defaultValue = "0") val mediaGeneration: Long = 0,
    @ColumnInfo(defaultValue = "''") val audioFingerprint: String = "",
    @ColumnInfo(defaultValue = "0") val isExcluded: Boolean = false
)

@Serializable
@Entity(
    tableName = "albums",
    indices = [Index(value = ["title", "artist"], unique = true)]
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val artist: String,
    val year: Int = 0,
    val trackCount: Int = 0,
    val artworkUri: String? = null,
    val dominantColorArgb: Int = 0xFF2B1B24.toInt()
)

@Serializable
@Entity(
    tableName = "artists",
    indices = [Index(value = ["name"], unique = true)]
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val trackCount: Int = 0,
    val albumCount: Int = 0,
    val artworkUri: String? = null,
    val isFollowed: Boolean = false,
    val bio: String = "",
    val deezerArtistId: Long = 0L
)

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val artworkUri: String? = null,
    val isSmart: Boolean = false,
    val moodCategory: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("trackId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int = 0
)

@Entity(
    tableName = "queue_items",
    indices = [Index("position")]
)
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val queueId: Long = 0L,
    val trackId: Long,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackId: Long,
    val plainLyrics: String = "",
    val syncedLrc: String = "",
    val source: String = "Local",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "listening_history",
    indices = [Index("playedAt"), Index("trackId")]
)
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: Long,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val genre: String,
    val artworkUri: String? = null,
    val durationListenedMs: Long,
    val playedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "artist_radar",
    indices = [Index(value = ["artistName", "title"], unique = true)]
)
data class ArtistRadarEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val artistName: String,
    val title: String,
    val releaseType: String = "Single",
    val releaseDate: String = "",
    val artworkUri: String? = null,
    val previewUrl: String? = null,
    val region: String = "US",
    val isTrending: Boolean = false,
    val chartRank: Int = 0,
    val isRead: Boolean = false,
    val discoveredAt: Long = System.currentTimeMillis()
)

/**
 * One row per download Neo Player has ever attempted, so the Download Manager can show real
 * history, file size, format, storage location and duplicate detection across app restarts.
 *
 * [status] is one of: QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED.
 */
@Entity(
    tableName = "download_records",
    indices = [Index(value = ["requestKey"], unique = true), Index("createdAt")]
)
data class DownloadRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** Stable identity of the request (provider + catalogue id) so duplicates are detectable. */
    val requestKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val licenseLabel: String = "",
    val licenseUrl: String = "",
    val permalink: String = "",
    val artworkUrl: String = "",
    /** The exact audio address that was queued, so pause/resume/retry never need the catalogue. */
    val audioUrl: String = "",
    /**
     * Opaque hint used to re-derive an address when the queued one expires
     * (`saavn:<songId>` for JioSaavn catalogue items, blank otherwise).
     */
    val refreshToken: String = "",
    val status: String = "QUEUED",
    val progressPercent: Int = 0,
    val statusMessage: String = "Queued",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val fileExtension: String = "",
    val mimeType: String = "",
    val savedFileName: String = "",
    val savedUri: String = "",
    val savedPath: String = "",
    val collectionLabel: String = "Music/NeoPlayer",
    val trackId: Long = 0L,
    val isDuplicate: Boolean = false,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

/** Last complete, stable enumeration of one concrete MediaStore volume. */
@Entity(tableName = "library_sync_checkpoints")
data class LibrarySyncCheckpoint(
    @PrimaryKey val volume: String,
    val version: String,
    val generation: Long
)

/** Durable, ordered ledger; no foreign key cascade can erase the result of a file operation. */
@Entity(tableName = "file_operations", primaryKeys = ["operationId", "trackId"])
data class FileOperationEntity(
    val operationId: String,
    val trackId: Long,
    val contentUri: String,
    val action: String,
    val position: Int,
    val state: String = "READY",
    val message: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Source URI remains the identity guard; target is pinned before Android consent. */
    @ColumnInfo(defaultValue = "''") val targetUri: String = ""
)

@Entity(tableName = "listening_stats")
data class ListeningStatsEntity(
    @PrimaryKey val trackId: Long,
    val plays: Int = 0, val completions: Int = 0, val skips: Int = 0, val replays: Int = 0,
    val listenedMs: Long = 0, val lastPlayedAt: Long = 0, val lastSkippedAt: Long = 0
)

@Entity(tableName = "measured_sessions")
data class MeasuredSessionEntity(
    @PrimaryKey val token: String, val trackId: Long, val epoch: Long,
    val startedAt: Long, val updatedAt: Long, val listenedMs: Long, val coveredMs: Long,
    val qualified: Boolean, val completed: Boolean, val skipped: Boolean, val replay: Boolean,
    val finished: Boolean, val endReason: String, val historyId: Long = 0,
    @ColumnInfo(defaultValue = "NULL") val playlistId: Long? = null
)

@Entity(tableName = "track_features")
data class TrackFeatureEntity(
    @PrimaryKey val trackId: Long, val signature: String,
    val tempoBpm: Double? = null, val energy: Double? = null,
    val mood: String = "", val provenance: String = "metadata cues; tempo/energy unknown",
    val updatedAt: Long = 0
)

@Entity(tableName = "generation_runs", indices = [Index(value = ["kind", "context", "createdAt"])])
data class GenerationRunEntity(
    @PrimaryKey val id: String, val kind: String, val context: String,
    val createdAt: Long, val algorithm: String, val inputSignature: String,
    val trackIdsJson: String, val explanationsJson: String, val description: String
)

@Entity(tableName = "radio_sessions")
data class RadioSessionEntity(
    @PrimaryKey val id: String, val kind: String, val seed: String,
    val seenIdsJson: String, val active: Boolean, val updatedAt: Long
)

@Entity(tableName = "intelligence_state")
data class IntelligenceStateEntity(@PrimaryKey val id: Int = 1, val epoch: Long = 0)
