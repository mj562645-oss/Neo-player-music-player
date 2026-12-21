package com.neoplayer.app.data.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.neoplayer.app.data.local.LibrarySyncCheckpoint
import com.neoplayer.app.data.local.TrackEntity
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Query boundary used ONLY by MediaStoreScanner. Failed/partial cursors never establish absence. */
internal class MediaStoreSnapshotReader(
    private val context: Context,
    private val mountedVolumes: () -> Set<String> = {
        if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(context) else setOf("external")
    },
    private val providerVersion: (String) -> String = { volume ->
        if (Build.VERSION.SDK_INT >= 30) MediaStore.getVersion(context, volume)
        else if (Build.VERSION.SDK_INT >= 29) MediaStore.getVersion(context).orEmpty() else "legacy"
    },
    private val providerGeneration: (String) -> Long = { volume ->
        if (Build.VERSION.SDK_INT >= 30) MediaStore.getGeneration(context, volume) else -1L
    }
) : LibrarySnapshotSource {
    private val resolver get() = context.contentResolver

    override suspend fun read(existing: List<TrackEntity>, checkpoints: List<LibrarySyncCheckpoint>, force: Boolean): LibrarySnapshot {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
            return LibrarySnapshot(emptyList(), emptySet(), permissionGranted = false)
        }
        val volumes = try {
            mountedVolumes()
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { return LibrarySnapshot(emptyList(), emptySet(), volumesKnown = false) }
        val results = volumes.sorted().map { volume ->
            currentCoroutineContext().ensureActive()
            try {
                val version = providerVersion(volume)
                val generation = providerGeneration(volume)
                val checkpoint = checkpoints.firstOrNull { it.volume == volume }
                val old = existing.filter { it.mediaVolume == volume }
                if (!force && generation >= 0 && checkpoint?.version == version && checkpoint.generation == generation &&
                    old.all { it.availability == LibraryAvailability.AVAILABLE } && existing.none { LibraryReconciliation.isMediaStoreTrack(it) && it.mediaVolume.isBlank() }) {
                    VolumeSnapshot(volume, version, generation, unchanged = true)
                } else {
                    val tracks = query(volume, version, existing)
                    // A mutation during enumeration is not an authoritative deletion snapshot.
                    val stable = providerVersion(volume) == version && providerGeneration(volume) == generation
                    VolumeSnapshot(volume, version, generation, tracks, complete = stable)
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { VolumeSnapshot(volume, complete = false) }
        }
        return LibrarySnapshot(results, volumes)
    }

    private suspend fun query(volume: String, version: String, existing: List<TrackEntity>): List<TrackEntity> {
        val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(volume)
            else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = mutableListOf("_id", "_display_name", "title", "artist", "album", "album_id", "duration", "mime_type",
            "_size", "date_added", "date_modified", "track", "year", "_data")
        if (Build.VERSION.SDK_INT >= 29) columns += listOf("relative_path", "is_pending")
        if (Build.VERSION.SDK_INT >= 30) columns += listOf("generation_modified", "is_trashed", "genre", "bitrate")
        val selection = buildString {
            append("is_music != 0 AND duration >= 8000")
            if (Build.VERSION.SDK_INT >= 29) append(" AND is_pending = 0")
            if (Build.VERSION.SDK_INT >= 30) append(" AND is_trashed = 0")
        }
        val rows = mutableListOf<TrackEntity>()
        val oldByUri = existing.associateBy { it.contentUri }
        val cursor = resolver.query(collection, columns.toTypedArray(), selection, null, null)
            ?: throw IOException("MediaStore enumeration unavailable")
        cursor.use { c ->
            fun text(name: String): String = c.getColumnIndex(name).takeIf { it >= 0 }?.let { if (c.isNull(it)) "" else c.getString(it) }.orEmpty()
            fun number(name: String): Long = c.getColumnIndex(name).takeIf { it >= 0 }?.let { c.getLong(it) } ?: 0L
            // Required identity columns must exist even when a provider returns zero rows.
            for (name in listOf("_id", "_size", "duration", "_display_name")) c.getColumnIndexOrThrow(name)
            while (c.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = number("_id")
                if (id <= 0) throw IOException("Invalid MediaStore identity")
                val uri = ContentUris.withAppendedId(collection, id)
                val old = oldByUri[uri.toString()]
                val size = number("_size")
                val modified = number("date_modified")
                val rowGeneration = number("generation_modified")
                var availability = LibraryAvailability.AVAILABLE
                val fingerprint = try {
                    if (old != null && old.audioFingerprint.isNotBlank() && old.mediaVersion == version &&
                        old.sizeBytes == size && old.dateModifiedSeconds == modified && old.mediaGeneration == rowGeneration) {
                        resolver.openAssetFileDescriptor(uri, "r")?.use { } ?: throw IOException("Unreadable audio")
                        old.audioFingerprint
                    } else fingerprint(uri)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: SecurityException) { availability = LibraryAvailability.PERMISSION; "" }
                catch (_: Exception) { availability = LibraryAvailability.UNREADABLE; "" }
                rows += TrackEntity(
                    mediaStoreId = id, title = text("title").ifBlank { "Unknown Track" },
                    artist = text("artist").takeUnless { it.isBlank() || it == "<unknown>" } ?: "Unknown Artist",
                    album = text("album").takeUnless { it.isBlank() || it == "<unknown>" } ?: "Single",
                    genre = text("genre").ifBlank { "Other" }, year = number("year").toInt(),
                    trackNumber = number("track").toInt() % 1000, durationMs = number("duration"),
                    contentUri = uri.toString(), filePath = text("_data"), currentFileName = text("_display_name"),
                    originalFileName = text("_display_name"), mimeType = text("mime_type").ifBlank { "audio/mpeg" },
                    sizeBytes = size, dateAdded = number("date_added") * 1000L,
                    bitrate = number("bitrate").toInt(), mediaVolume = volume, mediaVersion = version,
                    relativePath = text("relative_path"), dateModifiedSeconds = modified, mediaGeneration = rowGeneration,
                    audioFingerprint = fingerprint, availability = availability,
                    artworkUri = "content://media/$volume/audio/albumart/${number("album_id")}"
                )
            }
        }
        if (rows.map { it.contentUri }.distinct().size != rows.size) throw IOException("Duplicate provider identity")
        return rows
    }

    private suspend fun fingerprint(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        } ?: throw IOException("Unreadable audio")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
