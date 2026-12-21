package com.neoplayer.app.data.media

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.neoplayer.app.data.local.LyricsDao
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.theme.DominantColorExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.io.FileOutputStream

data class TagEditRequest(
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val moodTag: String,
    val situationTag: String = "",
    val newArtworkUri: String? = null,
    val plainLyrics: String? = null,
    val syncedLrc: String? = null,
    val lyricsSource: String = "Embedded",
    val renameFile: Boolean = true
)

data class TagUndoSnapshot(
    val previousTrack: TrackEntity,
    val previousLyrics: LyricsEntity?
)

sealed interface TagWriteResult {
    data class Success(
        val updatedTrack: TrackEntity,
        val embeddedInFile: Boolean,
        val renamedFile: Boolean = false
    ) : TagWriteResult

    data class PermissionRequired(val intentSender: IntentSender) : TagWriteResult
    data class Error(val message: String) : TagWriteResult
}

class TagEditorRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao,
    private val scanner: MediaStoreScanner
) {
    private val undoSnapshots = mutableMapOf<Long, TagUndoSnapshot>()
    private val artDir = File(context.filesDir, "custom_covers").apply { mkdirs() }

    fun hasUndoSnapshot(trackId: Long): Boolean = undoSnapshots.containsKey(trackId)

    /**
     * On Android 11+ (API 30+), builds a single batch MediaStore.createWriteRequest IntentSender
     * for all MediaStore audio URIs in `tracks` that do not yet have write permission, so
     * One-Tap "Auto-Fix All Songs" can write tags, artwork, lyrics, and rename ALL files cleanly.
     */
    fun createBatchWriteConsentIfNeeded(tracks: List<TrackEntity>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val pid = Process.myPid()
        val uid = Process.myUid()
        val ungrantedUris = tracks.mapNotNull { track ->
            val uri = runCatching { Uri.parse(track.contentUri) }.getOrNull() ?: return@mapNotNull null
            if (uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY) {
                val granted = context.checkUriPermission(
                    uri,
                    pid,
                    uid,
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) uri else null
            } else {
                null
            }
        }.distinct()

        if (ungrantedUris.isEmpty()) return null
        return runCatching {
            MediaStore.createWriteRequest(context.contentResolver, ungrantedUris).intentSender
        }.getOrNull()
    }

    suspend fun saveSnapshotForUndo(track: TrackEntity) {
        val prevLyrics = lyricsDao.getLyricsForTrack(track.id)
        undoSnapshots[track.id] = TagUndoSnapshot(previousTrack = track, previousLyrics = prevLyrics)
    }

    suspend fun undoLastEdit(trackId: Long): TrackEntity? = withContext(Dispatchers.IO) {
        val snap = undoSnapshots.remove(trackId) ?: return@withContext null
        val prev = snap.previousTrack
        val cur = trackDao.getTrackById(trackId)
        if (cur != null && prev.currentFileName.isNotBlank() && prev.currentFileName != cur.currentFileName) {
            runCatching {
                renameUnderlyingAudioFile(
                    uri = Uri.parse(cur.contentUri),
                    currentFilePath = cur.filePath,
                    targetFileName = prev.currentFileName,
                    title = prev.title,
                    artist = prev.artist,
                    album = prev.album
                )
            }
        }
        trackDao.updateTrack(prev)
        if (snap.previousLyrics != null) {
            lyricsDao.upsertLyrics(snap.previousLyrics)
        }
        scanner.rebuildAlbumsAndArtists()
        prev
    }

    suspend fun embedLyricsIntoTrackFile(trackId: Long, plain: String, syncedLrc: String, source: String): Boolean =
        withContext(Dispatchers.IO) {
            val track = trackDao.getTrackById(trackId) ?: return@withContext false
            val lyricsEntity = LyricsEntity(
                trackId = trackId,
                plainLyrics = plain,
                syncedLrc = syncedLrc,
                source = source
            )
            lyricsDao.upsertLyrics(lyricsEntity)
            val classified = NeoSonicCurator.classifyTrack(track, lyrics = lyricsEntity)
            trackDao.updateMoodAndSituation(trackId, classified.moodTag, classified.situationTag)
            val lyricsText = syncedLrc.ifBlank { plain }.takeIf { it.isNotBlank() } ?: return@withContext false
            runCatching {
                writeEmbeddedTagsWithJAudioTagger(
                    uri = Uri.parse(track.contentUri),
                    track = track.copy(moodTag = classified.moodTag, situationTag = classified.situationTag),
                    artworkUri = track.artworkUri,
                    lyricsToEmbed = lyricsText
                )
            }.getOrDefault(false)
        }

    suspend fun applyTagEdit(request: TagEditRequest, writeToAudioFile: Boolean = true, rebuildCollections: Boolean = true): TagWriteResult =
        withContext(Dispatchers.IO) {
            val current = trackDao.getTrackById(request.trackId)
                ?: return@withContext TagWriteResult.Error("Track not found in library")

            saveSnapshotForUndo(current)

            val existingLyrics = lyricsDao.getLyricsForTrack(current.id)
            val resolvedPlain = request.plainLyrics?.takeIf { it.isNotBlank() } ?: existingLyrics?.plainLyrics.orEmpty()
            val resolvedSynced = request.syncedLrc?.takeIf { it.isNotBlank() } ?: existingLyrics?.syncedLrc.orEmpty()

            if (!request.plainLyrics.isNullOrBlank() || !request.syncedLrc.isNullOrBlank()) {
                lyricsDao.upsertLyrics(
                    LyricsEntity(
                        trackId = current.id,
                        plainLyrics = resolvedPlain,
                        syncedLrc = resolvedSynced,
                        source = request.lyricsSource
                    )
                )
            }

            val lyricsToEmbed = resolvedSynced.ifBlank { resolvedPlain }.takeIf { it.isNotBlank() }

            val resolvedArtworkUri = if (!request.newArtworkUri.isNullOrBlank() && request.newArtworkUri != current.artworkUri) {
                persistCoverToAppStorage(request.trackId, request.newArtworkUri) ?: request.newArtworkUri
            } else {
                current.artworkUri
            }

            val finalTitle = request.title.trim().ifBlank { current.title }
            val finalArtist = request.artist.trim().ifBlank { current.artist }
            val finalAlbum = request.album.trim().ifBlank { current.album }

            val (dom, sec) = DominantColorExtractor.extractFromUri(
                context,
                resolvedArtworkUri,
                "$finalAlbum-$finalArtist"
            )

            val uri = Uri.parse(current.contentUri)
            val ext = resolveExtension(current)
            val priorFileName = current.currentFileName
                .ifBlank { current.filePath.replace('\\', '/').substringAfterLast('/') }
                .ifBlank { queryDisplayName(uri) }
                .ifBlank { "${current.title}.$ext" }

            val preservedOriginalFileName = current.originalFileName.ifBlank { priorFileName }
            val targetFileName = NeoSonicCurator.sanitizeAudioFileName(finalArtist, finalTitle, ext)

            var updatedTrack = current.copy(
                title = finalTitle,
                artist = finalArtist,
                album = finalAlbum,
                albumArtist = request.albumArtist.trim().ifBlank { finalArtist },
                genre = request.genre.trim().ifBlank { current.genre.ifBlank { "Other" } },
                year = request.year,
                trackNumber = request.trackNumber,
                moodTag = request.moodTag.trim(),
                situationTag = request.situationTag.trim().ifBlank { current.situationTag },
                originalFileName = preservedOriginalFileName,
                currentFileName = priorFileName,
                artworkUri = resolvedArtworkUri,
                dominantColorArgb = dom,
                secondaryColorArgb = sec
            )

            if (updatedTrack.moodTag.isBlank() || updatedTrack.situationTag.isBlank()) {
                val lrcRef = if (!lyricsToEmbed.isNullOrBlank()) {
                    LyricsEntity(trackId = current.id, plainLyrics = resolvedPlain, syncedLrc = resolvedSynced)
                } else existingLyrics
                val vibe = NeoSonicCurator.classifyTrack(updatedTrack, lyrics = lrcRef)
                updatedTrack = updatedTrack.copy(
                    moodTag = updatedTrack.moodTag.ifBlank { vibe.moodTag },
                    situationTag = updatedTrack.situationTag.ifBlank { vibe.situationTag }
                )
            }

            var embeddedOk = false
            var renamedOk = false

            if (writeToAudioFile) {
                try {
                    embeddedOk = writeEmbeddedTagsWithJAudioTagger(
                        uri = uri,
                        track = updatedTrack,
                        artworkUri = resolvedArtworkUri,
                        lyricsToEmbed = lyricsToEmbed
                    )
                    if (request.renameFile && targetFileName != priorFileName) {
                        val renameOutcome = renameUnderlyingAudioFile(
                            uri = uri,
                            currentFilePath = updatedTrack.filePath,
                            targetFileName = targetFileName,
                            title = finalTitle,
                            artist = finalArtist,
                            album = finalAlbum
                        )
                        if (renameOutcome != null) {
                            renamedOk = true
                            // Drop any other library row that still points at the pre-rename path
                            // or at the previous file name, so the corrected file never shows up
                            // twice after a Fix / Auto-Fix pass.
                            runCatching {
                                val oldUriKey = NeoFileDeduplicator.pathKey(uri.toString())
                                val oldPathKey = NeoFileDeduplicator.pathKey(current.filePath)
                                val newUriKey = NeoFileDeduplicator.pathKey(renameOutcome.first)
                                val staleIds = trackDao.getAllTracksOnce()
                                    .filter { other ->
                                        other.id != updatedTrack.id &&
                                            NeoFileDeduplicator.pathKey(other.contentUri) != newUriKey &&
                                            (
                                                NeoFileDeduplicator.pathKey(other.contentUri) == oldUriKey ||
                                                    (oldPathKey.isNotBlank() &&
                                                        NeoFileDeduplicator.pathKey(other.filePath) == oldPathKey) ||
                                                    (priorFileName.isNotBlank() &&
                                                        other.currentFileName.equals(priorFileName, ignoreCase = true))
                                                )
                                    }
                                    .map { it.id }
                                if (staleIds.isNotEmpty()) {
                                    // Carry the previous row's play stats + lyrics onto the
                                    // corrected row before deleting the stale duplicates.
                                    val moved = trackDao.getTrackById(updatedTrack.id) ?: updatedTrack
                                    val staleRows = trackDao.getTrackByIds(staleIds)
                                    val extraPlays = staleRows.sumOf { it.playCount }
                                    if (extraPlays > 0) {
                                        updatedTrack = moved.copy(playCount = moved.playCount + extraPlays)
                                    }
                                    val keptLyrics = lyricsDao.getLyricsForTrack(moved.id)
                                    if (keptLyrics == null || keptLyrics.plainLyrics.isBlank()) {
                                        staleIds.forEach { staleId ->
                                            val staleLyrics = lyricsDao.getLyricsForTrack(staleId)
                                            if (staleLyrics != null && staleLyrics.plainLyrics.isNotBlank()) {
                                                lyricsDao.upsertLyrics(staleLyrics.copy(trackId = moved.id))
                                            }
                                        }
                                    }
                                    trackDao.deleteTracksByIds(staleIds)
                                    staleIds.forEach { id -> runCatching { lyricsDao.deleteLyrics(id) } }
                                }
                            }
                            updatedTrack = updatedTrack.copy(
                                contentUri = renameOutcome.first,
                                filePath = renameOutcome.second,
                                currentFileName = targetFileName
                            )
                        }
                    }
                } catch (secEx: SecurityException) {
                    trackDao.updateTrack(updatedTrack)
                    if (rebuildCollections) scanner.rebuildAlbumsAndArtists()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                        return@withContext TagWriteResult.PermissionRequired(pendingIntent.intentSender)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && secEx is RecoverableSecurityException) {
                        return@withContext TagWriteResult.PermissionRequired(secEx.userAction.actionIntent.intentSender)
                    }
                } catch (_: Throwable) {
                    embeddedOk = false
                }
            }

            trackDao.updateTrack(updatedTrack)
            if (rebuildCollections) scanner.rebuildAlbumsAndArtists()
            TagWriteResult.Success(
                updatedTrack = updatedTrack,
                embeddedInFile = embeddedOk,
                renamedFile = renamedOk
            )
        }

    private fun resolveExtension(track: TrackEntity): String {
        val fromName = track.currentFileName.substringAfterLast('.', "")
            .ifBlank { track.filePath.substringAfterLast('.', "") }
            .lowercase()
        if (fromName in setOf("mp3", "flac", "m4a", "mp4", "ogg", "opus", "wav", "aac")) {
            return fromName
        }
        return when {
            track.mimeType.contains("flac", ignoreCase = true) -> "flac"
            track.mimeType.contains("mp4", ignoreCase = true) || track.mimeType.contains("m4a", ignoreCase = true) -> "m4a"
            track.mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            track.mimeType.contains("wav", ignoreCase = true) -> "wav"
            else -> "mp3"
        }
    }

    private fun renameUnderlyingAudioFile(
        uri: Uri,
        currentFilePath: String,
        targetFileName: String,
        title: String,
        artist: String,
        album: String
    ): Pair<String, String>? {
        val uriStr = uri.toString()

        // 1. MediaStore content://media/... rename + metadata sync
        if (uriStr.startsWith("content://media/")) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, targetFileName)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, album)
            }
            val updatedRows = context.contentResolver.update(uri, values, null, null)
            if (updatedRows > 0) {
                val newPath = if (currentFilePath.isNotBlank()) {
                    val parent = File(currentFilePath).parent
                    if (parent != null) File(parent, targetFileName).absolutePath else currentFilePath
                } else currentFilePath
                return uriStr to newPath
            }
        }

        // 2. SAF Document URI rename
        if (DocumentsContract.isDocumentUri(context, uri)) {
            val renamedUri = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, uri, targetFileName)
            }.getOrNull()
            if (renamedUri != null) {
                return renamedUri.toString() to currentFilePath
            }
        }

        // 3. Direct File path rename fallback
        if (currentFilePath.isNotBlank()) {
            val oldFile = File(currentFilePath)
            val parent = oldFile.parentFile
            if (oldFile.exists() && parent != null) {
                val destFile = File(parent, targetFileName)
                if (!destFile.exists() && oldFile.renameTo(destFile)) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(destFile.absolutePath, oldFile.absolutePath),
                        null,
                        null
                    )
                    val nextUri = if (uri.scheme == "file") Uri.fromFile(destFile).toString() else uriStr
                    return nextUri to destFile.absolutePath
                }
            }
        }

        return null
    }

    private fun writeEmbeddedTagsWithJAudioTagger(
        uri: Uri,
        track: TrackEntity,
        artworkUri: String?,
        lyricsToEmbed: String?
    ): Boolean {
        val ext = resolveExtension(track)
        val tempFile = File(context.cacheDir, "tag_edit_${track.id}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        } ?: return false

        return try {
            val audioFile = AudioFileIO.read(tempFile)
            val tag = audioFile.tagOrCreateAndSetDefault
            tag.setField(FieldKey.TITLE, track.title)
            tag.setField(FieldKey.ARTIST, track.artist)
            tag.setField(FieldKey.ALBUM, track.album)
            if (track.albumArtist.isNotBlank()) tag.setField(FieldKey.ALBUM_ARTIST, track.albumArtist)
            if (track.genre.isNotBlank()) tag.setField(FieldKey.GENRE, track.genre)
            if (track.year > 0) tag.setField(FieldKey.YEAR, track.year.toString())
            if (track.trackNumber > 0) tag.setField(FieldKey.TRACK, track.trackNumber.toString())
            if (track.moodTag.isNotBlank()) tag.setField(FieldKey.MOOD, track.moodTag)
            if (!lyricsToEmbed.isNullOrBlank()) {
                runCatching { tag.setField(FieldKey.LYRICS, lyricsToEmbed) }
            }

            if (!artworkUri.isNullOrBlank()) {
                val artBytes = context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { it.readBytes() }
                if (artBytes != null && artBytes.isNotEmpty()) {
                    val artTemp = File(context.cacheDir, "art_${track.id}.jpg")
                    artTemp.writeBytes(artBytes)
                    tag.deleteArtworkField()
                    tag.setField(ArtworkFactory.createArtworkFromFile(artTemp))
                    artTemp.delete()
                }
            }
            audioFile.commit()

            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                tempFile.inputStream().use { it.copyTo(out) }
            } ?: return false
            true
        } finally {
            tempFile.delete()
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return@use c.getString(idx).orEmpty()
                }
                ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun persistCoverToAppStorage(trackId: Long, sourceUriString: String): String? {
        return runCatching {
            val uri = Uri.parse(sourceUriString)
            val outFile = File(artDir, "cover_${trackId}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: return null
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }
}
