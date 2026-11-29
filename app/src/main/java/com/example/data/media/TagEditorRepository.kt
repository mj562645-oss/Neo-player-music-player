package com.example.data.media

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.data.local.LyricsDao
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import com.example.ui.theme.DominantColorExtractor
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
    val newArtworkUri: String? = null
)

data class TagUndoSnapshot(
    val previousTrack: TrackEntity,
    val previousLyrics: LyricsEntity?
)

sealed interface TagWriteResult {
    data class Success(val updatedTrack: TrackEntity, val embeddedInFile: Boolean) : TagWriteResult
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

    suspend fun saveSnapshotForUndo(track: TrackEntity) {
        val prevLyrics = lyricsDao.getLyricsForTrack(track.id)
        undoSnapshots[track.id] = TagUndoSnapshot(previousTrack = track, previousLyrics = prevLyrics)
    }

    suspend fun undoLastEdit(trackId: Long): TrackEntity? = withContext(Dispatchers.IO) {
        val snap = undoSnapshots.remove(trackId) ?: return@withContext null
        trackDao.updateTrack(snap.previousTrack)
        if (snap.previousLyrics != null) {
            lyricsDao.upsertLyrics(snap.previousLyrics)
        }
        scanner.rebuildAlbumsAndArtists()
        snap.previousTrack
    }

    suspend fun applyTagEdit(request: TagEditRequest, writeToAudioFile: Boolean = true): TagWriteResult =
        withContext(Dispatchers.IO) {
            val current = trackDao.getTrackById(request.trackId)
                ?: return@withContext TagWriteResult.Error("Track not found in library")

            saveSnapshotForUndo(current)

            val resolvedArtworkUri = if (!request.newArtworkUri.isNullOrBlank() && request.newArtworkUri != current.artworkUri) {
                persistCoverToAppStorage(request.trackId, request.newArtworkUri) ?: request.newArtworkUri
            } else {
                current.artworkUri
            }

            val (dom, sec) = DominantColorExtractor.extractFromUri(
                context,
                resolvedArtworkUri,
                "${request.album}-${request.artist}"
            )

            val updatedTrack = current.copy(
                title = request.title.trim().ifBlank { current.title },
                artist = request.artist.trim().ifBlank { current.artist },
                album = request.album.trim().ifBlank { current.album },
                albumArtist = request.albumArtist.trim(),
                genre = request.genre.trim().ifBlank { "Other" },
                year = request.year,
                trackNumber = request.trackNumber,
                moodTag = request.moodTag.trim(),
                artworkUri = resolvedArtworkUri,
                dominantColorArgb = dom,
                secondaryColorArgb = sec
            )

            var embeddedOk = false
            if (writeToAudioFile) {
                val uri = Uri.parse(current.contentUri)
                try {
                    embeddedOk = writeEmbeddedTagsWithJAudioTagger(uri, updatedTrack, resolvedArtworkUri)
                } catch (secEx: SecurityException) {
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
            scanner.rebuildAlbumsAndArtists()
            TagWriteResult.Success(updatedTrack = updatedTrack, embeddedInFile = embeddedOk)
        }

    private fun writeEmbeddedTagsWithJAudioTagger(
        uri: Uri,
        track: TrackEntity,
        artworkUri: String?
    ): Boolean {
        val ext = when {
            track.mimeType.contains("flac", ignoreCase = true) -> "flac"
            track.mimeType.contains("mp4", ignoreCase = true) || track.mimeType.contains("m4a", ignoreCase = true) -> "m4a"
            track.mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            track.mimeType.contains("wav", ignoreCase = true) -> "wav"
            else -> "mp3"
        }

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
