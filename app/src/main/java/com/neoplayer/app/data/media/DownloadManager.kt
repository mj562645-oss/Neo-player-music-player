package com.neoplayer.app.data.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.neoplayer.app.data.local.DownloadDao
import com.neoplayer.app.data.local.DownloadRecordEntity
import com.neoplayer.app.data.local.LyricsDao
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory

/** Lifecycle of a single download. Persisted verbatim in `DownloadRecordEntity.status`. */
enum class DownloadStatus {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED;

    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
    val isActive: Boolean get() = this == QUEUED || this == RUNNING || this == PAUSED

    companion object {
        fun from(raw: String): DownloadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUEUED
    }
}

/**
 * Immutable view of one download, rendered directly by the Download Manager UI.
 */
data class DownloadEntry(
    val id: Long,
    val requestKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val licenseLabel: String = "",
    val licenseUrl: String = "",
    val permalink: String = "",
    val artworkUrl: String = "",
    val audioUrl: String = "",
    /** `saavn:<songId>` when the address is a JioSaavn catalogue token, blank otherwise. */
    val refreshToken: String = "",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Int = 0,
    val statusMessage: String = "Queued",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val fileExtension: String = "",
    val savedFileName: String = "",
    val collectionLabel: String = "Music/NeoPlayer",
    val trackId: Long = 0L,
    val isDuplicate: Boolean = false,
    val errorMessage: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val completedAt: Long = 0L
) {
    /** Human readable "4.8 MB of 7.1 MB" badge. */
    val sizeLabel: String
        get() = when {
            totalBytes > 0L && bytesDownloaded > 0L ->
                "${DownloadManager.humanBytes(bytesDownloaded)} of ${DownloadManager.humanBytes(totalBytes)}"
            totalBytes > 0L -> DownloadManager.humanBytes(totalBytes)
            bytesDownloaded > 0L -> DownloadManager.humanBytes(bytesDownloaded)
            else -> ""
        }

    val formatLabel: String
        get() = fileExtension.uppercase(Locale.ROOT).ifBlank { "AUDIO" }
}

/**
 * A source the download manager is allowed to fetch. Pause/resume only works for [resumable]
 * sources (those that honour `Range` requests), so the manager re-downloads from scratch when a
 * provider cannot resume.
 */
data class DownloadSource(
    val requestKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val provider: CatalogProvider? = null,
    val providerNameOverride: String = "",
    val licenseLabel: String = "",
    val licenseUrl: String = "",
    val permalink: String = "",
    /** See [DownloadEntry.refreshToken]. */
    val refreshToken: String = "",
    val artworkUrl: String = "",
    val audioUrl: String,
    val mimeType: String = "audio/mpeg",
    val extension: String = "mp3",
    val totalBytes: Long = 0L,
    val durationMs: Long = 0L,
    val year: Int = 0,
    val trackNumber: Int = 0,
    val resumable: Boolean = true,
    val userAgent: String = OpenCatalogRepository.UA_DESKTOP
) {
    val providerLabel: String
        get() = provider?.displayName?.takeIf { it.isNotBlank() } ?: providerNameOverride.ifBlank { "Neo" }
}

/**
 * The Download Manager.
 *
 * Responsibilities:
 *  - a bounded FIFO queue (no unbounded fan-out on mobile data),
 *  - pause / resume (real HTTP `Range` resume, not a restart),
 *  - cancel, retry, duplicate detection,
 *  - persisted history with size, format and storage location,
 *  - metadata + artwork + lyrics embedding, then hand-off to MediaStore,
 *  - **licence gating**: [enqueue] refuses any source whose provider does not authorise downloads.
 */
class DownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao,
    private val mediaStoreScanner: MediaStoreScanner,
    private val enrichmentRepository: EnrichmentRepository
) {
    companion object {
        private const val MAX_CONCURRENT = 1
        private const val CHUNK_BYTES = 256L * 1024L
        private const val MIN_VALID_AUDIO_BYTES = 24_000L
        private const val TMP_DIR_NAME = "neo_downloads"

        fun humanBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 0.95 -> String.format(Locale.US, "%.2f GB", gb)
                mb >= 0.95 -> String.format(Locale.US, "%.1f MB", mb)
                else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
            }
        }

        /**
         * Duplicate detection key. Two rows whose provider + provider track id match are the same
         * download; rows from different providers are only treated as duplicates when the app
         * already holds a local copy (checked separately in [isAlreadyInLibrary]).
         */
        fun buildRequestKey(providerId: String, catalogueId: String, title: String, artist: String): String {
            val pid = providerId.ifBlank { "neo" }.lowercase(Locale.ROOT)
            val cid = catalogueId.ifBlank {
                // Stable across catalogue churn: same song + artist always maps to the same key.
                OpenCatalogRepository.dedupeKey(title, artist)
            }
            return "$pid:$cid"
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val gate = Semaphore(MAX_CONCURRENT)

    /** Live state, rendered straight into the Download Manager sheet. */
    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    /** Kept so the UI can show "3 active · 2.1 MB/s" style summaries without extra queries. */
    val activeCount: Int get() = _entries.value.count { it.status.isActive }

    private val jobs = ConcurrentHashMap<Long, Job>()
    private val paused = ConcurrentHashMap.newKeySet<Long>()
    private val cancelled = ConcurrentHashMap.newKeySet<Long>()

    init {
        runCatching { TagOptionSingleton.getInstance().isAndroid = true }
        scope.launch { observeHistory() }
        scope.launch { resumePendingOnStartup() }
    }

    // ---------------------------------------------------------------------------------------------
    // History / state
    // ---------------------------------------------------------------------------------------------

    private suspend fun observeHistory() {
        downloadDao.observeRecords().collect { records ->
            _entries.value = records.map { it.toEntry() }
        }
    }

    private suspend fun resumePendingOnStartup() {
        // Anything left QUEUED/RUNNING by a previous process is re-queued; RUNNING rows were
        // interrupted by process death and are safe to restart from zero or resume from a Range.
        val pending = runCatching { downloadDao.getPendingRecords() }.getOrDefault(emptyList())
        for (record in pending) {
            if (record.status == DownloadStatus.RUNNING.name) {
                downloadDao.updateProgress(
                    record.id, DownloadStatus.QUEUED.name, record.progressPercent,
                    "Resuming after restart...", System.currentTimeMillis()
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------------------------------

    /** True when this exact catalogue item has already been downloaded (or is in progress). */
    suspend fun existingRecord(requestKey: String): DownloadEntry? = withContext(Dispatchers.IO) {
        runCatching { downloadDao.getByRequestKey(requestKey)?.toEntry() }.getOrNull()
    }

    /**
     * Queues a download. Refuses anything the provider does not authorise, and returns the
     * existing row when the same item is already queued/finished (duplicate detection).
     */
    suspend fun enqueue(source: DownloadSource): DownloadEntry = withContext(Dispatchers.IO) {
        val provider = source.provider
        if (provider != null && !provider.allowsDownload) {
            return@withContext DownloadEntry(
                id = -1L,
                requestKey = source.requestKey,
                title = source.title,
                artist = source.artist,
                album = source.album,
                providerId = provider.id,
                providerName = provider.displayName,
                licenseLabel = provider.licenseSummary,
                status = DownloadStatus.FAILED,
                statusMessage = "Not permitted",
                errorMessage = "${provider.displayName} does not authorise downloads. " +
                    "Neo Player can only save audio from providers that permit it."
            )
        }
        if (source.audioUrl.isBlank()) {
            return@withContext DownloadEntry(
                id = -1L,
                requestKey = source.requestKey,
                title = source.title,
                artist = source.artist,
                album = source.album,
                status = DownloadStatus.FAILED,
                statusMessage = "No audio address",
                errorMessage = "This result has no downloadable audio address."
            )
        }

        val existing = downloadDao.getByRequestKey(source.requestKey)
        if (existing != null && existing.status != DownloadStatus.FAILED.name &&
            existing.status != DownloadStatus.CANCELLED.name
        ) {
            // Duplicate: hand back the row we already have.
            if (!existing.isDuplicate) {
                downloadDao.upsert(existing.copy(isDuplicate = true, updatedAt = System.currentTimeMillis()))
            }
            return@withContext existing.copy(isDuplicate = true).toEntry()
        }

        val now = System.currentTimeMillis()
        val record = DownloadRecordEntity(
            id = existing?.id ?: 0L,
            requestKey = source.requestKey,
            title = source.title,
            artist = source.artist,
            album = source.album,
            providerId = provider?.id ?: "",
            providerName = source.providerLabel,
            licenseLabel = source.licenseLabel.ifBlank { provider?.licenseSummary.orEmpty() },
            licenseUrl = source.licenseUrl,
            permalink = source.permalink,
            artworkUrl = source.artworkUrl,
            audioUrl = source.audioUrl,
            refreshToken = source.refreshToken,
            status = DownloadStatus.QUEUED.name,
            progressPercent = 0,
            statusMessage = "Queued",
            totalBytes = source.totalBytes,
            fileExtension = source.extension,
            mimeType = source.mimeType,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        val id = downloadDao.upsert(record)
        cancelled.remove(id)
        paused.remove(id)
        startWorker(id, source)
        runCatching { downloadDao.getById(id) }.getOrNull()?.toEntry()
            ?: DownloadEntry(id = id, requestKey = source.requestKey, title = source.title, artist = source.artist)
    }

    /** Pauses a running download. Partial bytes are kept on disk for a real resume. */
    suspend fun pause(id: Long) = withContext(Dispatchers.IO) {
        val record = downloadDao.getById(id) ?: return@withContext
        if (DownloadStatus.from(record.status).isTerminal) return@withContext
        paused.add(id)
        jobs[id]?.cancel()
        jobs.remove(id)
        downloadDao.updateProgress(
            id, DownloadStatus.PAUSED.name, record.progressPercent,
            "Paused · ${humanBytes(record.bytesDownloaded)} downloaded", System.currentTimeMillis()
        )
    }

    /** Resumes a paused download, continuing from the byte it stopped at. */
    suspend fun resume(id: Long) = withContext(Dispatchers.IO) {
        val record = downloadDao.getById(id) ?: return@withContext
        if (record.status != DownloadStatus.PAUSED.name && record.status != DownloadStatus.FAILED.name) {
            return@withContext
        }
        val source = record.toSource() ?: return@withContext
        paused.remove(id)
        cancelled.remove(id)
        downloadDao.updateProgress(id, DownloadStatus.QUEUED.name, record.progressPercent, "Resuming...", System.currentTimeMillis())
        startWorker(id, source, resumeFrom = record.bytesDownloaded)
    }

    /** Cancels a download and removes its partial file. */
    suspend fun cancel(id: Long) = withContext(Dispatchers.IO) {
        cancelled.add(id)
        jobs[id]?.cancel()
        jobs.remove(id)
        val record = downloadDao.getById(id)
        if (record != null) {
            partialFileFor(record).delete()
            downloadDao.updateProgress(
                id, DownloadStatus.CANCELLED.name, record.progressPercent,
                "Cancelled", System.currentTimeMillis()
            )
        }
    }

    /** Re-queues a failed download from scratch. */
    suspend fun retry(id: Long) = withContext(Dispatchers.IO) {
        val record = downloadDao.getById(id) ?: return@withContext
        val source = record.toSource() ?: return@withContext
        partialFileFor(record).delete()
        cancelled.remove(id)
        paused.remove(id)
        downloadDao.updateProgress(id, DownloadStatus.QUEUED.name, 0, "Retrying...", System.currentTimeMillis())
        startWorker(id, source)
    }

    /** Removes a history row (and its file when the user asks for that). */
    suspend fun removeFromHistory(id: Long, deleteFile: Boolean = false) = withContext(Dispatchers.IO) {
        val record = downloadDao.getById(id) ?: return@withContext
        if (DownloadStatus.from(record.status).isActive) cancel(id)
        partialFileFor(record).delete()
        if (deleteFile && record.savedPath.isNotBlank()) {
            runCatching {
                val f = File(record.savedPath)
                if (f.isFile) f.delete()
                if (record.savedUri.isNotBlank()) {
                    context.contentResolver.delete(Uri.parse(record.savedUri), null, null)
                }
            }
        }
        downloadDao.deleteById(id)
    }

    suspend fun clearFinished() = withContext(Dispatchers.IO) {
        downloadDao.getRecordsOnce()
            .filter { DownloadStatus.from(it.status).isTerminal }
            .forEach { partialFileFor(it).delete() }
        downloadDao.clearFinished()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        downloadDao.getRecordsOnce().forEach { partialFileFor(it).delete() }
        downloadDao.clearAll()
    }

    /** Storage facts for the "storage information" panel. */
    suspend fun storageSummary(): StorageSummary = withContext(Dispatchers.IO) {
        val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val stat = runCatching { android.os.StatFs(musicDir.absolutePath) }.getOrNull()
        val free = stat?.let { it.availableBytes } ?: 0L
        val total = stat?.let { it.totalBytes } ?: 0L
        val completed = _entries.value.filter { it.status == DownloadStatus.COMPLETED }
        StorageSummary(
            usedByDownloads = completed.sumOf { it.totalBytes.coerceAtLeast(0L) },
            freeBytes = free,
            totalBytes = total,
            completedCount = completed.size
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Worker
    // ---------------------------------------------------------------------------------------------

    private fun startWorker(id: Long, source: DownloadSource, resumeFrom: Long = 0L) {
        if (jobs.containsKey(id)) return
        val job = scope.launch {
            gate.withPermit {
                if (cancelled.contains(id)) return@withPermit
                runDownload(id, source, resumeFrom)
            }
        }
        jobs[id] = job
        job.invokeOnCompletion { jobs.remove(id) }
    }

    private suspend fun runDownload(id: Long, source: DownloadSource, resumeFrom: Long) {
        val record = downloadDao.getById(id) ?: return
        val tmpFile = partialFileFor(record)
        var bytesOnDisk = if (tmpFile.isFile) tmpFile.length() else 0L
        if (resumeFrom > 0L && !source.resumable) {
            tmpFile.delete()
            bytesOnDisk = 0L
        }

        try {
            update(id, DownloadStatus.RUNNING, 0, "Connecting to ${source.providerLabel}...")

            val requestBuilder = Request.Builder()
                .url(source.audioUrl)
                .header("User-Agent", source.userAgent)
                .header("Accept", "audio/*,*/*;q=0.8")
                .header("Accept-Encoding", "identity")
            if (bytesOnDisk > 0L) {
                requestBuilder.header("Range", "bytes=$bytesOnDisk-")
            }

            val response = client.newCall(requestBuilder.build()).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    error("${source.providerLabel} refused the download (${describeHttpFailure(resp.code)})")
                }
                val body = resp.body ?: error("Empty response from ${source.providerLabel}")
                val contentLength = body.contentLength()
                val isRangeResponse = resp.code == 206
                if (bytesOnDisk > 0L && !isRangeResponse) {
                    // Server ignored Range: restart cleanly instead of corrupting the file.
                    bytesOnDisk = 0L
                    tmpFile.delete()
                }
                val discoveredTotal = when {
                    isRangeResponse -> {
                        val cr = resp.header("Content-Range")
                        val fromRange = cr?.substringAfterLast('/')?.trim()?.toLongOrNull()
                        fromRange?.takeIf { it > 0L } ?: (bytesOnDisk + contentLength).takeIf { contentLength > 0L }
                    }
                    else -> contentLength.takeIf { it > 0L }
                } ?: source.totalBytes.takeIf { it > 0L } ?: 0L

                if (discoveredTotal > 0L) {
                    downloadDao.getById(id)?.let { row ->
                        downloadDao.upsert(row.copy(totalBytes = discoveredTotal, updatedAt = System.currentTimeMillis()))
                    }
                }

                val writer = RandomAccessFile(tmpFile, "rw")
                try {
                    writer.seek(bytesOnDisk)
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    var lastBytes = bytesOnDisk

                    while (scope.isActive) {
                        if (paused.contains(id) || cancelled.contains(id)) break
                        val read = input.read(buffer)
                        if (read == -1) break
                        writer.write(buffer, 0, read)
                        bytesOnDisk += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 220L) {
                            lastEmit = now
                            val pct = if (discoveredTotal > 0L) {
                                ((bytesOnDisk * 100L) / discoveredTotal).toInt().coerceIn(0, 99)
                            } else {
                                min(95, (bytesOnDisk / 512_000L).toInt())
                            }
                            downloadDao.updateProgress(
                                id, DownloadStatus.RUNNING.name, pct,
                                "${humanBytes(bytesOnDisk)}" +
                                    if (discoveredTotal > 0L) " of ${humanBytes(discoveredTotal)}" else "",
                                now
                            )
                            downloadDao.getById(id)?.let { row ->
                                downloadDao.upsert(row.copy(bytesDownloaded = bytesOnDisk))
                            }
                            lastBytes = bytesOnDisk
                        }
                    }
                    downloadDao.getById(id)?.let { row ->
                        downloadDao.upsert(row.copy(bytesDownloaded = bytesOnDisk))
                    }
                    if (lastBytes == 0L && bytesOnDisk > 0L) {
                        downloadDao.updateProgress(id, DownloadStatus.RUNNING.name, 1, humanBytes(bytesOnDisk), System.currentTimeMillis())
                    }
                } finally {
                    runCatching { writer.close() }
                }
            }

            if (cancelled.contains(id)) {
                tmpFile.delete()
                return
            }
            if (paused.contains(id)) {
                downloadDao.getById(id)?.let { row ->
                    downloadDao.updateProgress(
                        id, DownloadStatus.PAUSED.name, row.progressPercent,
                        "Paused · ${humanBytes(bytesOnDisk)} downloaded", System.currentTimeMillis()
                    )
                }
                return
            }

            if (!tmpFile.isFile || tmpFile.length() < MIN_VALID_AUDIO_BYTES) {
                error(
                    "The downloaded audio was incomplete (${humanBytes(tmpFile.length())}). " +
                        "Try again on a stronger connection."
                )
            }

            // Some CDNs answer 200 with an HTML error page; validate the container sniff.
            if (!looksLikeAudio(tmpFile)) {
                error("${source.providerLabel} returned something that is not audio. Try another result.")
            }

            update(id, DownloadStatus.RUNNING, 96, "Embedding tags, artwork & lyrics...")
            val finished = finaliseFile(id, source, tmpFile)
            update(id, DownloadStatus.COMPLETED, 100, "Saved to ${finished.collectionLabel}/${finished.savedFileName}")
            downloadDao.getById(id)?.let { row ->
                downloadDao.upsert(
                    row.copy(
                        status = DownloadStatus.COMPLETED.name,
                        progressPercent = 100,
                        savedFileName = finished.savedFileName,
                        savedUri = finished.savedUri,
                        savedPath = finished.savedPath,
                        trackId = finished.trackId,
                        collectionLabel = finished.collectionLabel,
                        totalBytes = tmpFile.length(),
                        bytesDownloaded = tmpFile.length(),
                        completedAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis(),
                        statusMessage = "Saved to ${finished.collectionLabel}/${finished.savedFileName}"
                    )
                )
            }
        } catch (t: Throwable) {
            if (cancelled.contains(id)) {
                tmpFile.delete()
                return
            }
            if (paused.contains(id)) return
            val message = t.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            update(id, DownloadStatus.FAILED, 0, message)
            downloadDao.getById(id)?.let { row ->
                downloadDao.upsert(
                    row.copy(
                        status = DownloadStatus.FAILED.name,
                        errorMessage = message,
                        statusMessage = message,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun update(id: Long, status: DownloadStatus, percent: Int, message: String) {
        downloadDao.updateProgress(id, status.name, percent.coerceIn(0, 100), message, System.currentTimeMillis())
    }

    // ---------------------------------------------------------------------------------------------
    // Tagging + storage
    // ---------------------------------------------------------------------------------------------

    private data class Finalised(
        val savedFileName: String,
        val savedUri: String,
        val savedPath: String,
        val trackId: Long,
        val collectionLabel: String
    )

    /**
     * Embeds real tags (title/artist/album/genre/year + 600px cover + lyrics) and publishes the
     * file into `Music/NeoPlayer/`, then indexes it into the local Room library.
     */
    private suspend fun finaliseFile(
        id: Long,
        source: DownloadSource,
        tmpFile: File
    ): Finalised {
        val probeTrack = TrackEntity(
            title = source.title,
            artist = source.artist,
            album = source.album.ifBlank { "Single" },
            durationMs = source.durationMs,
            contentUri = Uri.fromFile(tmpFile).toString()
        )
        val candidate = runCatching {
            enrichmentRepository.searchTrackCandidates(probeTrack, "${source.artist} ${source.title}")
                .firstOrNull()
        }.getOrNull()

        val finalTitle = candidate?.title?.takeIf { it.isNotBlank() } ?: source.title
        val finalArtist = candidate?.artist?.takeIf { it.isNotBlank() } ?: source.artist
        val finalAlbum = source.album.takeIf { it.isNotBlank() }
            ?: candidate?.album?.takeIf { it.isNotBlank() }
            ?: "$finalArtist - Single"
        val finalGenre = candidate?.genre?.takeIf { it.isNotBlank() } ?: "Other"
        val finalYear = source.year.takeIf { it > 0 } ?: candidate?.year ?: 0
        val finalTrackNo = source.trackNumber.takeIf { it > 0 } ?: candidate?.trackNumber ?: 0

        val coverUrl = candidate?.artworkUrl?.takeIf { it.isNotBlank() }
            ?: source.artworkUrl.takeIf { it.isNotBlank() }
        val coverBytes = coverUrl?.let { url ->
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", source.userAgent)
                    .build()
                client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) r.body?.bytes() else null
                }
            }.getOrNull()
        }

        val lyrics = runCatching {
            enrichmentRepository.fetchLyricsByMetadata(
                trackId = 0L,
                title = finalTitle,
                artist = finalArtist,
                album = finalAlbum,
                persistToDb = false
            )
        }.getOrNull()
        val lyricsToEmbed = lyrics?.syncedLrc?.takeIf { it.isNotBlank() }
            ?: lyrics?.plainLyrics?.takeIf { it.isNotBlank() }

        // JAudioTagger handles mp3/flac/ogg/m4a containers.
        val taggable = source.extension.lowercase(Locale.ROOT) in setOf("mp3", "m4a", "mp4", "flac", "ogg", "opus")
        if (taggable) {
            runCatching {
                val audioFile = AudioFileIO.read(tmpFile)
                val tag = audioFile.tagOrCreateAndSetDefault
                tag.setField(FieldKey.TITLE, finalTitle)
                tag.setField(FieldKey.ARTIST, finalArtist)
                tag.setField(FieldKey.ALBUM, finalAlbum)
                tag.setField(FieldKey.ALBUM_ARTIST, finalArtist)
                tag.setField(FieldKey.GENRE, finalGenre)
                if (finalYear > 0) tag.setField(FieldKey.YEAR, finalYear.toString())
                if (finalTrackNo > 0) tag.setField(FieldKey.TRACK, finalTrackNo.toString())
                if (!lyricsToEmbed.isNullOrBlank()) {
                    runCatching { tag.deleteField(FieldKey.LYRICS) }
                    tag.setField(FieldKey.LYRICS, lyricsToEmbed)
                }
                if (coverBytes != null && coverBytes.isNotEmpty()) {
                    val artTmp = File(tmpFile.parentFile, "art_${id}.jpg")
                    artTmp.writeBytes(coverBytes)
                    runCatching {
                        val artwork = ArtworkFactory.createArtworkFromFile(artTmp)
                        runCatching { tag.deleteArtworkField() }
                        tag.setField(artwork)
                    }
                    artTmp.delete()
                }
                audioFile.commit()
            }
        }

        val desiredName = NeoSonicCurator.sanitizeAudioFileName(
            artist = finalArtist,
            title = finalTitle,
            extension = source.extension
        )
        val uniqueName = NeoFileDeduplicator.uniqueDisplayName(
            desired = desiredName,
            isTaken = { candidate2 ->
                NeoFileDeduplicator.mediaStoreHasDisplayName(context.contentResolver, candidate2)
            }
        )

        val (savedUri, savedPath, collection) = publishToMusic(
            src = tmpFile,
            displayName = uniqueName,
            mimeType = source.mimeType,
            extension = source.extension,
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            year = finalYear,
            trackNumber = finalTrackNo,
            durationMs = source.durationMs
        )

        // Persist the lyrics we embedded so the in-app lyrics view has them immediately.
        val inserted = runCatching {
            val mediaStoreId = runCatching { ContentUris.parseId(savedUri) }.getOrDefault(0L)
            val classify = NeoSonicCurator.classifyTrack(
                probeTrack.copy(title = finalTitle, artist = finalArtist, genre = finalGenre),
                lyrics = lyrics
            )
            val entity = TrackEntity(
                mediaStoreId = mediaStoreId,
                title = finalTitle,
                artist = finalArtist,
                album = finalAlbum,
                albumArtist = finalArtist,
                genre = finalGenre,
                year = finalYear,
                trackNumber = finalTrackNo,
                durationMs = source.durationMs.takeIf { it > 0L } ?: (candidate?.durationMs ?: 0L),
                contentUri = savedUri.toString(),
                filePath = savedPath,
                originalFileName = uniqueName,
                currentFileName = uniqueName,
                artworkUri = coverUrl,
                mimeType = source.mimeType,
                sizeBytes = tmpFile.length(),
                moodTag = classify.moodTag,
                situationTag = classify.situationTag
            )
            trackDao.insertTracks(listOf(entity))
            runCatching { mediaStoreScanner.rebuildAlbumsAndArtists() }
            val row = trackDao.getTrackByUri(savedUri.toString())
            if (row != null && lyrics != null) {
                lyricsDao.upsertLyrics(
                    LyricsEntity(
                        trackId = row.id,
                        plainLyrics = lyrics.plainLyrics,
                        syncedLrc = lyrics.syncedLrc,
                        source = lyrics.source.ifBlank { "LRCLIB" }
                    )
                )
            }
            row
        }.getOrNull()

        tmpFile.delete()

        return Finalised(
            savedFileName = uniqueName,
            savedUri = savedUri.toString(),
            savedPath = savedPath,
            trackId = inserted?.id ?: 0L,
            collectionLabel = collection
        )
    }

    /**
     * Publishes to `Music/NeoPlayer/` on Android 10+, falling back to `Download/NeoPlayer` for
     * containers MediaStore.Audio rejects (e.g. webm/opus on some OEMs), then to app storage.
     */
    private suspend fun publishToMusic(
        src: File,
        displayName: String,
        mimeType: String,
        extension: String,
        title: String,
        artist: String,
        album: String,
        year: Int,
        trackNumber: Int,
        durationMs: Long
    ): Triple<Uri, String, String> {
        val resolver = context.contentResolver
        val size = src.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val audioMime = when (extension.lowercase(Locale.ROOT)) {
                "m4a", "mp4" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                else -> null
            }
            if (audioMime != null) {
                val saved = runCatching {
                    val relative = "${Environment.DIRECTORY_MUSIC}/NeoPlayer"
                    runCatching {
                        resolver.delete(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                            arrayOf(displayName)
                        )
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Audio.Media.MIME_TYPE, audioMime)
                        put(MediaStore.Audio.Media.TITLE, title)
                        put(MediaStore.Audio.Media.ARTIST, artist)
                        put(MediaStore.Audio.Media.ALBUM, album)
                        if (year > 0) put(MediaStore.Audio.Media.YEAR, year)
                        if (trackNumber > 0) put(MediaStore.Audio.Media.TRACK, trackNumber)
                        if (durationMs > 0L) put(MediaStore.Audio.Media.DURATION, durationMs)
                        if (size > 0L) put(MediaStore.Audio.Media.SIZE, size)
                        put(MediaStore.Audio.Media.IS_MUSIC, 1)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, relative)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values)
                        ?: error("MediaStore.Audio insert returned null")
                    resolver.openOutputStream(itemUri)?.use { out ->
                        src.inputStream().use { it.copyTo(out) }
                    } ?: error("MediaStore.Audio openOutputStream returned null")
                    resolver.update(
                        itemUri,
                        ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                    Triple(itemUri, "/storage/emulated/0/$relative/$displayName", "Music/NeoPlayer")
                }.getOrNull()
                if (saved != null) return saved
            }

            val savedDownloads = runCatching {
                val relative = "${Environment.DIRECTORY_DOWNLOADS}/NeoPlayer"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relative)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: error("MediaStore.Downloads insert returned null")
                resolver.openOutputStream(itemUri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                } ?: error("MediaStore.Downloads openOutputStream returned null")
                resolver.update(
                    itemUri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null
                )
                Triple(itemUri, "/storage/emulated/0/$relative/$displayName", "Download/NeoPlayer")
            }.getOrNull()
            if (savedDownloads != null) return savedDownloads
        }

        val dir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NeoPlayer")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "NeoPlayer")
        }.apply { mkdirs() }

        val dest = File(dir, displayName)
        src.copyTo(dest, overwrite = true)
        val scanned = runCatching {
            suspendCancellableCoroutine<Uri?> { cont ->
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mimeType)) { _, uri ->
                    if (cont.isActive) cont.resume(uri)
                }
            }
        }.getOrNull()
        return Triple(scanned ?: Uri.fromFile(dest), dest.absolutePath, "Music/NeoPlayer")
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private fun partialFileFor(record: DownloadRecordEntity): File {
        val dir = File(context.cacheDir, TMP_DIR_NAME).apply { mkdirs() }
        val ext = record.fileExtension.ifBlank { "audio" }
        val safe = abs(record.requestKey.hashCode())
        return File(dir, "dl_${record.id}_$safe.$ext")
    }

    private fun DownloadRecordEntity.toEntry(): DownloadEntry = DownloadEntry(
        id = id,
        requestKey = requestKey,
        title = title,
        artist = artist,
        album = album,
        providerId = providerId,
        providerName = providerName,
        licenseLabel = licenseLabel,
        licenseUrl = licenseUrl,
        permalink = permalink,
        artworkUrl = artworkUrl,
        audioUrl = audioUrl,
        refreshToken = refreshToken,
        status = DownloadStatus.from(status),
        progressPercent = progressPercent,
        statusMessage = statusMessage,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        fileExtension = fileExtension,
        savedFileName = savedFileName,
        collectionLabel = collectionLabel,
        trackId = trackId,
        isDuplicate = isDuplicate,
        errorMessage = errorMessage,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )

    /**
     * Rebuilds a [DownloadSource] from persisted state. Pause/retry use the exact address that was
     * queued, so a resume continues from the byte it stopped at and never re-queries a catalogue.
     */
    private fun DownloadRecordEntity.toSource(): DownloadSource? {
        val provider = CatalogProvider.fromId(providerId)
        // The address we queued is the only one a resume should continue from. Everything else
        // (a blank address, an expired token) is a *failure* the user retries explicitly, so no
        // network call is made here.
        val url = audioUrl.takeIf { it.startsWith("http", true) } ?: return null
        return DownloadSource(
            requestKey = requestKey,
            title = title,
            artist = artist,
            album = album,
            provider = provider,
            providerNameOverride = providerName,
            licenseLabel = licenseLabel,
            licenseUrl = licenseUrl,
            permalink = permalink,
            refreshToken = refreshToken,
            artworkUrl = artworkUrl,
            audioUrl = url,
            mimeType = mimeType.ifBlank { "audio/mpeg" },
            extension = fileExtension.ifBlank { "mp3" },
            totalBytes = totalBytes,
            userAgent = OpenCatalogRepository.UA_DESKTOP
        )
    }

    /** Cheap container sniff so an HTML error page is never saved as a song. */
    private fun looksLikeAudio(file: File): Boolean = runCatching {
        val header = ByteArray(16)
        file.inputStream().use { it.read(header) }
        fun ascii(start: Int, len: Int) = String(header, start, len, Charsets.ISO_8859_1)
        val id3 = ascii(0, 3) == "ID3"
        val mp4 = ascii(4, 4) == "ftyp"
        val ogg = ascii(0, 4) == "OggS"
        val flac = ascii(0, 4) == "fLaC"
        val riff = ascii(0, 4) == "RIFF"
        val mp3Frame = (header[0].toInt() and 0xFF) == 0xFF && ((header[1].toInt() and 0xE0) == 0xE0)
        val ebml = (header[0].toInt() and 0xFF) == 0x1A && (header[1].toInt() and 0xFF) == 0x45
        id3 || mp4 || ogg || flac || riff || mp3Frame || ebml
    }.getOrDefault(true) // never block a download on a sniff failure

    private fun describeHttpFailure(code: Int): String = when {
        code == 401 || code == 403 -> "HTTP $code · access denied"
        code == 404 || code == 410 -> "HTTP $code · file moved or removed"
        code == 429 -> "HTTP $code · rate limited"
        code in 500..599 -> "HTTP $code · server error"
        else -> "HTTP $code"
    }
}

/** Storage panel data for the Download Manager. */
data class StorageSummary(
    val usedByDownloads: Long = 0L,
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val completedCount: Int = 0
) {
    val freeLabel: String get() = DownloadManager.humanBytes(freeBytes)
    val totalLabel: String get() = DownloadManager.humanBytes(totalBytes)
    val usedLabel: String get() = DownloadManager.humanBytes(usedByDownloads)
}

/** Raised when a provider is not licensed for the requested action, so the UI can explain why. */
class DownloadNotPermittedException(message: String) : Exception(message)
