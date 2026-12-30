package com.neoplayer.app.data.media

import android.content.Context
import android.net.Uri
import com.neoplayer.app.data.local.LyricsDao
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.io.FileOutputStream

/**
 * Lyrics that live inside the audio file itself
 * (ID3v2 `USLT` / Vorbis `LYRICS` / MP4 `©lyr`) or in a sidecar `.lrc` file.
 */
data class EmbeddedLyrics(
    val plain: String = "",
    val synced: String = "",
    val origin: String = "Embedded File"
) {
    val hasContent: Boolean get() = plain.isNotBlank() || synced.isNotBlank()
}

/**
 * Normalises whatever artists/taggers wrote into the lyrics frame:
 *  - real synced LRC (`[00:12.50]line`)
 *  - "unsynced LRC" (`[00:00.00] paragraph text`)
 *  - plain paragraphs
 *  - files that also carry `[ar:]`, `[ti:]`, `[offset:]` metadata headers
 */
object EmbeddedLyricsParser {
    private val timestampRegex = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
    private val metadataRegex = Regex(
        """^\[(ar|ti|al|by|offset|re|ve|length|au|tool|encoding|language|unsyncedlyrics|kana):[^]]*]\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String?): EmbeddedLyrics {
        val clean = raw
            .orEmpty()
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (clean.isBlank()) return EmbeddedLyrics()

        val body = clean.lines()
            .filterNot { metadataRegex.matches(it.trim()) }
            .joinToString("\n")
            .trim()
        if (body.isBlank()) return EmbeddedLyrics()

        val isSynced = timestampRegex.containsMatchIn(body)
        val plain = body.lines()
            .joinToString("\n") { line -> line.replace(timestampRegex, "").trim() }
            .trim()
        return EmbeddedLyrics(
            plain = plain,
            synced = if (isSynced) body else "",
            origin = if (isSynced) "Embedded File · Synced" else "Embedded File"
        )
    }

    fun looksSynced(raw: String?): Boolean =
        raw != null && timestampRegex.containsMatchIn(raw)
}

/**
 * Reads lyrics directly out of the audio file (and, as a fallback, from a sibling `.lrc` file)
 * so songs that already carry embedded lyrics show them without any network request.
 */
class EmbeddedLyricsReader(private val context: Context) {

    suspend fun read(track: TrackEntity): EmbeddedLyrics? = withContext(Dispatchers.IO) {
        readFromTags(track)?.takeIf { it.hasContent }
            ?: readSidecarLrc(track)?.takeIf { it.hasContent }
    }

    private fun readFromTags(track: TrackEntity): EmbeddedLyrics? {
        if (track.contentUri.isBlank()) return null
        val uri = runCatching { Uri.parse(track.contentUri) }.getOrNull() ?: return null
        // Streamed (http/https) tracks have no local file to read tags from.
        val scheme = uri.scheme.orEmpty().lowercase()
        if (scheme == "http" || scheme == "https") {
            return readSidecarLrc(track)
        }
        val ext = resolveExtension(track)

        val directFile = track.filePath
            .takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.canRead() && it.length() > 0L }

        val raw = runCatching {
            if (directFile != null) {
                AudioFileIO.read(directFile).tag?.getFirst(FieldKey.LYRICS)
            } else {
                val temp = File(context.cacheDir, "neo_lrc_probe_${track.id}_${System.nanoTime()}.$ext")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(temp).use { out -> input.copyTo(out) }
                    } ?: return@runCatching null
                    if (temp.length() <= 0L) return@runCatching null
                    AudioFileIO.read(temp).tag?.getFirst(FieldKey.LYRICS)
                } finally {
                    runCatching { temp.delete() }
                }
            }
        }.getOrNull()

        return if (raw.isNullOrBlank()) null else EmbeddedLyricsParser.parse(raw)
    }

    private fun readSidecarLrc(track: TrackEntity): EmbeddedLyrics? {
        val path = track.filePath.takeIf { it.isNotBlank() } ?: return null
        val audioFile = File(path)
        val parent = audioFile.parentFile ?: return null
        if (!parent.isDirectory || !parent.canRead()) return null
        val stem = audioFile.nameWithoutExtension
        val candidates = listOf(
            "$stem.lrc",
            "$stem.LRC",
            "$stem.lrc.txt",
            "$stem.txt"
        )
        for (name in candidates) {
            val candidate = File(parent, name)
            if (!candidate.isFile || candidate.length() <= 0L) continue
            val text = runCatching { candidate.readText() }.getOrNull().orEmpty()
            if (text.isNotBlank() && (text.contains("[") || text.length > 24)) {
                val parsed = EmbeddedLyricsParser.parse(text)
                if (parsed.hasContent) return parsed.copy(origin = "Sidecar .lrc")
            }
        }
        return null
    }

    private fun resolveExtension(track: TrackEntity): String {
        val fromName = track.currentFileName.substringAfterLast('.', "")
            .ifBlank { track.filePath.substringAfterLast('.', "") }
            .lowercase()
        if (fromName in setOf("mp3", "flac", "m4a", "mp4", "ogg", "opus", "wav", "aac")) return fromName
        return when {
            track.mimeType.contains("flac", ignoreCase = true) -> "flac"
            track.mimeType.contains("mp4", ignoreCase = true) ||
                track.mimeType.contains("m4a", ignoreCase = true) -> "m4a"
            track.mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            track.mimeType.contains("wav", ignoreCase = true) -> "wav"
            else -> "mp3"
        }
    }
}

/**
 * Database-facing wrapper: keeps the `lyrics` table in sync with the lyrics
 * embedded inside each audio file, so the Lyrics Studio can show them offline.
 */
class EmbeddedLyricsRepository(
    context: Context,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao
) {
    private val reader = EmbeddedLyricsReader(context)

    /** Reads embedded / sidecar lyrics without touching the database. */
    suspend fun readFromFile(track: TrackEntity): LyricsEntity? = withContext(Dispatchers.IO) {
        val embedded = reader.read(track) ?: return@withContext null
        LyricsEntity(
            trackId = track.id,
            plainLyrics = embedded.plain,
            syncedLrc = embedded.synced,
            source = embedded.origin
        )
    }

    /** Only hits the disk when the library has no lyrics for this song yet. */
    suspend fun hydrateIfMissing(track: TrackEntity, force: Boolean = false): LyricsEntity? =
        withContext(Dispatchers.IO) {
            if (!force) {
                val existing = lyricsDao.getLyricsForTrack(track.id)
                if (existing != null && (existing.plainLyrics.isNotBlank() || existing.syncedLrc.isNotBlank())) {
                    return@withContext existing
                }
            }
            val fromFile = readFromFile(track) ?: return@withContext null
            lyricsDao.upsertLyrics(fromFile)
            fromFile
        }

    /** Re-reads the file tags, e.g. after the user edited tags with another app. */
    suspend fun forceReload(trackId: Long): LyricsEntity? = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(trackId) ?: return@withContext null
        hydrateIfMissing(track, force = true)
    }
}
