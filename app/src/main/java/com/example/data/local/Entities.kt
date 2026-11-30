package com.example.data.local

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
    val secondaryColorArgb: Int = 0xFF1A1E2E.toInt()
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
