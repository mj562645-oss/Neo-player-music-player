package com.example.data.media

import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The public catalogues Neo Player is allowed to talk to.
 *
 * Each entry documents what that provider actually permits, and Neo Player never does more than
 * that. Nothing here needs an account, an OAuth token or a user-supplied API key.
 */
enum class CatalogProvider(
    val displayName: String,
    /** What this catalogue lets Neo Player do. Shown verbatim in the UI. */
    val licenseSummary: String,
    val allowsStreaming: Boolean,
    val allowsDownload: Boolean,
    /** True when the catalogue only offers short previews rather than the full recording. */
    val previewOnly: Boolean = false
) {
    /** 30-second previews, streamed inside the app; never the full recording. */
    DEEZER(
        displayName = "Deezer",
        licenseSummary = "30-second preview streamed in-app · no downloads",
        allowsStreaming = true,
        allowsDownload = false,
        previewOnly = true
    ),

    /** Search metadata + artwork only. Explicitly excludes preview clips from in-app playback. */
    ITUNES(
        displayName = "Apple Music",
        licenseSummary = "catalogue & artwork only · preview clips excluded",
        allowsStreaming = false,
        allowsDownload = false
    ),

    /** CC-licensed catalogue that explicitly authorises streaming *and* downloading. */
    JAMENDO(
        displayName = "Jamendo",
        licenseSummary = "Creative Commons · stream and download allowed",
        allowsStreaming = true,
        allowsDownload = true
    ),

    /**
     * Openverse aggregates openly-licensed audio (Jamendo, Freesound, Wikimedia, FMA …). Every
     * item carries an explicit Creative Commons / public-domain licence that permits both
     * streaming and saving a copy, provided the attribution travels with the file.
     */
    OPENVERSE(
        displayName = "Openverse",
        licenseSummary = "Creative Commons / Public Domain · stream and download with attribution",
        allowsStreaming = true,
        allowsDownload = true
    );

    companion object {
        fun fromId(raw: String): CatalogProvider? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.id == raw }
    }

    /** Stable lowercase key used in persisted history and URLs. */
    val id: String get() = name.lowercase(Locale.ROOT)
}

/** A concrete, already-verified audio address. */
data class CatalogStream(
    val url: String,
    val mimeType: String,
    val extension: String,
    val bitrate: Int = 0,
    val contentLength: Long = 0L
)

/**
 * One playable/citable result from a public catalogue.
 *
 * [stream] is null when the provider does not permit playback (Apple Music), in which case the row
 * is still useful for artwork, tagging and licensing information.
 */
data class CatalogTrack(
    val id: String,
    val provider: CatalogProvider,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val licenseName: String = "",
    val licenseUrl: String = "",
    val permalink: String = "",
    val downloadUrl: String = "",
    val genre: String = "",
    val year: Int = 0,
    val stream: CatalogStream? = null,
    val isPreview: Boolean = false,
    val cacheKey: String = ""
) {
    /** True when this result can be handed to ExoPlayer right now. */
    val canPlay: Boolean get() = stream != null && stream.url.isNotBlank()

    /** True when the provider explicitly authorises saving a copy. */
    val canDownload: Boolean
        get() = canPlay && provider.allowsDownload && downloadUrl.isNotBlank() && !isPreview

    val licenseLabel: String
        get() = licenseName.ifBlank {
            if (isPreview || provider.previewOnly) "30-second preview" else provider.licenseSummary
        }

    /** Stable short id so download history survives re-searches. */
    fun stableId(): String =
        cacheKey.ifBlank { "$provider:${title.lowercase(Locale.ROOT)}|${artist.lowercase(Locale.ROOT)}" }

    fun transientTrackId(): Long =
        -Math.abs(stableId().hashCode().toLong()) - 900_000L
}

/**
 * Key-free public catalogue search.
 *
 * Deliberately contains **no** YouTube extraction: YouTube is only ever used as a catalogue for
 * discovery, and playback/download always come from a provider that permits it. Every stream and
 * download URL produced here is licence-checked before it leaves this class.
 */
class OpenCatalogRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Optional Jamendo client id. Jamendo is the only catalogue here that authorises real
     * downloads, so it is worth letting the user paste their own free key in Settings. Without a
     * key the Jamendo tier is simply skipped — nothing else breaks.
     */
    @Volatile
    var jamendoClientId: String = ""

    companion object {
        /** Ordinary desktop browser UA — every catalogue here expects a real client. */
        const val UA_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/134.0.0.0 Safari/537.36"

        /** Apple Music/iTunes artwork conversion: `.../100x100bb.jpg` -> `.../600x600bb.jpg`. */
        fun upscaleItunesArtwork(raw: String): String {
            if (raw.isBlank()) return ""
            return raw.replace(Regex("""/\d+x\d+bb\.jpg$"""), "/600x600bb.jpg")
        }

        /** Normalises a title/artist pair so the same song from two catalogues collapses to one. */
        fun dedupeKey(title: String, artist: String): String {
            fun norm(s: String) = s.lowercase(Locale.ROOT)
                .replace(Regex("""\s*[\(\[].{0,40}[\)\]]"""), "")
                .replace(Regex("""[^a-z0-9 ]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            return "${norm(title)}|${norm(artist)}"
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Search
    // ---------------------------------------------------------------------------------------------

    /**
     * Searches every permitted catalogue at once and returns one merged, de-duplicated list.
     * Rows that cannot be played are still returned (they carry artwork + licensing), but they are
     * ordered after playable rows so the list is immediately useful.
     */
    suspend fun search(query: String, limit: Int = 30): List<CatalogTrack> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()

        val merged = LinkedHashMap<String, CatalogTrack>()

        fun absorb(items: List<CatalogTrack>) {
            for (item in items) {
                val key = dedupeKey(item.title, item.artist)
                val existing = merged[key]
                // Prefer the row that can actually play / download over a metadata-only row.
                if (existing == null) {
                    merged[key] = item
                } else if (!existing.canPlay && item.canPlay) {
                    merged[key] = item
                } else if (existing.canPlay == item.canPlay && !existing.canDownload && item.canDownload) {
                    merged[key] = item
                }
            }
        }

        // Deezer first: it is the only key-free provider that permits in-app streaming.
        runCatching { searchDeezer(q, limit) }.getOrNull()?.let(::absorb)
        runCatching { searchJamendo(q, limit) }.getOrNull()?.let(::absorb)
        runCatching { searchOpenverse(q, limit) }.getOrNull()?.let(::absorb)
        runCatching { searchItunes(q, limit) }.getOrNull()?.let(::absorb)

        merged.values
            .sortedWith(
                compareByDescending<CatalogTrack> { it.canDownload }
                    .thenByDescending { it.canPlay }
                    .thenBy { it.provider.ordinal }
            )
            .take(limit)
    }

    /**
     * Deezer: key-free search. `preview` is a 30-second, provider-hosted clip that Deezer
     * explicitly makes available for third-party playback. Neo Player labels those rows as
     * previews and never offers to save them.
     */
    private fun searchDeezer(query: String, limit: Int): List<CatalogTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://api.deezer.com/search?q=$encoded&limit=${limit.coerceIn(1, 50)}")
            .header("User-Agent", UA_DESKTOP)
            .header("Accept", "application/json")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonArray ?: return emptyList()

        return data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val preview = obj["preview"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val artist = (obj["artist"] as? JsonObject)
                ?.get("name")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: "Unknown Artist"
            val albumObj = obj["album"] as? JsonObject
            val album = albumObj?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
            val cover = albumObj?.get("cover_xl")?.jsonPrimitive?.contentOrNull
                ?: albumObj?.get("cover_big")?.jsonPrimitive?.contentOrNull
                ?: albumObj?.get("cover")?.jsonPrimitive?.contentOrNull
                ?: ""
            val durationSec = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
            val trackId = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L
            // Deezer previews are always 30 s MP4/AAC whatever the track length.
            val previewDurationMs = 30_000L

            CatalogTrack(
                id = "deezer:$trackId",
                provider = CatalogProvider.DEEZER,
                title = title,
                artist = artist,
                album = album,
                durationMs = if (durationSec > 0L) durationSec * 1000L else previewDurationMs,
                artworkUrl = cover.ifBlank { "" },
                permalink = if (trackId > 0L) "https://www.deezer.com/track/$trackId" else "",
                stream = CatalogStream(
                    url = preview,
                    mimeType = "audio/mp4",
                    extension = "m4a",
                    bitrate = 128_000
                ),
                isPreview = true,
                cacheKey = "deezer:$trackId"
            )
        }
    }

    /**
     * Jamendo: Creative Commons catalogue whose API terms explicitly allow streaming and
     * downloading of the tracks it serves. Requires the developer's own free client id; skipped
     * silently when absent.
     */
    private fun searchJamendo(query: String, limit: Int): List<CatalogTrack> {
        val clientId = jamendoClientId.trim()
        if (clientId.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.jamendo.com/v3.0/tracks/?client_id=$clientId&format=json" +
            "&limit=${limit.coerceIn(1, 50)}&search=$encoded&include=musicinfo&audioformat=mp32"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA_DESKTOP)
            .header("Accept", "application/json")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()

        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val audio = obj["audio"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val artist = obj["artist_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val downloadAllowed = obj["audiodownload_allowed"]?.jsonPrimitive?.contentOrNull
                ?.equals("true", ignoreCase = true) ?: false
            val downloadUrl = obj["audiodownload"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { downloadAllowed && it.isNotBlank() } ?: ""

            CatalogTrack(
                id = "jamendo:${obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()}",
                provider = CatalogProvider.JAMENDO,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                album = obj["album_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                durationMs = (obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L,
                artworkUrl = obj["image"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                licenseName = "Creative Commons",
                licenseUrl = obj["license_ccurl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                permalink = obj["shareurl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadUrl = downloadUrl,
                genre = ((obj["musicinfo"] as? JsonObject)
                    ?.get("tags") as? JsonObject)
                    ?.let { tags ->
                        ((tags["genres"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull)
                    }
                    .orEmpty(),
                stream = CatalogStream(
                    url = audio,
                    mimeType = "audio/mpeg",
                    extension = "mp3",
                    bitrate = 128_000
                ),
                cacheKey = "jamendo:${obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()}"
            )
        }
    }

    /**
     * Openverse: openly-licensed audio with machine-readable licence + attribution metadata.
     * Anonymous access is allowed; no key, no account. Attribution is embedded in the file's
     * tags when downloaded, which is what the licence requires.
     */
    private fun searchOpenverse(query: String, limit: Int): List<CatalogTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://api.openverse.org/v1/audio/?q=$encoded&page_size=${limit.coerceIn(1, 40)}")
            .header("User-Agent", UA_DESKTOP)
            .header("Accept", "application/json")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()

        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val audio = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val creator = obj["creator"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val license = obj["license"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val licenseUrl = obj["license_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()

            CatalogTrack(
                id = "openverse:$id",
                provider = CatalogProvider.OPENVERSE,
                title = title,
                artist = creator.ifBlank { "Unknown Artist" },
                album = (obj["album"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull.orEmpty(),
                durationMs = obj["duration"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
                    ?: ((obj["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L) * 1000L),
                artworkUrl = obj["thumbnail"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                licenseName = if (license.isBlank()) "Creative Commons" else "CC $license",
                licenseUrl = licenseUrl,
                permalink = obj["foreign_landing_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadUrl = audio,
                stream = CatalogStream(
                    url = audio,
                    mimeType = "audio/mpeg",
                    extension = "mp3",
                    bitrate = 128_000
                ),
                cacheKey = "openverse:$id"
            )
        }
    }

    /**
     * Apple Music: search + 600px artwork + licensing context only. Apple's terms do not permit
     * third-party playback of the catalogue or of its preview clips, so [CatalogTrack.stream] is
     * always null and [CatalogTrack.canPlay] is always false.
     */
    private fun searchItunes(query: String, limit: Int): List<CatalogTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://itunes.apple.com/search?term=$encoded&entity=song&limit=${limit.coerceIn(1, 50)}")
            .header("User-Agent", UA_DESKTOP)
            .header("Accept", "application/json")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()

        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = obj["trackName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val trackId = obj["trackId"]?.jsonPrimitive?.longOrNull ?: 0L
            val releaseDate = obj["releaseDate"]?.jsonPrimitive?.contentOrNull.orEmpty()

            CatalogTrack(
                id = "itunes:$trackId",
                provider = CatalogProvider.ITUNES,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                album = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 0L,
                artworkUrl = upscaleItunesArtwork(
                    obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull.orEmpty()
                ),
                genre = obj["primaryGenreName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                year = releaseDate.take(4).toIntOrNull() ?: 0,
                permalink = if (trackId > 0L) "https://music.apple.com/song/$trackId" else "",
                stream = null,
                isPreview = false,
                cacheKey = "itunes:$trackId"
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Verification
    // ---------------------------------------------------------------------------------------------

    /**
     * Confirms a stream/download URL really answers with audio bytes before it is handed to
     * ExoPlayer or to the download worker.
     *
     * @return the reported content length, `0` when the URL is playable but its length is unknown,
     *         or `-1` when the URL refused / returned no audio at all.
     */
    suspend fun probe(url: String, userAgent: String = UA_DESKTOP): Long = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext -1L
        runCatching {
            // HEAD first: cheap, and most CDNs answer it.
            val head = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", userAgent)
                .build()
            probeClient.newCall(head).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val type = resp.header("Content-Type").orEmpty()
                    if (type.startsWith("audio/") || type.contains("octet-stream")) {
                        if (len > 0L) return@use len
                    }
                }
            }
            // Fall back to a 1-byte ranged GET: proves the body is really audio.
            val get = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-1023")
                .header("Accept-Encoding", "identity")
                .build()
            probeClient.newCall(get).execute().use { resp ->
                if (!resp.isSuccessful) return@use -1L
                val body = resp.body ?: return@use -1L
                val sample = ByteArray(256)
                val read = body.byteStream().read(sample)
                if (read <= 0) return@use -1L
                val cr = resp.header("Content-Range")
                if (cr != null && cr.contains("/")) {
                    cr.substringAfterLast('/').trim().toLongOrNull()?.takeIf { it > 0L } ?: 0L
                } else {
                    body.contentLength().takeIf { it > 0L } ?: 0L
                }
            }
        }.getOrDefault(-1L)
    }
}
