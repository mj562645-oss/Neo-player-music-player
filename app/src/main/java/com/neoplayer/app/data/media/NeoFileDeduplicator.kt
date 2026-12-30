package com.neoplayer.app.data.media

import android.content.ContentResolver
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * Helpers that keep the library free of "ghost duplicates".
 *
 * Android's MediaStore never lets an app overwrite another app's media row, so re-downloading or
 * re-tagging a song used to leave *two* rows pointing at the same audio (the new file + the old
 * one), which showed up twice in the Library. These helpers:
 *
 *  1. pick a display name that does not collide with an existing row,
 *  2. remember which file system paths belong to the library, so a stale row can be re-used
 *     instead of inserting a second copy,
 *  3. move the DB row from the old URI onto the freshly written file when a rename/copy happens.
 */
object NeoFileDeduplicator {
    private const val TAG = "NeoFileDedup"

    /** `"Artist - Title.mp3"` -> `"Artist - Title (2).mp3"` when the name is already taken. */
    fun uniqueDisplayName(
        desired: String,
        maxAttempts: Int = 24,
        isTaken: (String) -> Boolean
    ): String {
        if (!isTaken(desired)) return desired
        val base = desired.substringBeforeLast('.', desired)
        val ext = desired.substringAfterLast('.', "").let { if (it.isBlank() || it == desired) "" else ".$it" }
        for (n in 2..maxAttempts) {
            val candidate = "$base ($n)$ext"
            if (!isTaken(candidate)) return candidate
        }
        return "$base (${System.currentTimeMillis() % 100_000})$ext"
    }

    /** True when a MediaStore audio row already exists with exactly this display name. */
    fun mediaStoreHasDisplayName(resolver: ContentResolver, displayName: String): Boolean {
        if (displayName.isBlank()) return false
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        return runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                arrayOf(displayName),
                null
            )?.use { it.count > 0 } ?: false
        }.getOrDefault(false)
    }

    /** Normalises a path/URI so the same file always compares equal. */
    fun pathKey(raw: String?): String {
        val value = raw.orEmpty().trim()
        if (value.isEmpty()) return ""
        var path = value
        if (path.startsWith("file:", ignoreCase = true)) {
            // `file:///storage/...` and `/storage/...` must produce the same key.
            path = path.substring("file:".length)
            while (path.startsWith("//")) path = path.substring(1)
            if (path.contains('%')) {
                path = runCatching { java.net.URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
            }
        }
        return path
            .substringBefore('?')
            .replace('\\', '/')
            .lowercase()
    }

    /**
     * Any existing row that already represents this audio file: same content URI, same file
     * path, same MediaStore id, or the same "Artist - Title" stem.
     */
    fun findExistingRow(
        rows: List<com.neoplayer.app.data.local.TrackEntity>,
        contentUri: String,
        filePath: String,
        displayName: String,
        title: String,
        artist: String
    ): com.neoplayer.app.data.local.TrackEntity? {
        val uriKey = pathKey(contentUri)
        val pathKey = pathKey(filePath)
        val nameKey = displayName.lowercase()
        val stemKey = displayName.substringBeforeLast('.').lowercase()

        rows.firstOrNull { uriKey.isNotBlank() && pathKey(it.contentUri) == uriKey }?.let { return it }
        rows.firstOrNull { pathKey.isNotBlank() && pathKey(it.filePath) == pathKey }?.let { return it }
        rows.firstOrNull {
            nameKey.isNotBlank() && it.currentFileName.lowercase() == nameKey
        }?.let { return it }
        rows.firstOrNull {
            stemKey.isNotBlank() && it.currentFileName.substringBeforeLast('.').lowercase() == stemKey
        }?.let { return it }
        return rows.firstOrNull {
            it.title.equals(title, ignoreCase = true) && it.artist.equals(artist, ignoreCase = true)
        }
    }

    /** Deletes the physical file that a stale row pointed at, but only inside a music folder. */
    fun deleteStaleFile(path: String?, keepPath: String?) {
        val candidate = path?.takeIf { it.isNotBlank() } ?: return
        val keep = pathKey(keepPath)
        if (pathKey(candidate) == keep) return
        val file = runCatching { File(candidate) }.getOrNull() ?: return
        if (!file.isFile) return
        val looksLikeMusic = candidate.contains("/Music/", ignoreCase = true) ||
            candidate.contains("/NeoPlayer/", ignoreCase = true) ||
            candidate.contains("/Download", ignoreCase = true)
        if (!looksLikeMusic) return
        runCatching { file.delete() }.onFailure { Log.w(TAG, "Could not remove stale file $candidate", it) }
    }
}
