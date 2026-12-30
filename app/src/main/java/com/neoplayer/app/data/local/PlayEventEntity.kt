package com.neoplayer.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** Half duration rounds up to the next millisecond; unknown length requires thirty seconds. */
fun qualifiesReplayPlay(durationPlayedMs: Long, trackDurationMs: Long?): Boolean =
    durationPlayedMs >= 30_000L || (trackDurationMs != null && trackDurationMs > 0 &&
        durationPlayedMs >= trackDurationMs / 2 + trackDurationMs % 2)

/** Immutable metadata snapshot; intentionally survives library deletion and history-list pruning. */
@Entity(tableName = "play_events", indices = [Index("timestamp"), Index("trackId")])
data class PlayEventEntity(
    @PrimaryKey val id: Long,
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val releaseYear: Int?,
    val playlistId: Long?,
    /** LOCAL or YOUTUBE. Unknown playlist provenance is null, never inferred from membership. */
    val source: String,
    val timestamp: Long,
    val durationPlayedMs: Long
)

data class ReplayTotals(val millis: Long, val plays: Int, val tracks: Int, val artists: Int, val albums: Int, val playlists: Int)
data class ReplayAggregate(val name: String, val plays: Int, val millis: Long)

@Dao
interface PlayEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: PlayEventEntity)

    @Query("UPDATE play_events SET durationPlayedMs = MAX(durationPlayedMs, :millis) WHERE id = :id")
    suspend fun updateDuration(id: Long, millis: Long)

    /** Half-open windows are computed in the caller's timezone, not SQLite's UTC month. */
    @Query("SELECT * FROM play_events WHERE timestamp >= :start AND timestamp < :end ORDER BY timestamp ASC, id ASC")
    fun observeWindow(start: Long, end: Long): Flow<List<PlayEventEntity>>

    @Query("SELECT COALESCE(SUM(durationPlayedMs), 0) AS millis, COUNT(*) AS plays, COUNT(DISTINCT trackId) AS tracks, COUNT(DISTINCT artist) AS artists, COUNT(DISTINCT album || char(0) || artist) AS albums, COUNT(DISTINCT playlistId) AS playlists FROM play_events WHERE timestamp >= :start AND timestamp < :end")
    suspend fun totals(start: Long, end: Long): ReplayTotals

    @Query("SELECT * FROM play_events WHERE timestamp >= :start AND timestamp < :end ORDER BY timestamp ASC, id ASC LIMIT 1")
    suspend fun introTrack(start: Long, end: Long): PlayEventEntity?

    @Query("SELECT artist AS name, COUNT(*) AS plays, SUM(durationPlayedMs) AS millis FROM play_events WHERE timestamp >= :start AND timestamp < :end GROUP BY artist ORDER BY millis DESC, plays DESC, name ASC LIMIT 20")
    suspend fun topArtists(start: Long, end: Long): List<ReplayAggregate>

    @Query("SELECT genre AS name, COUNT(*) AS plays, SUM(durationPlayedMs) AS millis FROM play_events WHERE timestamp >= :start AND timestamp < :end GROUP BY genre ORDER BY millis DESC, plays DESC, name ASC LIMIT 20")
    suspend fun topGenres(start: Long, end: Long): List<ReplayAggregate>

    @Query("SELECT CAST(trackId AS TEXT) AS name, COUNT(*) AS plays, SUM(durationPlayedMs) AS millis FROM play_events WHERE timestamp >= :start AND timestamp < :end GROUP BY trackId ORDER BY millis DESC, plays DESC, trackId ASC LIMIT 20")
    suspend fun topSongs(start: Long, end: Long): List<ReplayAggregate>

    @Query("SELECT album AS name, COUNT(*) AS plays, SUM(durationPlayedMs) AS millis FROM play_events AS e WHERE timestamp >= :start AND timestamp < :end GROUP BY album, artist HAVING COUNT(*) >= 15 OR (SELECT COUNT(DISTINCT t.id) FROM tracks AS t WHERE t.album = e.album AND t.artist = e.artist AND t.id IN (SELECT trackId FROM play_events WHERE timestamp >= :start AND timestamp < :end)) >= 0.7 * NULLIF((SELECT COUNT(*) FROM tracks AS t WHERE t.album = e.album AND t.artist = e.artist), 0) ORDER BY millis DESC, plays DESC, album ASC, artist ASC LIMIT 20")
    suspend fun topAlbums(start: Long, end: Long): List<ReplayAggregate>

    @Query("SELECT CAST(playlistId AS TEXT) AS name, COUNT(*) AS plays, SUM(durationPlayedMs) AS millis FROM play_events WHERE timestamp >= :start AND timestamp < :end AND playlistId IS NOT NULL GROUP BY playlistId HAVING COUNT(*) >= 5 ORDER BY millis DESC, plays DESC, playlistId ASC LIMIT 20")
    suspend fun topPlaylists(start: Long, end: Long): List<ReplayAggregate>

    @Query("DELETE FROM play_events")
    suspend fun clear()
}
