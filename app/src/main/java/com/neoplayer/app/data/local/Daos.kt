package com.neoplayer.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PlaylistMemberRow(val playlistId: Long, val trackId: Long)

data class QueueTrackRow(
    val queueId: Long,
    val position: Int,
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String?,
    val isFavourite: Boolean,
    val dominantColorArgb: Int,
    val secondaryColorArgb: Int
)

@Dao
interface TrackDao {
    @Query("UPDATE tracks SET catchyStartMs = :start WHERE id = :id AND contentUri = :uri AND durationMs = :duration AND dateModifiedSeconds = :modified AND sizeBytes = :size")
    suspend fun cacheHook(id: Long, uri: String, duration: Long, modified: Long, size: Long, start: Long)


    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 ORDER BY dateAdded DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 ORDER BY dateAdded DESC")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks ORDER BY id")
    suspend fun getTrackedTracksOnce(): List<TrackEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM tracks WHERE artworkUri = :uri) OR EXISTS(SELECT 1 FROM listening_history WHERE artworkUri = :uri)")
    suspend fun isArtworkReferenced(uri: String): Boolean

    @Query("SELECT * FROM tracks ORDER BY id")
    fun observeTrackedTracks(): Flow<List<TrackEntity>>

    @Query("UPDATE tracks SET availability = :availability WHERE id = :id")
    suspend fun setAvailability(id: Long, availability: String)

    @Query("UPDATE tracks SET isExcluded = :excluded WHERE id IN (:ids)")
    suspend fun setExcluded(ids: List<Long>, excluded: Boolean)

    @Query("SELECT * FROM tracks WHERE isExcluded = 1 ORDER BY title")
    fun observeExcludedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun observeTrackById(id: Long): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE contentUri = :uri LIMIT 1")
    suspend fun getTrackByUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE artworkUri = :artworkUri LIMIT 1")
    suspend fun getTrackByArtworkUri(artworkUri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND isFavourite = 1 ORDER BY lastPlayedAt DESC, title ASC")
    fun observeFavouriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentTracks(limit: Int = 20): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun observeHeavyRotation(limit: Int = 20): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND album = :albumName AND (:artistName = '' OR artist = :artistName OR albumArtist = :artistName) ORDER BY trackNumber ASC, title ASC")
    fun observeTracksByAlbum(albumName: String, artistName: String = ""): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND (artist = :artistName OR albumArtist = :artistName) ORDER BY album ASC, trackNumber ASC")
    fun observeTracksByArtist(artistName: String): Flow<List<TrackEntity>>

    @Query(
        "SELECT * FROM tracks WHERE availability = 'AVAILABLE' AND isExcluded = 0 AND (title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%' OR album LIKE '%' || :query || '%' OR genre LIKE '%' || :query || '%' OR moodTag LIKE '%' || :query || '%' OR situationTag LIKE '%' || :query || '%') ORDER BY playCount DESC, title ASC"
    )
    fun searchTracks(query: String): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReconciledTracks(tracks: List<TrackEntity>): List<Long>

    @Query("UPDATE tracks SET contentUri = :uri WHERE id = :id")
    suspend fun moveIdentityUri(id: Long, uri: String)

    @Update
    suspend fun updateTrackRow(track: TrackEntity)

    /** Metadata writers must not undo a newer explicit Remove from Neo decision. */
    @Transaction
    suspend fun updateTrack(track: TrackEntity) {
        val current = getTrackById(track.id) ?: return
        updateTrackRow(track.copy(isExcluded = current.isExcluded))
    }

    @Query("UPDATE tracks SET moodTag = :moodTag, situationTag = :situationTag WHERE id = :trackId")
    suspend fun updateMoodAndSituation(trackId: Long, moodTag: String, situationTag: String)

    @Query("UPDATE tracks SET isFavourite = :isFav WHERE id = :trackId")
    suspend fun setFavourite(trackId: Long, isFav: Boolean)

    @Query("UPDATE tracks SET isFavourite = :isFav WHERE id IN (:trackIds) AND availability = 'AVAILABLE' AND isExcluded = 0")
    suspend fun setAvailableFavourites(trackIds: List<Long>, isFav: Boolean): Int

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :trackId")
    suspend fun recordPlay(trackId: Long, playedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTrackByIds(ids: List<Long>): List<TrackEntity>

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<Long>)

    @Query("UPDATE tracks SET playCount = 0, lastPlayedAt = 0")
    suspend fun resetPlayCounters()

    @Query("DELETE FROM tracks")
    suspend fun deleteAllTracks()
}

@Dao
interface AlbumDao {
    @Query("SELECT COALESCE(SUM(trackCount), 0) FROM albums")
    suspend fun projectedTrackCount(): Int

    @Query("SELECT * FROM albums")
    suspend fun getAllAlbumsOnce(): List<AlbumEntity>

    @Query("UPDATE albums SET trackCount = 0")
    suspend fun markAllEmpty()

    @Query("SELECT * FROM albums WHERE trackCount > 0 ORDER BY title ASC")
    fun observeAllAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE trackCount > 0 AND (title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%') ORDER BY title ASC")
    fun searchAlbums(query: String): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbums(albums: List<AlbumEntity>)

    @Query("DELETE FROM albums")
    suspend fun deleteAllAlbums()
}

@Dao
interface ArtistDao {
    @Query("SELECT COALESCE(SUM(trackCount), 0) FROM artists")
    suspend fun projectedTrackCount(): Int

    @Query("UPDATE artists SET trackCount = 0, albumCount = 0")
    suspend fun markAllEmpty()

    @Query("SELECT * FROM artists WHERE trackCount > 0 ORDER BY trackCount DESC, name ASC")
    fun observeAllArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY trackCount DESC, name ASC")
    suspend fun getAllArtistsOnce(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE isFollowed = 1 ORDER BY name ASC")
    fun observeFollowedArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE name = :name LIMIT 1")
    suspend fun getArtistByName(name: String): ArtistEntity?

    @Query("SELECT * FROM artists WHERE trackCount > 0 AND name LIKE '%' || :query || '%' ORDER BY name ASC")
    fun searchArtists(query: String): Flow<List<ArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArtists(artists: List<ArtistEntity>)

    @Query("UPDATE artists SET isFollowed = :followed WHERE name = :artistName")
    suspend fun setFollowed(artistName: String, followed: Boolean)

    @Query("UPDATE artists SET artworkUri = :artworkUri, deezerArtistId = :deezerId, bio = :bio WHERE name = :artistName")
    suspend fun updateArtistProfile(artistName: String, artworkUri: String?, deezerId: Long, bio: String)

    @Query("DELETE FROM artists")
    suspend fun deleteAllArtists()
}

@Dao
interface PlaylistDao {
    // Read-only projection for source-filtered wide grids; no per-card subscriptions or schema change.
    @Query("SELECT ref.playlistId, ref.trackId FROM playlist_track_cross_ref ref INNER JOIN tracks t ON t.id = ref.trackId WHERE t.availability = 'AVAILABLE' AND t.isExcluded = 0 ORDER BY ref.playlistId, ref.position")
    fun observeAvailableMembers(): Flow<List<PlaylistMemberRow>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylistByName(name: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistById(playlistId: Long): Flow<PlaylistEntity?>

    @Query(
        "SELECT t.* FROM tracks t INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId WHERE ref.playlistId = :playlistId AND t.availability = 'AVAILABLE' AND t.isExcluded = 0 ORDER BY ref.position ASC"
    )
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM playlist_track_cross_ref ref INNER JOIN tracks t ON t.id = ref.trackId WHERE ref.playlistId = :playlistId AND t.availability = 'AVAILABLE' AND t.isExcluded = 0 ")
    fun observePlaylistTrackCount(playlistId: Long): Flow<Int>

    @Query("SELECT * FROM playlists WHERE name LIKE '%' || :query || '%' ORDER BY name ASC")
    fun searchPlaylists(query: String): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRef(ref: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("SELECT id FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun existingPlaylistId(playlistId: Long): Long?

    @Query("SELECT trackId FROM playlist_track_cross_ref WHERE playlistId = :playlistId ORDER BY position")
    suspend fun memberIds(playlistId: Long): List<Long>

    @Query("SELECT id FROM tracks WHERE id IN (:ids) AND availability = 'AVAILABLE' AND isExcluded = 0")
    suspend fun eligibleIds(ids: List<Long>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNewMembers(refs: List<PlaylistTrackCrossRef>)

    @Transaction
    suspend fun appendUnique(playlistId: Long, ids: List<Long>): Int {
        if (existingPlaylistId(playlistId) == null) return 0
        val existing = memberIds(playlistId).toSet()
        val eligible = ids.distinct().chunked(500).flatMap { eligibleIds(it) }.toSet()
        val additions = ids.distinct().filter { it in eligible && it !in existing }
        val start = getMaxPosition(playlistId) + 1
        insertNewMembers(additions.mapIndexed { index, id -> PlaylistTrackCrossRef(playlistId, id, start + index) })
        return additions.size
    }

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId IN (:ids)")
    suspend fun removeMembers(playlistId: Long, ids: List<Long>): Int

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("DELETE FROM playlist_track_cross_ref WHERE trackId = :trackId")
    suspend fun removeDeletedTrack(trackId: Long)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int
}

@Dao
interface QueueDao {
    @Query(
        "SELECT q.queueId, q.position, t.id AS trackId, t.title, t.artist, t.album, t.durationMs, t.contentUri, t.artworkUri, t.isFavourite, t.dominantColorArgb, t.secondaryColorArgb FROM queue_items q INNER JOIN tracks t ON q.trackId = t.id WHERE t.availability = 'AVAILABLE' AND t.isExcluded = 0 ORDER BY q.position ASC"
    )
    fun observeQueue(): Flow<List<QueueTrackRow>>

    @Query(
        "SELECT t.* FROM queue_items q INNER JOIN tracks t ON q.trackId = t.id WHERE t.availability = 'AVAILABLE' AND t.isExcluded = 0 ORDER BY q.position ASC"
    )
    suspend fun getQueueTracksOnce(): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Query("DELETE FROM queue_items WHERE queueId = :queueId")
    suspend fun deleteQueueItem(queueId: Long)

    @Transaction
    suspend fun pruneUnavailable() {
        replaceQueue(getQueueTracksOnce().map { it.id })
    }

    @Transaction
    suspend fun replaceQueue(trackIds: List<Long>) {
        clearQueue()
        val now = System.currentTimeMillis()
        insertQueueItems(
            trackIds.mapIndexed { index, trackId ->
                QueueItemEntity(trackId = trackId, position = index, addedAt = now)
            }
        )
    }
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackId = :trackId LIMIT 1")
    fun observeLyricsForTrack(trackId: Long): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getLyricsForTrack(trackId: Long): LyricsEntity?

    @Query("SELECT * FROM lyrics")
    suspend fun getAllLyricsOnce(): List<LyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(lyrics: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE trackId = :trackId")
    suspend fun deleteLyrics(trackId: Long)
}

@Dao
interface ListeningHistoryDao {
    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT 5000")
    fun observeHistory(): Flow<List<ListeningHistoryEntity>>

    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT 5000")
    suspend fun getAllHistoryOnce(): List<ListeningHistoryEntity>

    @Query("SELECT * FROM listening_history WHERE playedAt >= :sinceMillis ORDER BY playedAt DESC")
    fun observeHistorySince(sinceMillis: Long): Flow<List<ListeningHistoryEntity>>

    @Insert
    suspend fun insertEvent(event: ListeningHistoryEntity): Long

    @Query("UPDATE listening_history SET durationListenedMs = :duration WHERE id = :id")
    suspend fun updateMeasuredDuration(id: Long, duration: Long)

    @Query("DELETE FROM listening_history")
    suspend fun clearHistory()
}

@Dao
interface ArtistRadarDao {
    @Query("SELECT * FROM artist_radar ORDER BY isRead ASC, isTrending DESC, chartRank ASC, discoveredAt DESC")
    fun observeAllRadarItems(): Flow<List<ArtistRadarEntity>>

    @Query("SELECT * FROM artist_radar WHERE artistName = :artistName ORDER BY releaseDate DESC, discoveredAt DESC")
    fun observeRadarForArtist(artistName: String): Flow<List<ArtistRadarEntity>>

    @Query("SELECT COUNT(*) FROM artist_radar WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRadarItems(items: List<ArtistRadarEntity>)

    @Query("UPDATE artist_radar SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE artist_radar SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM artist_radar")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_records ORDER BY createdAt DESC LIMIT 300")
    fun observeRecords(): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM download_records ORDER BY createdAt DESC LIMIT 300")
    suspend fun getRecordsOnce(): List<DownloadRecordEntity>

    @Query("SELECT * FROM download_records WHERE requestKey = :requestKey LIMIT 1")
    suspend fun getByRequestKey(requestKey: String): DownloadRecordEntity?

    @Query("SELECT * FROM download_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadRecordEntity?

    @Query("SELECT * FROM download_records WHERE status IN ('QUEUED', 'RUNNING', 'PAUSED') ORDER BY createdAt ASC")
    suspend fun getPendingRecords(): List<DownloadRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecordEntity): Long

    @Query("UPDATE download_records SET status = :status, progressPercent = :progress, statusMessage = :message, updatedAt = :now WHERE id = :id")
    suspend fun updateProgress(id: Long, status: String, progress: Int, message: String, now: Long)

    @Query("UPDATE download_records SET status = 'CANCELLED', statusMessage = 'Deleted from device', progressPercent = 0, savedUri = '', savedPath = '', trackId = 0, updatedAt = :now WHERE status = 'COMPLETED' AND (trackId = :id OR savedUri = :source OR savedUri = :target)")
    suspend fun detachDeletedFile(id: Long,source: String,target: String,now: Long)

    @Query("DELETE FROM download_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM download_records WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()

    @Query("DELETE FROM download_records")
    suspend fun clearAll()
}

@Dao
interface LibrarySyncDao {
    @Query("SELECT * FROM library_sync_checkpoints")
    suspend fun checkpoints(): List<LibrarySyncCheckpoint>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCheckpoints(rows: List<LibrarySyncCheckpoint>)
}

@Dao
interface FileOperationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(items: List<FileOperationEntity>)

    @Update
    suspend fun update(item: FileOperationEntity)

    @Query("SELECT * FROM file_operations WHERE state IN ('READY', 'EXECUTING', 'AWAITING_CONSENT') ORDER BY createdAt, position")
    suspend fun active(): List<FileOperationEntity>

    @Query("SELECT * FROM file_operations WHERE state IN ('READY', 'EXECUTING', 'AWAITING_CONSENT') ORDER BY createdAt, position")
    fun observeActive(): Flow<List<FileOperationEntity>>

    @Query("SELECT * FROM file_operations WHERE operationId = :id ORDER BY position")
    suspend fun forOperation(id: String): List<FileOperationEntity>
}

@Dao
interface IntelligenceDao {
    @Query("SELECT * FROM listening_stats WHERE trackId = :id") suspend fun stat(id: Long): ListeningStatsEntity?
    @Query("SELECT * FROM listening_stats") suspend fun stats(): List<ListeningStatsEntity>
    @Query("SELECT * FROM listening_stats") fun observeStats(): Flow<List<ListeningStatsEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveStats(row: ListeningStatsEntity)
    @Query("SELECT * FROM measured_sessions WHERE token = :token") suspend fun session(token: String): MeasuredSessionEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSession(row: MeasuredSessionEntity)
    @Query("DELETE FROM measured_sessions WHERE updatedAt < :cutoff OR token NOT IN (SELECT token FROM measured_sessions ORDER BY updatedAt DESC LIMIT 20000)") suspend fun pruneSessions(cutoff: Long)
    @Query("SELECT * FROM track_features WHERE trackId = :id") suspend fun feature(id: Long): TrackFeatureEntity?
    @Query("DELETE FROM track_features WHERE trackId = :id") suspend fun deleteFeatures(id: Long)
    @Query("DELETE FROM track_features") suspend fun clearFeatures()
    @Query("SELECT * FROM track_features") suspend fun features(): List<TrackFeatureEntity>
    @Query("SELECT * FROM track_features") fun observeFeatures(): Flow<List<TrackFeatureEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveFeatures(rows: List<TrackFeatureEntity>)
    @Query("SELECT * FROM generation_runs WHERE kind = :kind AND context = :context ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    suspend fun latest(kind: String, context: String): GenerationRunEntity?
    @Query("SELECT * FROM generation_runs ORDER BY createdAt DESC, rowid DESC LIMIT 200") fun observeRuns(): Flow<List<GenerationRunEntity>>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun saveRun(row: GenerationRunEntity)
    @Query("DELETE FROM generation_runs WHERE id NOT IN (SELECT id FROM generation_runs WHERE kind != 'discovery' ORDER BY createdAt DESC, rowid DESC LIMIT 180) AND id NOT IN (SELECT id FROM generation_runs WHERE kind = 'discovery' ORDER BY createdAt DESC, rowid DESC LIMIT 12)") suspend fun pruneRuns()
    @Query("SELECT * FROM radio_sessions WHERE active = 1 ORDER BY updatedAt DESC LIMIT 1") fun observeActiveRadio(): Flow<RadioSessionEntity?>
    @Query("SELECT * FROM radio_sessions WHERE active = 1 ORDER BY updatedAt DESC LIMIT 1") suspend fun activeRadio(): RadioSessionEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveRadio(row: RadioSessionEntity)
    @Query("DELETE FROM radio_sessions WHERE active = 0 AND id NOT IN (SELECT id FROM radio_sessions ORDER BY updatedAt DESC LIMIT 50)") suspend fun pruneRadios()
    @Query("UPDATE radio_sessions SET active = 0 WHERE active = 1") suspend fun stopRadios()
    @Query("SELECT epoch FROM intelligence_state WHERE id = 1") suspend fun epoch(): Long?
    @Query("SELECT * FROM intelligence_state WHERE id = 1") fun observeState(): Flow<IntelligenceStateEntity?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveState(row: IntelligenceStateEntity)
    @Query("DELETE FROM listening_stats") suspend fun clearStats()
    @Query("DELETE FROM measured_sessions") suspend fun clearSessions()
    @Query("DELETE FROM generation_runs") suspend fun clearRuns()
    @Query("DELETE FROM radio_sessions") suspend fun clearRadios()
}
