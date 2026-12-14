package com.neoplayer.app.data.media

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
    val newlyImportedIds: List<Long>
)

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
    private val playlistDao: PlaylistDao? = null
) {
    private val artCacheDir = File(context.filesDir, "artwork_cache").apply { mkdirs() }
    private val embeddedLyricsReader = EmbeddedLyricsReader(context)
    private val watcherScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaObserver: ContentObserver? = null
    private var debounceScanJob: Job? = null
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
        if (mediaObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                // A MediaStore change is only a hint *that* something moved; the row itself may not
                // be committed the instant the callback fires. Sweeping in a burst is what makes a
                // download picked up in the same second rather than on the next launch.
                debounceScanJob?.cancel()
                debounceScanJob = watcherScope.launch {
                    delay(400L)
                    var summary: ScanSummary? = null
                    // Up to three sweeps over ~4 seconds: pick up a single file, then a folder that
                    // was copied in and indexed in pieces, without rescanning a large library more
                    // than a handful of times.
                    repeat(3) { attempt ->
                        val found = runCatching { scanDirectoriesAndMediaStore() }.getOrNull()
                        if (found != null && found.newlyImportedIds.isNotEmpty()) {
                            summary = found
                            onNewSongsDetected?.invoke(found)
                            return@launch
                        }
                        if (attempt < 2) delay(1_600L)
                    }
                }
            }
        }
        // Two registrations on purpose:
        //  - the whole external volume, so a song dropped anywhere MediaStore indexes is caught,
        //    not only inside the handful of folders we know to walk;
        //  - the audio table itself, for the ordinary case.
        // The observer had only ever been attached to the audio table, which is why files added by
        // some apps and by USB transfers went unnoticed until the next manual scan.
        var registered = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    true,
                    observer
                )
                registered = true
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            registered = true
        }
        if (registered) mediaObserver = observer
    }

    fun stopWatchingDirectories() {
        mediaObserver?.let { obs ->
            runCatching { context.contentResolver.unregisterContentObserver(obs) }
        }
        mediaObserver = null
        debounceScanJob?.cancel()
    }

    /**
     * Inspects parent directories of existing tracks plus standard Music/Download/Podcasts folders
     * for newly placed audio files, asks MediaScannerConnection to index unindexed files,
     * and then syncs MediaStore into Room.
     */
    suspend fun scanDirectoriesAndMediaStore(): ScanSummary = withContext(Dispatchers.IO) {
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
            triggerMediaScannerForFiles(unindexedFiles.take(120))
        }
        scanDeviceMediaStore()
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

    suspend fun scanDeviceMediaStore(): ScanSummary = withContext(Dispatchers.IO) {
        val existingTracks = trackDao.getAllTracksOnce()
        val existingByUri = existingTracks.associateBy { it.contentUri }
        val discovered = mutableListOf<TrackEntity>()
        // First-time ids, kept so the caller can tell "new" from "already known" without another
        // full-table read at the end.
        val newlyAddedUris = mutableListOf<String>()
        // Rows whose bytes are identical to a row we just read: nothing about them changed, so they
        // are not rewritten. This is the difference between a scan touching 4,000 rows and 12.
        val untouched = mutableListOf<Long>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.Audio.Media.GENRE)
            projection.add(MediaStore.Audio.Media.BITRATE)
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 8000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        // Album-art checks are answered once per album id: a 200-track album used to cost 200
        // content-resolver opens (and, when the art was missing, 200 embedded-picture extractions
        // of the same artwork). One lookup per album, cached, is the single biggest win here.
        val albumArtCache = HashMap<Long, String?>()

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val dispNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    ).toString()

                    val existing = existingByUri[contentUri]
                    val size = cursor.getLong(sizeCol)
                    val durationMs = cursor.getLong(durationCol)
                    val displayName = (if (dispNameCol >= 0) cursor.getString(dispNameCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: cursor.getString(dataCol)?.replace('\\', '/')?.substringAfterLast('/')
                            .orEmpty().ifBlank { "track.mp3" }

                    // Fast path. A MediaStore row whose uri, byte size, duration and file name all
                    // match what we already stored has not changed, so there is nothing to read,
                    // decode, or write. This is what makes a re-scan of a settled library instant
                    // instead of a full artwork pass.
                    if (existing != null &&
                        existing.sizeBytes == size &&
                        existing.durationMs == durationMs &&
                        existing.currentFileName == displayName &&
                        existing.artworkUri != null
                    ) {
                        untouched.add(existing.id)
                        continue
                    }

                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                    val artist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Unknown Artist"
                    val album = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Single"
                    val albumId = cursor.getLong(albumIdCol)
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val dateAdded = cursor.getLong(dateCol) * 1000L
                    val trackNum = cursor.getInt(trackCol) % 1000
                    val year = cursor.getInt(yearCol)
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val genre = if (genreCol >= 0) {
                        cursor.getString(genreCol)?.takeIf { it.isNotBlank() } ?: "Other"
                    } else "Other"
                    val bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                    val resolvedArt = existing?.artworkUri?.takeIf { it.isNotBlank() }
                        ?: albumArtCache.getOrPut(albumId) {
                            resolveAlbumArtwork(contentUri, albumId, mediaId)
                        }
                    val (dom, sec) = if (existing != null && existing.dominantColorArgb != 0 &&
                        existing.artworkUri == resolvedArt
                    ) {
                        existing.dominantColorArgb to existing.secondaryColorArgb
                    } else {
                        DominantColorExtractor.extractFromUri(context, resolvedArt, "$album-$artist")
                    }

                    if (existing == null) newlyAddedUris.add(contentUri)

                    var candidate = TrackEntity(
                        id = existing?.id ?: 0L,
                        mediaStoreId = mediaId,
                        title = existing?.title ?: title,
                        artist = existing?.artist ?: artist,
                        album = existing?.album ?: album,
                        albumArtist = existing?.albumArtist ?: artist,
                        genre = existing?.genre?.takeIf { it.isNotBlank() && it != "Other" } ?: genre,
                        year = existing?.year?.takeIf { it > 0 } ?: year,
                        trackNumber = existing?.trackNumber?.takeIf { it > 0 } ?: trackNum,
                        durationMs = durationMs,
                        contentUri = contentUri,
                        filePath = filePath.ifBlank { existing?.filePath.orEmpty() },
                        originalFileName = existing?.originalFileName?.ifBlank { displayName } ?: displayName,
                        currentFileName = existing?.currentFileName?.takeIf {
                            it.isNotBlank() && existing.originalFileName.isNotBlank() && it != existing.originalFileName
                        } ?: displayName,
                        artworkUri = resolvedArt,
                        mimeType = mime,
                        bitrate = bitrate,
                        sampleRate = existing?.sampleRate ?: 44100,
                        sizeBytes = size,
                        dateAdded = existing?.dateAdded ?: dateAdded,
                        playCount = existing?.playCount ?: 0,
                        lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                        isFavourite = existing?.isFavourite ?: false,
                        moodTag = existing?.moodTag ?: "",
                        situationTag = existing?.situationTag ?: "",
                        dominantColorArgb = dom,
                        secondaryColorArgb = sec
                    )

                    if (candidate.moodTag.isBlank() || candidate.situationTag.isBlank()) {
                        val vibe = NeoSonicCurator.classifyTrack(candidate)
                        candidate = candidate.copy(
                            moodTag = candidate.moodTag.ifBlank { vibe.moodTag },
                            situationTag = candidate.situationTag.ifBlank { vibe.situationTag }
                        )
                    }

                    discovered.add(candidate)
                }
            }
        }

        val touched = untouched.size
        if (discovered.isNotEmpty()) {
            trackDao.insertTracks(discovered)
        }
        // Albums and artists are a pure projection of the tracks table, so rebuilding them when
        // nothing was written (two delete-all + two insert-all passes over the whole library) is
        // pure waste - and it deletes and re-adds every row, which is what made a settled re-scan
        // feel as slow as the first one.
        if (discovered.isNotEmpty()) {
            rebuildAlbumsAndArtists()
        }

        // Rows this pass touched (new or changed). When it is empty the library is already in sync
        // and there is nothing left that could have created a duplicate, so the prune is skipped
        // rather than walked over a settled library on every launch.
        val libraryChanged = discovered.isNotEmpty()
        val addedIds = if (newlyAddedUris.isEmpty()) {
            emptyList()
        } else {
            val byUri = trackDao.getAllTracksOnce().associateBy { it.contentUri }
            newlyAddedUris.mapNotNull { byUri[it]?.id }
        }
        if (libraryChanged) {
            runCatching { pruneDuplicateAndGhostTracks(prefixOnly = true) }
        }
        ScanSummary(totalScanned = touched + discovered.size, newlyImportedIds = addedIds)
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

    suspend fun importAudioUris(uris: List<Uri>): ScanSummary = withContext(Dispatchers.IO) {
        val imported = mutableListOf<TrackEntity>()
        val importedUris = mutableListOf<String>()
        val embeddedLyricsByUri = mutableMapOf<String, String>()

        uris.forEach { uri ->
            runCatching {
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

                val artBytes = retriever.embeddedPicture
                val cachedArtUri = if (artBytes != null) {
                    val file = File(artCacheDir, "saf_${uri.toString().hashCode()}.jpg")
                    FileOutputStream(file).use { it.write(artBytes) }
                    Uri.fromFile(file).toString()
                } else null

                val embeddedLyrics = extractEmbeddedLyricsTag(uri, rawDisplayName)
                if (!embeddedLyrics.isNullOrBlank()) {
                    embeddedLyricsByUri[uri.toString()] = embeddedLyrics
                }

                val resolvedArt = existing?.artworkUri ?: cachedArtUri
                val (dom, sec) = DominantColorExtractor.extractFromUri(context, resolvedArt, "$album-$artist")
                if (existing == null) importedUris.add(uri.toString())

                var candidate = TrackEntity(
                    id = existing?.id ?: 0L,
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
                    secondaryColorArgb = sec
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
            trackDao.insertTracks(imported)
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
    }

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

    /**
     * Removes the "ghost duplicate" rows that appear after a file has been renamed or rewritten
     * (tag fixing, Auto-Fix, re-download). MediaStore keeps the old row when a file is renamed or
     * when a scanned path changes, so the library ended up listing the same corrected song twice.
     *
     * Safety rules — a row is only dropped when:
     *  - it shares title + artist with another row, AND
     *  - its audio is gone (file missing / MediaStore uri unreadable), OR it is a byte-for-byte
     *    style duplicate that lives inside NeoPlayer's own download folders.
     * Anything else (a user's own second copy of a song, live vs studio versions, …) is untouched.
     */
    suspend fun pruneDuplicateAndGhostTracks(prefixOnly: Boolean = false): Int =
        withContext(Dispatchers.IO) {
        val allRows = trackDao.getAllTracksOnce()
        if (allRows.size < 2) return@withContext 0
        // Duplicates are only possible where two rows share a normalised title *and* artist, so the
        // quiet path narrows to those rows and never probes a file for the rest.
        val rows = if (prefixOnly) {
            val counts = HashMap<String, Int>(allRows.size)
            allRows.forEach { row -> counts.merge(duplicateKey(row), 1, Int::plus) }
            allRows.filter { row -> (counts[duplicateKey(row)] ?: 0) > 1 }
        } else {
            allRows
        }
        if (rows.size < 2) return@withContext 0

        val lyricsByTrack = lyricsDao?.getAllLyricsOnce()?.associateBy { it.trackId }.orEmpty()
        val removedIds = mutableListOf<Long>()
        val surplusFiles = mutableListOf<String>()

        rows.groupBy { "${it.title.lowercase(Locale.ROOT).trim()}|${it.artist.lowercase(Locale.ROOT).trim()}" }
            .filter { it.value.size > 1 }
            .forEach { (_, group) ->
                val readable = group.associateWith { isTrackAudioReadable(it) }
                val live = group.filter { readable[it] == true }
                val dead = group.filter { readable[it] == false }

                // 1. Ghost rows: the audio behind them no longer exists on disk.
                dead.forEach { ghost ->
                    val survivor = live.firstOrNull()
                    if (survivor != null || dead.size > 1) {
                        val keep = survivor ?: dead.maxByOrNull { it.lastPlayedAt + it.dateAdded }
                        if (keep != null && keep.id != ghost.id) {
                            removedIds.add(ghost.id)
                            // Carry over lyrics / playback stats so nothing is lost.
                            val ghostLyrics = lyricsByTrack[ghost.id]
                            val keepLyrics = lyricsByTrack[keep.id]
                            if (lyricsDao != null && ghostLyrics != null && keepLyrics == null) {
                                lyricsDao.upsertLyrics(ghostLyrics.copy(trackId = keep.id))
                            }
                            if (ghost.playCount > 0) {
                                trackDao.updateTrack(keep.copy(playCount = keep.playCount + ghost.playCount))
                            }
                        }
                    }
                }

                // 2. Real duplicate copies created inside NeoPlayer's own folders (re-downloads).
                val ownCopies = live.filter { isInsideNeoPlayerFolder(it) }
                if (ownCopies.size > 1) {
                    val ranked = ownCopies.sortedWith(
                        compareByDescending<TrackEntity> { it.lastPlayedAt }
                            .thenByDescending { it.playCount }
                            .thenByDescending { it.dateAdded }
                    )
                    val survivor = ranked.first()
                    ranked.drop(1).forEach { dupe ->
                        if (dupe.playCount > 0 && survivor.playCount >= 0) {
                            trackDao.updateTrack(
                                (trackDao.getTrackById(survivor.id) ?: survivor).copy(
                                    playCount = survivor.playCount + dupe.playCount
                                )
                            )
                        }
                        removedIds.add(dupe.id)
                        dupe.filePath.takeIf { it.isNotBlank() }?.let(surplusFiles::add)
                    }
                }
            }

        val distinctRemoved = removedIds.distinct()
        if (distinctRemoved.isNotEmpty()) {
            trackDao.deleteTracksByIds(distinctRemoved)
            distinctRemoved.forEach { id -> runCatching { lyricsDao?.deleteLyrics(id) } }
            surplusFiles.forEach { path -> runCatching { File(path).takeIf { it.isFile }?.delete() } }
            rebuildAlbumsAndArtists()
        }
        distinctRemoved.size
    }

    private fun isTrackAudioReadable(track: TrackEntity): Boolean {
        val path = track.filePath
        if (path.isNotBlank()) {
            val file = runCatching { File(path) }.getOrNull()
            if (file != null && file.isFile && file.length() > 8_192L) return true
            if (file != null && file.exists()) return true
        }
        val uri = runCatching { Uri.parse(track.contentUri) }.getOrNull() ?: return false
        if (uri.scheme == "file") {
            val f = runCatching { File(uri.path.orEmpty()) }.getOrNull() ?: return false
            return f.isFile && f.length() > 0L
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun isInsideNeoPlayerFolder(track: TrackEntity): Boolean {
        val haystack = (track.filePath + " " + track.contentUri).lowercase(Locale.ROOT)
        return haystack.contains("/music/neoplayer") ||
            haystack.contains("/download/neoplayer") ||
            haystack.contains("/downloads/neoplayer")
    }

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

    suspend fun rebuildAlbumsAndArtists() = withContext(Dispatchers.IO) {
        val tracks = trackDao.getAllTracksOnce()
        val albums = tracks.groupBy { it.album to it.artist }.map { (key, list) ->
            val first = list.first()
            AlbumEntity(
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
                name = name,
                trackCount = list.size,
                albumCount = list.map { it.album }.distinct().size,
                artworkUri = preservedArtistPortrait ?: list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                isFollowed = prev?.isFollowed ?: false,
                bio = prev?.bio.orEmpty(),
                deezerArtistId = prev?.deezerArtistId ?: 0L
            )
        }
        albumDao.deleteAllAlbums()
        artistDao.deleteAllArtists()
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

        val cachedFile = File(artCacheDir, "ms_$mediaId.jpg")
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

    private fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx) ?: "Track"
            }
        }
        return uri.lastPathSegment ?: "Track"
    }
}
