package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * A song found online, together with exactly what Neo Player is allowed to do with it.
 */
data class OnlineTrack(
    val id: String,
    val providerId: String,
    val providerName: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val licenseLabel: String = "",
    val licenseUrl: String = "",
    val permalink: String = "",
    val canPlay: Boolean = false,
    val canDownload: Boolean = false,
    val isPreview: Boolean = false,
    val streamUrl: String? = null,
    val streamMime: String = "audio/mpeg",
    val streamExtension: String = "mp3",
    val downloadUrl: String = "",
    val cacheKey: String = "",
    /** Human-readable badge, e.g. "Deezer · 30s preview". */
    val sourceLabel: String = "",
    /** True when this row is metadata-only (no in-app playback permitted). */
    val isDiscoveryOnly: Boolean = false,
    /** Set when the row came from a pasted link rather than a text search. */
    val fromLink: Boolean = false
) {
    val displaySource: String
        get() = sourceLabel.ifBlank {
            buildString {
                append(providerName)
                when {
                    isPreview -> append(" · 30s preview")
                    canDownload -> append(" · downloadable")
                    isDiscoveryOnly -> append(" · catalogue only")
                }
            }
        }

    fun transientTrackId(): Long =
        -Math.abs((cacheKey.ifBlank { "$providerId:$title" }).hashCode().toLong()) - 900_000L

    fun stableRequestKey(): String =
        DownloadManager.buildRequestKey(providerId, cacheKey.substringAfter(':', ""), title, artist)
}

/**
 * Discovery + playback over **licensed** catalogues only.
 *
 * There is deliberately no YouTube (or other) stream extraction in here:
 *  - search, artwork, artist portraits, discography and lyrics matching all come from Deezer,
 *  - playable audio is Deezer's own permitted 30-second preview — Deezer never authorises saving
 *    a copy, so this repository never offers a download,
 *  - downloads are only ever of the user's own files,
 *  - a pasted YouTube/streaming link is used for *metadata only* (public oEmbed), then resolved
 *    to a licensed catalogue entry.
 */
class OnlineMusicRepository(
    private val catalog: OpenCatalogRepository,
    private val downloads: DownloadManager,
    private val trackDao: TrackDao
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Cache of verified stream URLs so re-tapping a result does not re-probe. */
    private val verifiedStreams = object : LinkedHashMap<String, CatalogStream>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CatalogStream>?) = size > 16
    }

    // ---------------------------------------------------------------------------------------------
    // Discovery
    // ---------------------------------------------------------------------------------------------

    /**
     * Searches every licensed catalogue. Supports plain text and pasted links; a link is resolved
     * to its song title/artist through public metadata endpoints (never its audio).
     */
    suspend fun search(rawQuery: String, limit: Int = 30): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isBlank()) return@withContext emptyList()

        val linkInfo = runCatching { resolveLinkMetadata(query) }.getOrNull()
        val searchTerm = linkInfo?.let { "${it.artist} ${it.title}".trim() } ?: query
        if (searchTerm.isBlank()) return@withContext emptyList()

        val results = runCatching { catalog.search(searchTerm, limit) }.getOrDefault(emptyList())
        val mapped = results.map { it.toOnlineTrack(fromLink = linkInfo != null) }

        if (linkInfo != null && mapped.isEmpty()) {
            // Nothing licensed for this exact song: still show the metadata so the user can
            // search manually or open the official page, without pretending we can play it.
            return@withContext listOf(
                OnlineTrack(
                    id = "link:${linkInfo.title.hashCode()}",
                    providerId = "link",
                    providerName = "Pasted link",
                    title = linkInfo.title,
                    artist = linkInfo.artist,
                    artworkUrl = linkInfo.artworkUrl,
                    licenseLabel = "Metadata only",
                    canPlay = false,
                    canDownload = false,
                    isDiscoveryOnly = true,
                    sourceLabel = "No licensed copy found · metadata only",
                    fromLink = true
                )
            )
        }
        mapped
    }

    /** `(title, artist, thumbnail)` extracted from a pasted link via public metadata APIs. */
    private data class LinkMetadata(val title: String, val artist: String, val artworkUrl: String)

    private fun resolveLinkMetadata(raw: String): LinkMetadata? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("http", ignoreCase = true)) return null

        // YouTube / YouTube Music: the oEmbed metadata endpoint is public and documented, and
        // returns title/author/thumbnail only — no media.
        if (Regex("""(?:youtu\.be/|youtube\.com/|music\.youtube\.com/)""", RegexOption.IGNORE_CASE)
                .containsMatchIn(trimmed)
        ) {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val req = Request.Builder()
                .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                .header("User-Agent", OpenCatalogRepository.UA_DESKTOP)
                .build()
            return runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val author = root["author_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val thumb = root["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (title.isBlank()) {
                        null
                    } else {
                        val (artist, cleanSongTitle) = splitLinkTitle(title, author)
                        LinkMetadata(cleanSongTitle, artist, thumb)
                    }
                }
            }.getOrNull()
        }

        // Deezer share links: /track/<id> or /album/<id>/track/<id>
        val deezerId = Regex("""deezer\.com/(?:[a-z]{2}/)?track/(\d+)""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)
        if (deezerId != null) {
            return runCatching {
                val req = Request.Builder()
                    .url("https://api.deezer.com/track/$deezerId")
                    .header("User-Agent", OpenCatalogRepository.UA_DESKTOP)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val artist = (root["artist"] as? kotlinx.serialization.json.JsonObject)
                        ?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val cover = (root["album"] as? kotlinx.serialization.json.JsonObject)
                        ?.get("cover_xl")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (title.isBlank()) {
                        null
                    } else {
                        val (artistName, cleanSongTitle) = splitLinkTitle(title, artist)
                        LinkMetadata(cleanSongTitle, artistName, cover)
                    }
                }
            }.getOrNull()
        }
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // Playback
    // ---------------------------------------------------------------------------------------------

    /**
     * Turns a search result into a playable [TrackEntity] for ExoPlayer, or null with a reason the
     * caller can show. Never fabricates an audio address.
     */
    suspend fun resolvePlayableTrack(item: OnlineTrack): TrackEntity? = withContext(Dispatchers.IO) {
        // 1. A local copy always wins — it is the best quality and costs nothing.
        localCopyOf(item.title, item.artist)?.let { return@withContext it }
        // 2. Only providers that permit playback are allowed to produce a stream.
        if (!item.canPlay || item.streamUrl.isNullOrBlank()) return@withContext null

        val cached = synchronized(verifiedStreams) { verifiedStreams[item.stableRequestKey()] }
        val stream = cached ?: run {
            val length = catalog.probe(item.streamUrl)
            if (length < 0L) return@withContext null
            val candidate = CatalogStream(
                url = item.streamUrl,
                mimeType = item.streamMime,
                extension = item.streamExtension,
                contentLength = length.coerceAtLeast(0L)
            )
            synchronized(verifiedStreams) { verifiedStreams[item.stableRequestKey()] = candidate }
            candidate
        }

        TrackEntity(
            id = item.transientTrackId(),
            title = item.title,
            artist = item.artist,
            album = item.album.ifBlank { item.providerName },
            durationMs = item.durationMs,
            contentUri = stream.url,
            artworkUri = item.artworkUrl.takeIf { it.isNotBlank() },
            mimeType = stream.mimeType
        )
    }

    /** Resolves a song by metadata (used by discography playback). */
    suspend fun resolveStreamableTrackForSong(
        title: String,
        artist: String,
        album: String,
        artworkUri: String?,
        durationMs: Long = 0L
    ): TrackEntity? = withContext(Dispatchers.IO) {
        localCopyOf(title, artist)?.let { return@withContext it }
        val query = "$artist $title".trim()
        val hits = runCatching { search(query, limit = 14) }.getOrDefault(emptyList())
        val best = hits.firstOrNull { it.canPlay } ?: return@withContext null
        resolvePlayableTrack(
            best.copy(
                title = title.ifBlank { best.title },
                artist = artist.ifBlank { best.artist },
                album = album.ifBlank { best.album },
                artworkUrl = artworkUri ?: best.artworkUrl,
                durationMs = durationMs.takeIf { it > 0L } ?: best.durationMs
            )
        )
    }

    private suspend fun localCopyOf(title: String, artist: String): TrackEntity? = runCatching {
        trackDao.getAllTracksOnce().firstOrNull { row ->
            row.title.equals(title, ignoreCase = true) &&
                row.artist.equals(artist, ignoreCase = true) &&
                row.contentUri.isNotBlank() &&
                !row.contentUri.startsWith("http")
        }
    }.getOrNull()

    // ---------------------------------------------------------------------------------------------
    // Downloads
    // ---------------------------------------------------------------------------------------------

    /**
     * Hands a result to the [DownloadManager]. Refused (with an explanation) whenever the provider
     * does not authorise saving a copy.
     */
    suspend fun queueDownload(item: OnlineTrack): DownloadEntry = withContext(Dispatchers.IO) {
        if (!item.canDownload || item.downloadUrl.isBlank()) {
            return@withContext DownloadEntry(
                id = -1L,
                requestKey = item.stableRequestKey(),
                title = item.title,
                artist = item.artist,
                album = item.album,
                providerId = item.providerId,
                providerName = item.providerName,
                licenseLabel = item.licenseLabel,
                status = DownloadStatus.FAILED,
                statusMessage = "Not permitted",
                errorMessage = if (item.isPreview) {
                    "${item.providerName} only provides a 30-second preview, which cannot be saved. " +
                        "Neo Player only downloads audio whose licence allows it."
                } else {
                    "${item.providerName} does not authorise downloads (${item.licenseLabel})."
                }
            )
        }

        val provider = CatalogProvider.fromId(item.providerId)
        val length = catalog.probe(item.downloadUrl).coerceAtLeast(0L)
        downloads.enqueue(
            DownloadSource(
                requestKey = item.stableRequestKey(),
                title = item.title,
                artist = item.artist,
                album = item.album,
                provider = provider,
                providerNameOverride = item.providerName,
                licenseLabel = item.licenseLabel,
                licenseUrl = item.licenseUrl,
                permalink = item.permalink,
                refreshToken = item.cacheKey.takeIf { it.startsWith("saavn:") }.orEmpty(),
                artworkUrl = item.artworkUrl,
                audioUrl = item.downloadUrl,
                mimeType = item.streamMime,
                extension = item.streamExtension,
                totalBytes = length,
                durationMs = item.durationMs
            )
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private fun CatalogTrack.toOnlineTrack(fromLink: Boolean): OnlineTrack = OnlineTrack(
        id = id,
        providerId = provider.id,
        providerName = provider.displayName,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        licenseLabel = licenseLabel,
        licenseUrl = licenseUrl,
        permalink = permalink,
        canPlay = provider.allowsStreaming && canPlay,
        canDownload = canDownload,
        isPreview = isPreview,
        streamUrl = stream?.url,
        streamMime = stream?.mimeType ?: "audio/mpeg",
        streamExtension = stream?.extension ?: "mp3",
        downloadUrl = downloadUrl.ifBlank { stream?.url.orEmpty() },
        cacheKey = cacheKey,
        sourceLabel = buildString {
            append(provider.displayName)
            append(" · ")
            append(
                when {
                    isPreview -> "30s preview"
                    provider.allowsDownload -> "Creative Commons"
                    else -> "catalogue only"
                }
            )
        },
        isDiscoveryOnly = !provider.allowsStreaming,
        fromLink = fromLink
    )

    companion object {
        /**
         * The canonical Deezer page for this row, or "" when the row is not a Deezer track.
         *
         * This is the honest answer to "I want the whole song": Deezer only lets a third-party app
         * stream its 30-second preview, so the app hands the listener to Deezer itself for the
         * full, licensed track instead of ripping the audio out of Deezer's CDN.
         */
        fun deezerPageUrl(item: OnlineTrack): String {
            if (!item.providerId.equals("deezer", ignoreCase = true)) return ""
            item.permalink.takeIf { it.startsWith("https://") }?.let { return it }
            val trackId = item.cacheKey.substringAfter(':', "").toLongOrNull() ?: return ""
            return "https://www.deezer.com/track/$trackId"
        }

        /** "Artist - Title (Official Video)" -> "Title". */
        fun cleanTitle(raw: String): String = raw
            .replace(Regex("""\s*[\(\[](?:official|lyrics?|audio|video|hd|4k|visuali[sz]er).*?[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\|\s*.*$"""), "")
            .trim()

        /**
         * Link titles commonly read "Artist - Title". Splits them so the catalogue query becomes
         * "artist title" instead of "artist artist title".
         */
        fun splitLinkTitle(raw: String, channelArtist: String): Pair<String, String> {
            val cleaned = cleanTitle(raw)
            val dash = cleaned.indexOf(" - ")
            if (dash >= 1 && dash <= cleaned.length - 4) {
                val artistPart = cleaned.substring(0, dash).trim()
                val titlePart = cleaned.substring(dash + 3).trim()
                if (artistPart.isNotBlank() && titlePart.isNotBlank()) {
                    return artistPart to titlePart
                }
            }
            // Clean the fallback too, so callers can pass a raw channel name ("… - Topic", "…VEVO").
            return cleanArtist(channelArtist) to cleaned
        }

        /** "Artist - Topic" / "ArtistVEVO" -> "Artist". */
        fun cleanArtist(raw: String): String = raw
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "Unknown Artist" }

        /** Formats a duration for compact UI labels. */
        fun formatDuration(ms: Long): String {
            if (ms <= 0L) return ""
            val totalSeconds = ms / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}
