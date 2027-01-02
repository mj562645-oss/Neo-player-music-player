package com.neoplayer.app.data.media

import androidx.room.withTransaction
import com.neoplayer.app.data.local.NeoPlayerDatabase
import com.neoplayer.app.data.local.LibrarySyncCheckpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.neoplayer.app.data.local.AlbumDao
import com.neoplayer.app.data.local.AlbumEntity
import com.neoplayer.app.data.local.ArtistDao
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.LyricsDao
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.PlaylistDao
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.PlaylistTrackCrossRef
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.theme.DominantColorExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

data class ScanSummary(
    val totalScanned: Int,
    val newlyImportedIds: List<Long>,
    val unavailableCount: Int = 0,
    val status: String = "COMPLETE"
) {
    val notice: String? get() = when (status) {
        "PERMISSION_REQUIRED" -> "Audio access is off. Grant music permission or use Import. Saved playlists and history are kept."
        "INCOMPLETE" -> "Some storage could not be checked. Neo will retry; your saved library data is kept."
        "STORAGE_UNAVAILABLE" -> "Storage is disconnected. Saved playlists and history will reconnect when it returns."
        else -> if (unavailableCount > 0) "$unavailableCount unavailable file(s) hidden. Playlist membership and history are kept for recovery." else null
    }
}

data class M3uImportResult(
    val playlistId: Long,
    val playlistName: String,
    val matchedCount: Int,
    val totalEntries: Int
)

class MediaStoreScanner(
    private val context: Context,
    private val trackDao: TrackDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val lyricsDao: LyricsDao? = null,
    private val playlistDao: PlaylistDao? = null,
    private val database: NeoPlayerDatabase,
    private val snapshotReader: LibrarySnapshotSource = MediaStoreSnapshotReader(context)
) {
    private val artCacheDir = File(context.filesDir, "artwork_cache").apply { mkdirs() }
    private val embeddedLyricsReader = EmbeddedLyricsReader(context)
    private val watcherScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaObserver: ContentObserver? = null
    private var debounceScanJob: Job? = null
    private val reconciliationMutex = Mutex()
    private var storageReceiver: BroadcastReceiver? = null
    private var onLibraryChanged: ((ScanSummary) -> Unit)? = null
    private val _syncSummary = kotlinx.coroutines.flow.MutableStateFlow<ScanSummary?>(null)
    val syncSummary: kotlinx.coroutines.flow.StateFlow<ScanSummary?> = _syncSummary
    /** Same serialization boundary as reconciliation/imports; never hold across system UI. */
    suspend fun <T> withLibraryMutation(block: suspend () -> T): T = reconciliationMutex.withLock { block() }

    companion object {
        /** How many files a single pass will open looking for baked-in lyrics. */
        const val EMBEDDED_LYRICS_SCAN_LIMIT = 150
    }

    private val audioExtensions = setOf("mp3", "flac", "m4a", "aac", "wav", "ogg", "opus", "mp4")

    /**
     * Watches device music directories & MediaStore in real time so any newly added audio file
     * is automatically indexed and added to the Neo library without manual scanning.
     */
    fun startWatchingDirectories(onNewSongsDetected: ((ScanSummary) -> Unit)? = null) {
        if (onNewSongsDetected != null) onLibraryChanged = onNewSongsDetected
        if (mediaObserver != null) return
        fun schedule() {
            debounceScanJob?.cancel()
            debounceScanJob = watcherScope.launch {
                delay(600L)
                LibrarySyncScheduler.enqueue(context)
                try {
                    val summary = scanDirectoriesAndMediaStore()
                    onLibraryChanged?.invoke(summary)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { /* Durable worker retries; never treat failure as empty. */ }
            }
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) = schedule()
        }
        try {
            context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
            mediaObserver = observer
            context.contentResolver.registerContentObserver(Uri.parse("content://media"), true, observer)
        } catch (_: SecurityException) { /* Permission grant triggers registration again. */ }
        if (storageReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) = schedule()
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_MEDIA_MOUNTED); addAction(Intent.ACTION_MEDIA_UNMOUNTED)
                addAction(Intent.ACTION_MEDIA_REMOVED); addAction(Intent.ACTION_MEDIA_EJECT)
                addAction(Intent.ACTION_MEDIA_BAD_REMOVAL); addDataScheme("file")
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            storageReceiver = receiver
        }
    }

    fun stopWatchingDirectories() {
        mediaObserver?.let { context.contentResolver.unregisterContentObserver(it) }
        storageReceiver?.let { context.unregisterReceiver(it) }
        mediaObserver = null; storageReceiver = null; onLibraryChanged = null
        debounceScanJob?.cancel()
    }

    /**
     * Inspects parent directories of existing tracks plus standard Music/Download/Podcasts folders
     * for newly placed audio files, asks MediaScannerConnection to index unindexed files,
     * and then syncs MediaStore into Room.
     */
    suspend fun scanDirectoriesAndMediaStore(force: Boolean = false): ScanSummary = withContext(Dispatchers.IO) {
        val existingTracks = trackDao.getAllTracksOnce()
        val knownPaths = existingTracks.mapNotNull { it.filePath.takeIf(String::isNotBlank) }.toHashSet()

        val watchDirs = linkedSetOf<File>()
        existingTracks.forEach { tr ->
            if (tr.filePath.isNotBlank()) {
                File(tr.filePath).parentFile?.takeIf { it.exists() && it.isDirectory }?.let(watchDirs::add)
            }
        }
        listOf(
            Environment.DIRECTORY_MUSIC,
            Environment.DIRECTORY_DOWNLOADS,
            Environment.DIRECTORY_PODCASTS
        ).forEach { pubType ->
            runCatching {
                Environment.getExternalStoragePublicDirectory(pubType)
                    ?.takeIf { it.exists() && it.isDirectory }
                    ?.let(watchDirs::add)
            }
        }

        val unindexedFiles = mutableListOf<String>()
        for (dir in watchDirs) {
            collectNewAudioFiles(dir, maxDepth = 2, knownPaths = knownPaths, out = unindexedFiles)
        }
        if (unindexedFiles.isNotEmpty()) {
            kotlinx.coroutines.withTimeoutOrNull(15_000L) { triggerMediaScannerForFiles(unindexedFiles.take(120)) }
        }
        scanDeviceMediaStore(force)
    }

    private fun collectNewAudioFiles(
        dir: File,
        maxDepth: Int,
        knownPaths: Set<String>,
        out: MutableList<String>
    ) {
        if (maxDepth < 0 || out.size >= 120) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (child.isDirectory) {
                collectNewAudioFiles(child, maxDepth - 1, knownPaths, out)
            } else if (child.isFile && child.length() > 24_000L) {
                val ext = child.extension.lowercase()
                if (ext in audioExtensions && child.absolutePath !in knownPaths) {
                    out.add(child.absolutePath)
                }
            }
        }
    }

    private suspend fun triggerMediaScannerForFiles(paths: List<String>) {
        if (paths.isEmpty()) return
        suspendCancellableCoroutine { cont ->
            var remaining = paths.size
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    paths.toTypedArray(),
                    null
                ) { _, _ ->
                    synchronized(paths) {
                        remaining--
                        if (remaining <= 0 && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }
                }
            }.onFailure {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    suspend fun scanDeviceMediaStore(force: Boolean = false): ScanSummary = withContext(Dispatchers.IO) {
        reconciliationMutex.withLock {
            val before = trackDao.getTrackedTracksOnce()
            val snapshot = snapshotReader.read(before, database.librarySyncDao().checkpoints(), force)
            val artCache = mutableMapOf<String, String?>()
            val beforeByUri = before.associateBy { it.contentUri }
            val beforeByHash = before.filter { it.audioFingerprint.isNotBlank() }.groupBy { it.audioFingerprint }
            val prepared = snapshot.copy(volumes = snapshot.volumes.map { volume ->
                if (!volume.complete || volume.unchanged) volume else volume.copy(tracks = volume.tracks.map { row ->
                    val previous = beforeByUri[row.contentUri] ?: beforeByHash[row.audioFingerprint]?.singleOrNull()
                    if (row.availability != LibraryAvailability.AVAILABLE || previous?.artworkUri != null) row else {
                        val art = artCache.getOrPut(row.artworkUri.orEmpty().ifBlank { row.contentUri }) {
                            verifyOrExtractArtUri(row.contentUri, row.artworkUri.orEmpty(), row.mediaStoreId)
                        }
                        val colors = DominantColorExtractor.extractFromUri(context, art, "${row.album}-${row.artist}")
                        val vibe = NeoSonicCurator.classifyTrack(row)
                        row.copy(artworkUri = art, dominantColorArgb = colors.first, secondaryColorArgb = colors.second,
                            moodTag = vibe.moodTag, situationTag = vibe.situationTag)
                    }
                })
            })
            var added = emptyList<Long>()
            var libraryChanged = false
            database.withTransaction {
                // Read current favourites/stats/tag edits inside the transaction, not before file I/O.
                val current = trackDao.getTrackedTracksOnce()
                val plan = LibraryReconciliation.plan(current, prepared)
                libraryChanged = plan.updates.isNotEmpty() || plan.additions.isNotEmpty()
                val currentById = current.associateBy { it.id }
                // Two-phase URI reassignment handles provider id swaps without REPLACE losing rows.
                plan.updates.filter { update -> currentById[update.id]?.contentUri != update.contentUri }
                    .forEach { trackDao.moveIdentityUri(it.id, "neo-reconciling://track/${it.id}") }
                plan.updates.forEach { trackDao.updateTrack(it) }
                if (plan.additions.isNotEmpty()) added = trackDao.insertReconciledTracks(plan.additions)
                database.librarySyncDao().saveCheckpoints(prepared.volumes.filter { it.complete && !it.unchanged }.map {
                    LibrarySyncCheckpoint(it.volume, it.version, it.generation)
                })
            }
            // SAF/file imports are not members of the MediaStore inventory. Probe them separately.
            for (row in trackDao.getTrackedTracksOnce().filter { !LibraryReconciliation.isMediaStoreTrack(it) }) {
                if (Uri.parse(row.contentUri).scheme in setOf("content", "file")) {
                    val state = LocalAudioAccess.availability(context, row.contentUri)
                    if (row.availability != state) {
                        trackDao.setAvailability(row.id, state)
                        libraryChanged = true
                    }
                }
            }
            val after = trackDao.getTrackedTracksOnce()
            val playableCount = after.count { it.availability == LibraryAvailability.AVAILABLE && !it.isExcluded }
            // Playback preflight may have invalidated a row before this scan began.
            if (libraryChanged || albumDao.projectedTrackCount() != playableCount || artistDao.projectedTrackCount() != playableCount) database.withTransaction {
                database.queueDao().pruneUnavailable()
                rebuildAlbumsAndArtists()
            }
            ScanSummary(after.count { it.availability == LibraryAvailability.AVAILABLE && !it.isExcluded }, added,
                after.count { it.availability != LibraryAvailability.AVAILABLE && !it.isExcluded }, when {
                    !prepared.permissionGranted -> "PERMISSION_REQUIRED"
                    !prepared.volumesKnown || prepared.volumes.any { !it.complete } -> "INCOMPLETE"
                    after.any { it.availability == LibraryAvailability.STORAGE } -> "STORAGE_UNAVAILABLE"
                    else -> "COMPLETE"
                }).also { _syncSummary.value = it }
        }
    }

    /**
     * One album-art resolution per album: the MediaStore album-art uri when it actually opens,
     * otherwise extraction from the first track of that album that yields a picture.
     */
    private fun resolveAlbumArtwork(contentUri: String, albumId: Long, mediaId: Long): String? {
        val albumArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        ).toString()
        return verifyOrExtractArtUri(contentUri, albumArtUri, mediaId)
    }

    /** Only delete this track's orphaned app-owned extraction, never provider or shared album art. */
    internal suspend fun cleanupDeletedArtwork(value: String?) {
        if(value.isNullOrBlank() || trackDao.getTrackedTracksOnce().any { it.artworkUri==value }) return
        try {
            val uri=Uri.parse(value)
            if(uri.scheme!="file") return
            val file=File(uri.path ?: return).canonicalFile
            if(file.parentFile==artCacheDir.canonicalFile && file.isFile && !file.delete()) {
                android.util.Log.w("NeoFileDelete","Orphaned extracted artwork could not be removed")
            }
        } catch(error: Exception) { android.util.Log.w("NeoFileDelete","Artwork cleanup failed",error) }
    }

    suspend fun importAudioUris(uris: List<Uri>, persistAccess: Boolean = true, readEmbeddedLyrics: Boolean = true): ScanSummary = withContext(Dispatchers.IO) { reconciliationMutex.withLock {
        val imported = mutableListOf<TrackEntity>()
        val importedUris = mutableListOf<String>()
        val embeddedLyricsByUri = mutableMapOf<String, String>()

        uris.distinctBy { it.toString() }.forEach { uri ->
            if (persistAccess) runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }

            val existing = trackDao.getTrackByUri(uri.toString())
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val rawDisplayName = queryDisplayName(uri)
                val fallbackName = rawDisplayName.substringBeforeLast(".")
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "Imported Track" }
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() } ?: "Single"
                val albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?: artist
                val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.takeIf { it.isNotBlank() } ?: "Other"
                val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.take(4)?.toIntOrNull() ?: 0
                val trackNum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                    ?.substringBefore("/")?.toIntOrNull() ?: 0
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull() ?: 0
                val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"

                val artBytes = retriever.embeddedPicture?.takeIf { it.size <= 8 * 1024 * 1024 }
                val cachedArtUri = if (artBytes != null) {
                    val file = File(artCacheDir, "saf_${uri.toString().hashCode()}.jpg")
                    FileOutputStream(file).use { it.write(artBytes) }
                    Uri.fromFile(file).toString()
                } else null

                val embeddedLyrics = if (readEmbeddedLyrics) extractEmbeddedLyricsTag(uri, rawDisplayName) else null
                if (!embeddedLyrics.isNullOrBlank()) {
                    embeddedLyricsByUri[uri.toString()] = embeddedLyrics
                }

                val resolvedArt = existing?.artworkUri ?: cachedArtUri
                val (dom, sec) = DominantColorExtractor.extractFromUri(context, resolvedArt, "$album-$artist")
                if (existing == null) importedUris.add(uri.toString())

                var candidate = TrackEntity(
                    id = existing?.id ?: 0L,
                    isExcluded = existing?.isExcluded ?: false,
                    title = existing?.title ?: title,
                    artist = existing?.artist ?: artist,
                    album = existing?.album ?: album,
                    albumArtist = existing?.albumArtist ?: albumArtist,
                    genre = existing?.genre?.takeIf { it.isNotBlank() && it != "Other" } ?: genre,
                    year = existing?.year?.takeIf { it > 0 } ?: year,
                    trackNumber = existing?.trackNumber?.takeIf { it > 0 } ?: trackNum,
                    durationMs = durationMs,
                    contentUri = uri.toString(),
                    originalFileName = existing?.originalFileName?.ifBlank { rawDisplayName } ?: rawDisplayName,
                    currentFileName = existing?.currentFileName?.ifBlank { rawDisplayName } ?: rawDisplayName,
                    artworkUri = resolvedArt,
                    mimeType = mime,
                    bitrate = bitrate,
                    dateAdded = existing?.dateAdded ?: System.currentTimeMillis(),
                    playCount = existing?.playCount ?: 0,
                    lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                    isFavourite = existing?.isFavourite ?: false,
                    moodTag = existing?.moodTag ?: "",
                    situationTag = existing?.situationTag ?: "",
                    dominantColorArgb = dom,
                    secondaryColorArgb = sec,
                    availability = LibraryAvailability.AVAILABLE,
                    mediaStoreId = existing?.mediaStoreId?.takeIf { it > 0 }
                        ?: if (uri.authority == "media") uri.lastPathSegment?.toLongOrNull() ?: 0 else 0,
                    sizeBytes = existing?.sizeBytes?.takeIf { it > 0 } ?: querySize(uri),
                    mediaVolume = existing?.mediaVolume.orEmpty(),
                    mediaVersion = existing?.mediaVersion.orEmpty(),
                    relativePath = existing?.relativePath.orEmpty(),
                    dateModifiedSeconds = existing?.dateModifiedSeconds ?: 0,
                    mediaGeneration = existing?.mediaGeneration ?: 0,
                    audioFingerprint = existing?.audioFingerprint.orEmpty()
                )

                if (candidate.moodTag.isBlank() || candidate.situationTag.isBlank()) {
                    val lrcStub = embeddedLyrics?.let { LyricsEntity(trackId = candidate.id, plainLyrics = it) }
                    val vibe = NeoSonicCurator.classifyTrack(candidate, lyrics = lrcStub)
                    candidate = candidate.copy(
                        moodTag = candidate.moodTag.ifBlank { vibe.moodTag },
                        situationTag = candidate.situationTag.ifBlank { vibe.situationTag }
                    )
                }

                imported.add(candidate)
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (imported.isNotEmpty()) {
            trackDao.insertTracks(imported.distinctBy { it.contentUri })
            if (embeddedLyricsByUri.isNotEmpty() && lyricsDao != null) {
                val allAfter = trackDao.getAllTracksOnce().associateBy { it.contentUri }
                for ((uriStr, lrcText) in embeddedLyricsByUri) {
                    val tr = allAfter[uriStr] ?: continue
                    val parsed = EmbeddedLyricsParser.parse(lrcText)
                    if (!parsed.hasContent) continue
                    lyricsDao.upsertLyrics(
                        LyricsEntity(
                            trackId = tr.id,
                            plainLyrics = parsed.plain,
                            syncedLrc = parsed.synced,
                            source = parsed.origin
                        )
                    )
                }
            }
            rebuildAlbumsAndArtists()
        }
        val allTracks = trackDao.getAllTracksOnce()
        val newIds = allTracks.filter { it.contentUri in importedUris }.map { it.id }
        ScanSummary(totalScanned = imported.size, newlyImportedIds = newIds)
    } }

    /**
     * Imports a `.m3u` or `.m3u8` playlist file and matches tracks by path, current/original filename,
     * `#EXTINF` metadata, or normalized stem.
     */
    suspend fun importM3uPlaylist(uri: Uri): M3uImportResult = withContext(Dispatchers.IO) {
        val dao = playlistDao ?: error("PlaylistDao required for .m3u import")
        val rawName = queryDisplayName(uri).substringBeforeLast('.').trim().ifBlank { "Imported M3U Playlist" }
        val text = context.contentResolver.openInputStream(uri)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: ""

        val parsed = NeoSonicCurator.parseM3uContent(text, fallbackPlaylistName = rawName)
        val playlistName = parsed.playlistTitle?.takeIf { it.isNotBlank() } ?: rawName
        val libraryTracks = trackDao.getAllTracksOnce()
        val matched = NeoSonicCurator.matchM3uEntriesToLibrary(parsed.entries, libraryTracks).distinctBy { it.id }

        val existing = dao.getPlaylistByName(playlistName)
        val cover = matched.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
        val pid = existing?.id ?: dao.insertPlaylist(
            PlaylistEntity(
                name = playlistName,
                description = "Imported from .m3u (${matched.size}/${parsed.entries.size} songs matched)",
                artworkUri = cover,
                isSmart = false,
                moodCategory = "Imported M3U"
            )
        )

        dao.clearPlaylistTracks(pid)
        if (matched.isNotEmpty()) {
            dao.insertCrossRefs(
                matched.mapIndexed { idx, track ->
                    PlaylistTrackCrossRef(playlistId = pid, trackId = track.id, position = idx)
                }
            )
        }

        M3uImportResult(
            playlistId = pid,
            playlistName = playlistName,
            matchedCount = matched.size,
            totalEntries = parsed.entries.size
        )
    }

    /** Compatibility entry point: reconciliation is metadata-only, NEVER file deletion. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun pruneDuplicateAndGhostTracks(prefixOnly: Boolean = false): Int =
        scanDeviceMediaStore(force = true).unavailableCount

    /**
     * Reads lyrics baked into the audio file tags (ID3 `USLT`, Vorbis `LYRICS`, MP4 `©lyr`)
     * or a sidecar `.lrc` file, and stores them so the Lyrics Studio shows them instantly — offline.
     */
    suspend fun hydrateEmbeddedLyrics(tracks: List<TrackEntity>) {
        val dao = lyricsDao ?: return
        if (tracks.isEmpty()) return
        val known = dao.getAllLyricsOnce().associateBy { it.trackId }
        // Reading tags means opening (and, for content uris, copying) the audio file, so a whole
        // library pass is slow by nature. Never let it block a scan result: the songs are usable
        // immediately, and anything past this window is picked up the next time it is scanned or
        // when the track is played.
        for (track in tracks.take(EMBEDDED_LYRICS_SCAN_LIMIT)) {
            val cached = known[track.id]
            if (cached != null && (cached.plainLyrics.isNotBlank() || cached.syncedLrc.isNotBlank())) continue
            runCatching {
                val embedded = embeddedLyricsReader.read(track) ?: return@runCatching
                if (!embedded.hasContent) return@runCatching
                dao.upsertLyrics(
                    LyricsEntity(
                        trackId = track.id,
                        plainLyrics = embedded.plain,
                        syncedLrc = embedded.synced,
                        source = embedded.origin
                    )
                )
            }
        }
    }

    private fun extractEmbeddedLyricsTag(uri: Uri, rawDisplayName: String): String? {
        val ext = rawDisplayName.substringAfterLast('.', "mp3").lowercase()
        val temp = File(context.cacheDir, "probe_lrc_${uri.toString().hashCode()}.$ext")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { out -> input.copyTo(out) }
            } ?: return null
            val audio = AudioFileIO.read(temp)
            audio.tag?.getFirst(FieldKey.LYRICS)?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        } finally {
            temp.delete()
        }
    }

    suspend fun refreshScopedCollections(before: List<TrackEntity>, after: List<TrackEntity>) = withContext(Dispatchers.IO) {
        val all = trackDao.getAllTracksOnce()
        val albumKeys = (before + after).map { it.album to it.artist }.toSet()
        val artistKeys = (before + after).map { it.artist }.toSet()
        val previousAlbums = albumDao.getAllAlbumsOnce().associateBy { it.title to it.artist }
        val previousArtists = artistDao.getAllArtistsOnce().associateBy { it.name }
        albumKeys.forEach { key ->
            val songs = all.filter { it.album == key.first && it.artist == key.second }
            val previous = previousAlbums[key]
            if (songs.isNotEmpty() || previous != null) albumDao.insertAlbums(listOf(AlbumEntity(
                id = previous?.id ?: 0L, title = key.first, artist = key.second, year = songs.maxOfOrNull { it.year } ?: 0,
                trackCount = songs.size, artworkUri = songs.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                dominantColorArgb = songs.firstOrNull()?.dominantColorArgb ?: 0xFF2B1B24.toInt())))
        }
        artistKeys.forEach { name ->
            val songs = all.filter { it.artist == name }
            val previous = previousArtists[name]
            if (songs.isNotEmpty() || previous != null) artistDao.insertArtists(listOf((previous ?: ArtistEntity(name = name)).copy(
                trackCount = songs.size, albumCount = songs.map { it.album }.distinct().size,
                artworkUri = previous?.artworkUri ?: songs.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri)))
        }
    }

    suspend fun rebuildAlbumsAndArtists() = withContext(Dispatchers.IO) {
        val tracks = trackDao.getAllTracksOnce()
        val previousAlbums = albumDao.getAllAlbumsOnce().associateBy { it.title to it.artist }
        val albums = tracks.groupBy { it.album to it.artist }.map { (key, list) ->
            val first = list.first()
            AlbumEntity(
                id = previousAlbums[key]?.id ?: 0L,
                title = key.first,
                artist = key.second,
                year = list.maxOfOrNull { it.year } ?: 0,
                trackCount = list.size,
                artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                dominantColorArgb = first.dominantColorArgb
            )
        }
        val prevArtistsByName = artistDao.getAllArtistsOnce().associateBy { it.name }
        val artists = tracks.groupBy { it.artist }.map { (name, list) ->
            val prev = prevArtistsByName[name]
            // Preserve downloaded real artist portrait photos across library rebuilds!
            val preservedArtistPortrait = prev?.artworkUri?.takeIf {
                it.contains("artist_photos") || it.startsWith("http")
            }
            ArtistEntity(
                id = prev?.id ?: 0L,
                name = name,
                trackCount = list.size,
                albumCount = list.map { it.album }.distinct().size,
                artworkUri = preservedArtistPortrait ?: list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                isFollowed = prev?.isFollowed ?: false,
                bio = prev?.bio.orEmpty(),
                deezerArtistId = prev?.deezerArtistId ?: 0L
            )
        }
        albumDao.markAllEmpty()
        artistDao.markAllEmpty()
        if (albums.isNotEmpty()) albumDao.insertAlbums(albums)
        if (artists.isNotEmpty()) artistDao.insertArtists(artists)
    }

    suspend fun exportMetadataJson(): File = withContext(Dispatchers.IO) {
        val tracks = trackDao.getAllTracksOnce()
        val json = Json { prettyPrint = true }.encodeToString(tracks)
        val outFile = File(context.cacheDir, "neo_player_library_export.json")
        outFile.writeText(json)
        outFile
    }

    private fun duplicateKey(track: TrackEntity): String =
        track.title.lowercase(Locale.ROOT).trim() + "|" + track.artist.lowercase(Locale.ROOT).trim()

    private fun verifyOrExtractArtUri(contentUri: String, mediaStoreArtUri: String, mediaId: Long): String? {
        val canOpen = runCatching {
            context.contentResolver.openInputStream(Uri.parse(mediaStoreArtUri))?.use { true } ?: false
        }.getOrDefault(false)
        if (canOpen) return mediaStoreArtUri

        val key = java.security.MessageDigest.getInstance("SHA-256").digest(contentUri.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        val cachedFile = File(artCacheDir, "ms_${key}.jpg")
        if (cachedFile.exists() && cachedFile.length() > 0L) {
            return Uri.fromFile(cachedFile).toString()
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(contentUri))
            val pic = retriever.embeddedPicture ?: return null
            val bmp = BitmapFactory.decodeByteArray(pic, 0, pic.size) ?: return null
            FileOutputStream(cachedFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bmp.recycle()
            Uri.fromFile(cachedFile).toString()
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun querySize(uri: Uri): Long = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
        } ?: 0L
    } catch (_: Exception) { 0L }

    private fun queryDisplayName(uri: Uri): String {
        // Some messaging/file providers allow the stream but do not implement query(), and file://
        // has no ContentProvider. Metadata fallback must not turn a readable file into an error.
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) c.getString(index) else null
                } else null
            }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "Track"
    }
}
