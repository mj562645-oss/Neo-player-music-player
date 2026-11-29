package com.example.data.media

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.local.AlbumDao
import com.example.data.local.AlbumEntity
import com.example.data.local.ArtistDao
import com.example.data.local.ArtistEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import com.example.ui.theme.DominantColorExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

data class ScanSummary(
    val totalScanned: Int,
    val newlyImportedIds: List<Long>
)

class MediaStoreScanner(
    private val context: Context,
    private val trackDao: TrackDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao
) {
    private val artCacheDir = File(context.filesDir, "artwork_cache").apply { mkdirs() }

    suspend fun scanDeviceMediaStore(): ScanSummary = withContext(Dispatchers.IO) {
        val existingByUri = trackDao.getAllTracksOnce().associateBy { it.contentUri }
        val discovered = mutableListOf<TrackEntity>()
        val newlyAddedUris = mutableListOf<String>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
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

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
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

                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                    val artist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Unknown Artist"
                    val album = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Single"
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol)
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val size = cursor.getLong(sizeCol)
                    val dateAdded = cursor.getLong(dateCol) * 1000L
                    val trackNum = cursor.getInt(trackCol) % 1000
                    val year = cursor.getInt(yearCol)
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val genre = if (genreCol >= 0) {
                        cursor.getString(genreCol)?.takeIf { it.isNotBlank() } ?: "Other"
                    } else "Other"
                    val bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                    val albumArtUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    ).toString()

                    val verifiedArtUri = verifyOrExtractArtUri(contentUri, albumArtUri, mediaId)
                    val existing = existingByUri[contentUri]
                    val (dom, sec) = if (existing != null && existing.dominantColorArgb != 0) {
                        existing.dominantColorArgb to existing.secondaryColorArgb
                    } else {
                        DominantColorExtractor.extractFromUri(context, verifiedArtUri, "$album-$artist")
                    }

                    if (existing == null) newlyAddedUris.add(contentUri)

                    discovered.add(
                        TrackEntity(
                            id = existing?.id ?: 0L,
                            mediaStoreId = mediaId,
                            title = existing?.title ?: title,
                            artist = existing?.artist ?: artist,
                            album = existing?.album ?: album,
                            albumArtist = existing?.albumArtist ?: artist,
                            genre = existing?.genre?.takeIf { it.isNotBlank() } ?: genre,
                            year = existing?.year?.takeIf { it > 0 } ?: year,
                            trackNumber = existing?.trackNumber?.takeIf { it > 0 } ?: trackNum,
                            durationMs = durationMs,
                            contentUri = contentUri,
                            filePath = filePath,
                            artworkUri = existing?.artworkUri ?: verifiedArtUri,
                            mimeType = mime,
                            bitrate = bitrate,
                            sampleRate = existing?.sampleRate ?: 44100,
                            sizeBytes = size,
                            dateAdded = existing?.dateAdded ?: dateAdded,
                            playCount = existing?.playCount ?: 0,
                            lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                            isFavourite = existing?.isFavourite ?: false,
                            moodTag = existing?.moodTag ?: "",
                            dominantColorArgb = dom,
                            secondaryColorArgb = sec
                        )
                    )
                }
            }
        }

        if (discovered.isNotEmpty()) {
            trackDao.insertTracks(discovered)
        }
        rebuildAlbumsAndArtists()

        val allTracks = trackDao.getAllTracksOnce()
        val newIds = allTracks.filter { it.contentUri in newlyAddedUris }.map { it.id }
        ScanSummary(totalScanned = discovered.size, newlyImportedIds = newIds)
    }

    suspend fun importAudioUris(uris: List<Uri>): ScanSummary = withContext(Dispatchers.IO) {
        val imported = mutableListOf<TrackEntity>()
        val importedUris = mutableListOf<String>()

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
                val fallbackName = queryDisplayName(uri).substringBeforeLast(".")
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

                val (dom, sec) = DominantColorExtractor.extractFromUri(context, cachedArtUri, "$album-$artist")
                if (existing == null) importedUris.add(uri.toString())

                imported.add(
                    TrackEntity(
                        id = existing?.id ?: 0L,
                        title = existing?.title ?: title,
                        artist = existing?.artist ?: artist,
                        album = existing?.album ?: album,
                        albumArtist = existing?.albumArtist ?: albumArtist,
                        genre = existing?.genre ?: genre,
                        year = existing?.year?.takeIf { it > 0 } ?: year,
                        trackNumber = existing?.trackNumber?.takeIf { it > 0 } ?: trackNum,
                        durationMs = durationMs,
                        contentUri = uri.toString(),
                        artworkUri = existing?.artworkUri ?: cachedArtUri,
                        mimeType = mime,
                        bitrate = bitrate,
                        dateAdded = existing?.dateAdded ?: System.currentTimeMillis(),
                        playCount = existing?.playCount ?: 0,
                        lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                        isFavourite = existing?.isFavourite ?: false,
                        moodTag = existing?.moodTag ?: "",
                        dominantColorArgb = dom,
                        secondaryColorArgb = sec
                    )
                )
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (imported.isNotEmpty()) {
            trackDao.insertTracks(imported)
            rebuildAlbumsAndArtists()
        }
        val allTracks = trackDao.getAllTracksOnce()
        val newIds = allTracks.filter { it.contentUri in importedUris }.map { it.id }
        ScanSummary(totalScanned = imported.size, newlyImportedIds = newIds)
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
        val existingArtists = mutableMapOf<String, Boolean>()
        tracks.map { it.artist }.distinct().forEach { name ->
            existingArtists[name] = artistDao.getArtistByName(name)?.isFollowed ?: false
        }
        val artists = tracks.groupBy { it.artist }.map { (name, list) ->
            ArtistEntity(
                name = name,
                trackCount = list.size,
                albumCount = list.map { it.album }.distinct().size,
                artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                isFollowed = existingArtists[name] ?: false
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
