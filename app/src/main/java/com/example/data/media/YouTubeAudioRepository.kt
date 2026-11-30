package com.example.data.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.LyricsDao
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory
import kotlin.coroutines.resume

data class YouTubeAudioItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String = "YouTube Audio",
    val durationMs: Long = 0L,
    val thumbnailUrl: String,
    val channelTitle: String = "",
    val viewCountLabel: String = "",
    val sourceLabel: String = "YouTube · No Sign-In"
) {
    fun transientTrackId(): Long = -(abs(videoId.hashCode().toLong()) + 10_000L)
}

data class ResolvedAudioStream(
    val videoId: String,
    val streamUrl: String,
    val mimeType: String,
    val extension: String,
    val bitrate: Int,
    val contentLength: Long,
    val durationMs: Long,
    val userAgent: String,
    val title: String = "",
    val author: String = "",
    val thumbnailUrl: String = ""
)

data class DownloadProgressItem(
    val key: String,
    val title: String,
    val artist: String,
    val progressPercent: Int,
    val isCompleted: Boolean = false,
    val isFailed: Boolean = false,
    val savedFileName: String = "",
    val statusMessage: String = "Queued..."
)

class YouTubeAudioRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao,
    private val mediaStoreScanner: MediaStoreScanner,
    private val enrichmentRepository: EnrichmentRepository
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    init {
        runCatching { TagOptionSingleton.getInstance().isAndroid = true }
    }

    companion object {
        private const val CHUNK_SIZE_BYTES = 9_437_184L // 9 MB bypasses googlevideo un-ranged throttle
        private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

        private const val UA_WEB =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        private const val UA_ANDROID_VR =
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val UA_IOS =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val UA_ANDROID_TESTSUITE =
            "com.google.android.youtube/1.9 (Linux; U; Android 11; US) gzip"

        private val PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.private.coffee",
            "https://pipedapi.tokhmi.xyz"
        )

        private val INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de"
        )

        fun extractYouTubeVideoId(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val patterns = listOf(
                Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?.*v=|shorts/|embed/|live/)|music\.youtube\.com/watch\?.*v=)([A-Za-z0-9_-]{11})"""),
                Regex("""^([A-Za-z0-9_-]{11})$""")
            )
            for (p in patterns) {
                val m = p.find(trimmed)
                if (m != null) return m.groupValues[1]
            }
            return null
        }

        fun cleanSongTitleAndArtist(rawTitle: String, fallbackChannel: String): Pair<String, String> {
            val cleanedChannel = fallbackChannel
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Unknown Artist" }

            val strippedTitle = rawTitle
                .replace(
                    Regex(
                        """\s*[\(\[](?:Official\s*(?:Music\s*)?(?:Video|Audio|Visualizer|Lyric\s*Video)|Lyrics?|Audio|HD|4K| HQ)[\)\]]""",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                )
                .trim()

            val dashIdx = strippedTitle.indexOf(" - ")
            return if (dashIdx in 2..(strippedTitle.length - 3)) {
                val parsedArtist = strippedTitle.substring(0, dashIdx).trim()
                val parsedTitle = strippedTitle.substring(dashIdx + 3).trim()
                parsedArtist.ifBlank { cleanedChannel } to parsedTitle.ifBlank { strippedTitle }
            } else {
                cleanedChannel to strippedTitle.ifBlank { rawTitle }
            }
        }
    }

    /**
     * Sign-in-free YouTube & YouTube Music search. Supports direct YouTube links OR text queries.
     */
    suspend fun searchYouTubeNoSignIn(query: String, limit: Int = 25): List<YouTubeAudioItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()

            // Direct YouTube URL or 11-char Video ID
            val directVideoId = extractYouTubeVideoId(trimmed)
            if (directVideoId != null) {
                val stream = resolveYouTubeAudioStream(directVideoId)
                if (stream != null) {
                    val (artist, cleanTitle) = cleanSongTitleAndArtist(
                        stream.title.ifBlank { "YouTube Track ($directVideoId)" },
                        stream.author
                    )
                    return@withContext listOf(
                        YouTubeAudioItem(
                            videoId = directVideoId,
                            title = cleanTitle,
                            artist = artist,
                            durationMs = stream.durationMs,
                            thumbnailUrl = stream.thumbnailUrl.ifBlank {
                                "https://i.ytimg.com/vi/$directVideoId/hqdefault.jpg"
                            },
                            channelTitle = stream.author,
                            sourceLabel = "Direct YouTube Link · No Sign-In"
                        )
                    )
                }
            }

            val results = LinkedHashMap<String, YouTubeAudioItem>()

            // 1. Direct YouTube Music InnerTube Search (WEB_REMIX — zero sign-in)
            runCatching {
                searchInnerTubeMusic(trimmed).forEach { item ->
                    if (results.size < limit) results.putIfAbsent(item.videoId, item)
                }
            }

            // 2. Direct YouTube Web InnerTube Search (WEB — catches leaks, live cuts, remixes, videos)
            if (results.size < limit) {
                runCatching {
                    searchInnerTubeWeb(trimmed).forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                }
            }

            // 3. Public Piped fallback if InnerTube returned nothing
            if (results.isEmpty()) {
                for (base in PIPED_INSTANCES) {
                    val piped = runCatching { searchPiped(base, trimmed) }.getOrDefault(emptyList())
                    piped.forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                    if (results.isNotEmpty()) break
                }
            }

            // 4. Public Invidious fallback
            if (results.isEmpty()) {
                for (base in INVIDIOUS_INSTANCES) {
                    val inv = runCatching { searchInvidious(base, trimmed) }.getOrDefault(emptyList())
                    inv.forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                    if (results.isNotEmpty()) break
                }
            }

            results.values.take(limit)
        }

    private fun searchInnerTubeMusic(query: String): List<YouTubeAudioItem> {
        val payload = buildJsonObject {
            put("query", query)
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20250317.01.00")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
        }.toString()

        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", UA_WEB)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }
        val root = json.parseToJsonElement(bodyStr)
        val out = mutableListOf<YouTubeAudioItem>()
        collectMusicRenderers(root, out)
        return out
    }

    private fun collectMusicRenderers(element: JsonElement, out: MutableList<YouTubeAudioItem>) {
        when (element) {
            is JsonObject -> {
                val mrlir = element["musicResponsiveListItemRenderer"] as? JsonObject
                if (mrlir != null) {
                    parseMusicResponsiveItem(mrlir)?.let { out.add(it) }
                }
                for ((_, v) in element) collectMusicRenderers(v, out)
            }
            is JsonArray -> element.forEach { collectMusicRenderers(it, out) }
            else -> Unit
        }
    }

    private fun parseMusicResponsiveItem(node: JsonObject): YouTubeAudioItem? {
        val videoId = findFirstStringByKey(node["playlistItemData"], "videoId")
            ?: findFirstStringByKey(node["overlay"], "videoId")
            ?: return null
        if (videoId.length != 11) return null

        val flexCols = node["flexColumns"] as? JsonArray ?: return null
        val colTexts = flexCols.mapNotNull { col ->
            val runs = col.jsonObject["musicResponsiveListItemFlexColumnRenderer"]
                ?.jsonObject?.get("text")?.jsonObject?.get("runs") as? JsonArray
            runs?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }?.trim()
        }

        val rawTitle = colTexts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
        val metaLine = colTexts.getOrNull(1).orEmpty()
        val parts = metaLine.split("•").map { it.trim() }.filter { it.isNotBlank() }
        val typeMarkers = setOf("Song", "Video", "Single", "EP", "Album")
        val contentParts = if (parts.firstOrNull() in typeMarkers) parts.drop(1) else parts
        val artist = contentParts.getOrNull(0)
            ?.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            ?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"
        val durationPart = contentParts.lastOrNull { it.matches(Regex("""\d+:\d{2}(?::\d{2})?""")) }
        val albumPart = contentParts.getOrNull(1)
            ?.takeIf { it != durationPart && !it.contains("views", ignoreCase = true) }
            ?: "YouTube Music"

        return YouTubeAudioItem(
            videoId = videoId,
            title = rawTitle,
            artist = artist,
            album = albumPart,
            durationMs = parseColonDurationMs(durationPart),
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            channelTitle = artist,
            sourceLabel = "YT Music · No Sign-In"
        )
    }

    private fun searchInnerTubeWeb(query: String): List<YouTubeAudioItem> {
        val payload = buildJsonObject {
            put("query", query)
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20250318.00.00")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
        }.toString()

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", UA_WEB)
            .header("Origin", "https://www.youtube.com")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }
        val root = json.parseToJsonElement(bodyStr)
        val out = mutableListOf<YouTubeAudioItem>()
        collectVideoRenderers(root, out)
        return out
    }

    private fun collectVideoRenderers(element: JsonElement, out: MutableList<YouTubeAudioItem>) {
        when (element) {
            is JsonObject -> {
                val vr = element["videoRenderer"] as? JsonObject
                if (vr != null) {
                    parseWebVideoRenderer(vr)?.let { out.add(it) }
                }
                for ((_, v) in element) collectVideoRenderers(v, out)
            }
            is JsonArray -> element.forEach { collectVideoRenderers(it, out) }
            else -> Unit
        }
    }

    private fun parseWebVideoRenderer(vr: JsonObject): YouTubeAudioItem? {
        val videoId = vr["videoId"]?.jsonPrimitive?.contentOrNull ?: return null
        if (videoId.length != 11) return null
        val rawTitle = extractRunsOrSimpleText(vr["title"]) ?: return null
        val channel = extractRunsOrSimpleText(vr["ownerText"])
            ?: extractRunsOrSimpleText(vr["longBylineText"]).orEmpty()
        val lengthStr = extractRunsOrSimpleText(vr["lengthText"])
        val viewText = extractRunsOrSimpleText(vr["shortViewCountText"]).orEmpty()
        val (artist, cleanTitle) = cleanSongTitleAndArtist(rawTitle, channel)

        return YouTubeAudioItem(
            videoId = videoId,
            title = cleanTitle,
            artist = artist,
            album = "YouTube Audio",
            durationMs = parseColonDurationMs(lengthStr),
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            channelTitle = channel,
            viewCountLabel = viewText,
            sourceLabel = "YouTube · No Sign-In"
        )
    }

    private fun searchPiped(baseUrl: String, query: String): List<YouTubeAudioItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("$baseUrl/search?q=$encoded&filter=videos")
            .header("User-Agent", UA_WEB)
            .build()
        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }
        val items = json.parseToJsonElement(bodyStr).jsonObject["items"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val urlPath = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val vid = extractYouTubeVideoId("https://youtube.com$urlPath") ?: return@mapNotNull null
            val rawTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val uploader = obj["uploaderName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val durationSec = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
            val (artist, cleanTitle) = cleanSongTitleAndArtist(rawTitle, uploader)
            YouTubeAudioItem(
                videoId = vid,
                title = cleanTitle,
                artist = artist,
                durationMs = durationSec.coerceAtLeast(0L) * 1000L,
                thumbnailUrl = obj["thumbnail"]?.jsonPrimitive?.contentOrNull
                    ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                channelTitle = uploader,
                sourceLabel = "YouTube · No Sign-In"
            )
        }
    }

    private fun searchInvidious(baseUrl: String, query: String): List<YouTubeAudioItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("$baseUrl/api/v1/search?q=$encoded&type=video")
            .header("User-Agent", UA_WEB)
            .build()
        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }
        val arr = json.parseToJsonElement(bodyStr) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val vid = obj["videoId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val rawTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val author = obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val lenSec = obj["lengthSeconds"]?.jsonPrimitive?.longOrNull ?: 0L
            val (artist, cleanTitle) = cleanSongTitleAndArtist(rawTitle, author)
            YouTubeAudioItem(
                videoId = vid,
                title = cleanTitle,
                artist = artist,
                durationMs = lenSec.coerceAtLeast(0L) * 1000L,
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                channelTitle = author,
                sourceLabel = "YouTube · No Sign-In"
            )
        }
    }

    /**
     * Resolves a direct, sign-in-free playable & downloadable audio stream for a YouTube videoId
     * using multi-client InnerTube (ANDROID_VR, IOS, ANDROID_TESTSUITE) + Piped/Invidious fallback.
     */
    suspend fun resolveYouTubeAudioStream(videoId: String): ResolvedAudioStream? =
        withContext(Dispatchers.IO) {
            // Tier 1A: ANDROID_VR InnerTube client (direct non-ciphered audio/mp4 & audio/webm)
            runCatching {
                fetchInnerTubePlayerStream(
                    videoId = videoId,
                    clientName = "ANDROID_VR",
                    clientVersion = "1.60.19",
                    userAgent = UA_ANDROID_VR,
                    clientIdHeader = "28",
                    extraClientFields = mapOf(
                        "deviceMake" to "Oculus",
                        "deviceModel" to "Quest 3",
                        "osName" to "Android",
                        "osVersion" to "12L",
                        "androidSdkVersion" to 32
                    )
                )
            }.getOrNull()?.let { return@withContext it }

            // Tier 1B: IOS InnerTube client
            runCatching {
                fetchInnerTubePlayerStream(
                    videoId = videoId,
                    clientName = "IOS",
                    clientVersion = "20.10.4",
                    userAgent = UA_IOS,
                    clientIdHeader = "5",
                    extraClientFields = mapOf(
                        "deviceMake" to "Apple",
                        "deviceModel" to "iPhone16,2",
                        "osName" to "iPhone",
                        "osVersion" to "18.3.2.22D82"
                    )
                )
            }.getOrNull()?.let { return@withContext it }

            // Tier 1C: ANDROID_TESTSUITE InnerTube client
            runCatching {
                fetchInnerTubePlayerStream(
                    videoId = videoId,
                    clientName = "ANDROID_TESTSUITE",
                    clientVersion = "1.9",
                    userAgent = UA_ANDROID_TESTSUITE,
                    clientIdHeader = "30",
                    extraClientFields = mapOf(
                        "osName" to "Android",
                        "osVersion" to "11",
                        "androidSdkVersion" to 30
                    )
                )
            }.getOrNull()?.let { return@withContext it }

            // Tier 2: Public Piped /streams/{videoId}
            for (base in PIPED_INSTANCES) {
                val piped = runCatching { fetchPipedStream(base, videoId) }.getOrNull()
                if (piped != null) return@withContext piped
            }

            // Tier 3: Public Invidious /api/v1/videos/{videoId}
            for (base in INVIDIOUS_INSTANCES) {
                val inv = runCatching { fetchInvidiousStream(base, videoId) }.getOrNull()
                if (inv != null) return@withContext inv
            }

            null
        }

    private fun fetchInnerTubePlayerStream(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        clientIdHeader: String,
        extraClientFields: Map<String, Any>
    ): ResolvedAudioStream? {
        val payload = buildJsonObject {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", clientName)
                    put("clientVersion", clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    extraClientFields.forEach { (k, v) ->
                        when (v) {
                            is Int -> put(k, v)
                            is String -> put(k, v)
                        }
                    }
                }
            }
        }.toString()

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", userAgent)
            .header("X-YouTube-Client-Name", clientIdHeader)
            .header("X-YouTube-Client-Version", clientVersion)
            .header("Origin", "https://www.youtube.com")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(bodyStr).jsonObject
        val playability = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (playability != null && playability != "OK") return null

        val videoDetails = root["videoDetails"]?.jsonObject
        val title = videoDetails?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = videoDetails?.get("author")?.jsonPrimitive?.contentOrNull.orEmpty()
        val lengthSeconds = videoDetails?.get("lengthSeconds")?.jsonPrimitive?.longOrNull ?: 0L

        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val adaptive = streamingData["adaptiveFormats"] as? JsonArray
        val regular = streamingData["formats"] as? JsonArray
        val allFormats = buildList {
            adaptive?.forEach { add(it.jsonObject) }
            regular?.forEach { add(it.jsonObject) }
        }

        val audioCandidates = allFormats.mapNotNull { fmt ->
            val url = fmt["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val mime = fmt["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val itag = fmt["itag"]?.jsonPrimitive?.intOrNull ?: 0
            val bitrate = fmt["averageBitrate"]?.jsonPrimitive?.intOrNull
                ?: fmt["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val contentLength = fmt["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L
            val approxDur = fmt["approxDurationMs"]?.jsonPrimitive?.longOrNull ?: (lengthSeconds * 1000L)
            val isMp4 = mime.startsWith("audio/mp4") || itag == 140 || itag == 141 || itag == 139
            Triple(
                isMp4,
                bitrate,
                ResolvedAudioStream(
                    videoId = videoId,
                    streamUrl = url,
                    mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                    extension = if (isMp4) "m4a" else "webm",
                    bitrate = bitrate,
                    contentLength = contentLength,
                    durationMs = approxDur,
                    userAgent = userAgent,
                    title = title,
                    author = author,
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            )
        }

        // Prefer audio/mp4 (.m4a) for full JAudioTagger cover+lyrics tag compatibility & universal Android MediaStore support
        return audioCandidates
            .sortedWith(compareByDescending<Triple<Boolean, Int, ResolvedAudioStream>> { it.first }.thenByDescending { it.second })
            .firstOrNull()
            ?.third
    }

    private fun fetchPipedStream(baseUrl: String, videoId: String): ResolvedAudioStream? {
        val req = Request.Builder()
            .url("$baseUrl/streams/$videoId")
            .header("User-Agent", UA_WEB)
            .build()
        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }
        val root = json.parseToJsonElement(bodyStr).jsonObject
        val title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val uploader = root["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val durationSec = root["duration"]?.jsonPrimitive?.longOrNull ?: 0L
        val audioStreams = root["audioStreams"] as? JsonArray ?: return null

        val parsed = audioStreams.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val format = obj["format"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val contentLength = obj["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L
            val isMp4 = mime.contains("mp4", true) || format.contains("M4A", true)
            Triple(
                isMp4,
                bitrate,
                ResolvedAudioStream(
                    videoId = videoId,
                    streamUrl = url,
                    mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                    extension = if (isMp4) "m4a" else "webm",
                    bitrate = bitrate,
                    contentLength = contentLength,
                    durationMs = durationSec * 1000L,
                    userAgent = UA_WEB,
                    title = title,
                    author = uploader,
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            )
        }
        return parsed
            .sortedWith(compareByDescending<Triple<Boolean, Int, ResolvedAudioStream>> { it.first }.thenByDescending { it.second })
            .firstOrNull()
            ?.third
    }

    private fun fetchInvidiousStream(baseUrl: String, videoId: String): ResolvedAudioStream? {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/$videoId")
            .header("User-Agent", UA_WEB)
            .build()
        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }
        val root = json.parseToJsonElement(bodyStr).jsonObject
        val title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = root["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val lenSec = root["lengthSeconds"]?.jsonPrimitive?.longOrNull ?: 0L
        val adaptive = root["adaptiveFormats"] as? JsonArray ?: return null

        val parsed = adaptive.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!type.startsWith("audio/")) return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val clen = obj["clen"]?.jsonPrimitive?.longOrNull ?: 0L
            val isMp4 = type.startsWith("audio/mp4")
            Triple(
                isMp4,
                bitrate,
                ResolvedAudioStream(
                    videoId = videoId,
                    streamUrl = url,
                    mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                    extension = if (isMp4) "m4a" else "webm",
                    bitrate = bitrate,
                    contentLength = clen,
                    durationMs = lenSec * 1000L,
                    userAgent = UA_WEB,
                    title = title,
                    author = author,
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            )
        }
        return parsed
            .sortedWith(compareByDescending<Triple<Boolean, Int, ResolvedAudioStream>> { it.first }.thenByDescending { it.second })
            .firstOrNull()
            ?.third
    }

    /**
     * Resolves a song query ("Artist - Title") on YouTube without sign-in and returns a playable
     * TrackEntity (or falls back to previewUrl if YouTube is unreachable on the current network).
     */
    suspend fun resolveStreamableTrackForSong(
        title: String,
        artist: String,
        album: String,
        artworkUri: String?,
        durationMs: Long = 0L,
        fallbackPreviewUrl: String? = null
    ): TrackEntity? = withContext(Dispatchers.IO) {
        val searchHits = searchYouTubeNoSignIn("$artist - $title audio", limit = 5)
        val bestHit = searchHits.firstOrNull()
        val stream = bestHit?.let { resolveYouTubeAudioStream(it.videoId) }

        val finalUrl = stream?.streamUrl ?: fallbackPreviewUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
        val transientId = bestHit?.transientTrackId() ?: -(abs("$artist|$title".hashCode().toLong()) + 50_000L)

        TrackEntity(
            id = transientId,
            title = title,
            artist = artist,
            album = album.ifBlank { "Online Release" },
            durationMs = stream?.durationMs?.takeIf { it > 0L } ?: durationMs,
            contentUri = finalUrl,
            artworkUri = artworkUri?.takeIf { it.isNotBlank() } ?: bestHit?.thumbnailUrl,
            mimeType = stream?.mimeType ?: "audio/mpeg"
        )
    }

    /**
     * Downloads a YouTube item (or resolved song) directly into public local storage
     * (`Music/NeoPlayer/Artist - Title.m4a`), embeds metadata + cover art + LRCLIB lyrics,
     * and indexes it into Neo's local Room library!
     */
    suspend fun downloadToLocalMusicFiles(
        videoIdOrNull: String?,
        title: String,
        artist: String,
        albumHint: String = "",
        artworkHintUrl: String? = null,
        trackNumberHint: Int = 0,
        yearHint: Int = 0,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): Result<TrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(3, "Resolving sign-in-free YouTube stream...")
            val resolvedVideoId = videoIdOrNull?.takeIf { it.isNotBlank() }
                ?: searchYouTubeNoSignIn("$artist - $title official audio", limit = 4)
                    .firstOrNull()?.videoId
                ?: error("Could not find a matching YouTube audio stream for $artist - $title")

            val stream = resolveYouTubeAudioStream(resolvedVideoId)
                ?: error("Unable to extract direct audio stream for video $resolvedVideoId")

            onProgress(10, "Downloading audio to device...")
            val tempDir = File(context.cacheDir, "yt_downloads").apply { mkdirs() }
            val tempAudio = File(tempDir, "dl_${resolvedVideoId}.${stream.extension}")
            downloadStreamChunked(stream, tempAudio) { pct ->
                val mapped = 10 + ((pct * 62) / 100)
                onProgress(mapped.coerceIn(10, 72), "Downloading audio ($pct%)...")
            }

            if (!tempAudio.exists() || tempAudio.length() < 4096L) {
                tempAudio.delete()
                error("Downloaded stream was empty or interrupted")
            }

            onProgress(76, "Fetching 600px artwork & embedded lyrics...")
            // Enrich metadata from iTunes / Deezer + LRCLIB so downloaded local file is studio-clean
            val probeTrack = TrackEntity(
                title = title,
                artist = artist,
                album = albumHint.ifBlank { "Single" },
                year = yearHint,
                trackNumber = trackNumberHint,
                durationMs = stream.durationMs,
                contentUri = Uri.fromFile(tempAudio).toString()
            )
            val bestCandidate = runCatching {
                enrichmentRepository.searchTrackCandidates(probeTrack, "$artist $title").firstOrNull()
            }.getOrNull()

            val finalTitle = bestCandidate?.title?.ifBlank { title } ?: title
            val finalArtist = bestCandidate?.artist?.ifBlank { artist } ?: artist
            val finalAlbum = albumHint.takeIf { it.isNotBlank() && it != "YouTube Audio" }
                ?: bestCandidate?.album?.ifBlank { "$finalArtist - Single" }
                ?: "$finalArtist - Single"
            val finalGenre = bestCandidate?.genre?.ifBlank { "Music" } ?: "Music"
            val finalYear = yearHint.takeIf { it > 0 } ?: bestCandidate?.year ?: 0
            val finalTrackNo = trackNumberHint.takeIf { it > 0 } ?: bestCandidate?.trackNumber ?: 0

            val coverUrl = artworkHintUrl?.takeIf { it.isNotBlank() }
                ?: bestCandidate?.artworkUrl?.takeIf { it.isNotBlank() }
                ?: stream.thumbnailUrl.takeIf { it.isNotBlank() }
            val coverBytes = coverUrl?.let { url ->
                runCatching {
                    val req = Request.Builder().url(url).header("User-Agent", UA_WEB).build()
                    httpClient.newCall(req).execute().use { r ->
                        if (r.isSuccessful) r.body?.bytes() else null
                    }
                }.getOrNull()
            }

            val fetchedLyrics = runCatching {
                enrichmentRepository.fetchLyricsByMetadata(
                    trackId = 0L,
                    title = finalTitle,
                    artist = finalArtist,
                    album = finalAlbum,
                    persistToDb = false
                )
            }.getOrNull()
            val lyricsToEmbed = fetchedLyrics?.syncedLrc?.takeIf { it.isNotBlank() }
                ?: fetchedLyrics?.plainLyrics?.takeIf { it.isNotBlank() }

            // Embed MP4 / M4A tags + Cover Art + Lyrics via JAudioTagger before publishing to MediaStore
            if (stream.extension == "m4a") {
                onProgress(84, "Embedding tags, cover art & lyrics...")
                runCatching {
                    val audioFile = AudioFileIO.read(tempAudio)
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
                        val artTemp = File(tempDir, "art_${resolvedVideoId}.jpg")
                        artTemp.writeBytes(coverBytes)
                        val artwork = ArtworkFactory.createArtworkFromFile(artTemp)
                        runCatching { tag.deleteArtworkField() }
                        tag.setField(artwork)
                        artTemp.delete()
                    }
                    audioFile.commit()
                }
            }

            onProgress(90, "Saving to local Music/NeoPlayer folder...")
            val cleanDisplayName = NeoSonicCurator.sanitizeAudioFileName(
                artist = finalArtist,
                title = finalTitle,
                extension = stream.extension
            )

            val savedUriAndPath = publishAudioFileToPublicMusicFolder(
                sourceTempFile = tempAudio,
                displayName = cleanDisplayName,
                mimeType = stream.mimeType,
                title = finalTitle,
                artist = finalArtist,
                album = finalAlbum,
                year = finalYear,
                trackNumber = finalTrackNo,
                durationMs = stream.durationMs
            )
            tempAudio.delete()

            // Save local cached high-res artwork file as guaranteed artwork fallback
            var localArtworkUri: String? = null
            if (coverBytes != null && coverBytes.isNotEmpty()) {
                val artDir = File(context.filesDir, "downloaded_covers").apply { mkdirs() }
                val artFile = File(artDir, "dl_cover_${resolvedVideoId}.jpg")
                artFile.writeBytes(coverBytes)
                localArtworkUri = Uri.fromFile(artFile).toString()
            }

            onProgress(96, "Adding to Neo local library...")
            mediaStoreScanner.scanDirectoriesAndMediaStore()

            val insertedTrack = trackDao.getTrackByUri(savedUriAndPath.first.toString())
                ?: trackDao.getAllTracksOnce().firstOrNull {
                    it.currentFileName.equals(cleanDisplayName, ignoreCase = true) ||
                        (it.title.equals(finalTitle, ignoreCase = true) &&
                            it.artist.equals(finalArtist, ignoreCase = true))
                }
                ?: run {
                    val mediaStoreId = runCatching { ContentUris.parseId(savedUriAndPath.first) }.getOrDefault(0L)
                    val classify = NeoSonicCurator.classifyTrack(
                        probeTrack.copy(title = finalTitle, artist = finalArtist, genre = finalGenre),
                        lyrics = fetchedLyrics
                    )
                    val manualEntity = TrackEntity(
                        mediaStoreId = mediaStoreId,
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        albumArtist = finalArtist,
                        genre = finalGenre,
                        year = finalYear,
                        trackNumber = finalTrackNo,
                        durationMs = stream.durationMs,
                        contentUri = savedUriAndPath.first.toString(),
                        filePath = savedUriAndPath.second,
                        originalFileName = cleanDisplayName,
                        currentFileName = cleanDisplayName,
                        artworkUri = localArtworkUri,
                        mimeType = stream.mimeType,
                        moodTag = classify.moodTag,
                        situationTag = classify.situationTag
                    )
                    trackDao.insertTracks(listOf(manualEntity))
                    mediaStoreScanner.rebuildAlbumsAndArtists()
                    trackDao.getTrackByUri(savedUriAndPath.first.toString()) ?: manualEntity
                }

            // Ensure artwork & lyrics are linked in Room DB
            val finalEntity = if (insertedTrack.artworkUri.isNullOrBlank() && localArtworkUri != null) {
                val withArt = insertedTrack.copy(artworkUri = localArtworkUri)
                trackDao.updateTrack(withArt)
                mediaStoreScanner.rebuildAlbumsAndArtists()
                withArt
            } else {
                insertedTrack
            }

            if (fetchedLyrics != null && finalEntity.id > 0L) {
                lyricsDao.upsertLyrics(
                    LyricsEntity(
                        trackId = finalEntity.id,
                        plainLyrics = fetchedLyrics.plainLyrics,
                        syncedLrc = fetchedLyrics.syncedLrc,
                        source = "Embedded + LRCLIB"
                    )
                )
            }

            onProgress(100, "Saved to Music/NeoPlayer/$cleanDisplayName")
            finalEntity
        }
    }

    private fun downloadStreamChunked(
        stream: ResolvedAudioStream,
        destFile: File,
        onPercent: (Int) -> Unit
    ) {
        val totalLen = stream.contentLength
        FileOutputStream(destFile).use { out ->
            if (totalLen > CHUNK_SIZE_BYTES && stream.streamUrl.contains("googlevideo.com")) {
                var downloaded = 0L
                while (downloaded < totalLen) {
                    val end = (downloaded + CHUNK_SIZE_BYTES - 1L).coerceAtMost(totalLen - 1L)
                    val sep = if (stream.streamUrl.contains("?")) "&" else "?"
                    val rangedUrl = "${stream.streamUrl}${sep}range=$downloaded-$end"
                    val req = Request.Builder()
                        .url(rangedUrl)
                        .header("User-Agent", stream.userAgent)
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Chunk HTTP ${resp.code}")
                        val body = resp.body ?: error("Empty chunk body")
                        body.byteStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                out.write(buf, 0, read)
                                downloaded += read
                                onPercent(((downloaded * 100L) / totalLen).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            } else {
                val req = Request.Builder()
                    .url(stream.streamUrl)
                    .header("User-Agent", stream.userAgent)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Download HTTP ${resp.code}")
                    val body = resp.body ?: error("Empty response body")
                    val expected = body.contentLength().takeIf { it > 0L } ?: totalLen
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        val buf = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            downloaded += read
                            if (expected > 0L) {
                                onPercent(((downloaded * 100L) / expected).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun publishAudioFileToPublicMusicFolder(
        sourceTempFile: File,
        displayName: String,
        mimeType: String,
        title: String,
        artist: String,
        album: String,
        year: Int,
        trackNumber: Int,
        durationMs: Long
    ): Pair<Uri, String> {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_MUSIC}/NeoPlayer"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, album)
                if (year > 0) put(MediaStore.Audio.Media.YEAR, year)
                if (trackNumber > 0) put(MediaStore.Audio.Media.TRACK, trackNumber)
                if (durationMs > 0L) put(MediaStore.Audio.Media.DURATION, durationMs)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: error("Unable to create local file in Music/NeoPlayer")
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceTempFile.inputStream().use { it.copyTo(out) }
            } ?: error("Unable to open output stream for $displayName")

            val publishValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
            val approxPath = "/storage/emulated/0/$relativePath/$displayName"
            return itemUri to approxPath
        } else {
            @Suppress("DEPRECATION")
            val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val neoDir = File(musicRoot, "NeoPlayer").apply { mkdirs() }
            val destFile = File(neoDir, displayName)
            sourceTempFile.copyTo(destFile, overwrite = true)

            val scannedUri = suspendCancellableCoroutine<Uri?> { cont ->
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(mimeType)
                ) { _, uri ->
                    if (cont.isActive) cont.resume(uri)
                }
            }
            return (scannedUri ?: Uri.fromFile(destFile)) to destFile.absolutePath
        }
    }

    private fun extractRunsOrSimpleText(element: JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        return runs.joinToString("") {
            it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }.takeIf { it.isNotBlank() }
    }

    private fun findFirstStringByKey(element: JsonElement?, key: String): String? {
        return when (element) {
            is JsonObject -> {
                element[key]?.jsonPrimitive?.contentOrNull?.let { return it }
                for ((_, v) in element) {
                    findFirstStringByKey(v, key)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (item in element) {
                    findFirstStringByKey(item, key)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun parseColonDurationMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }
}
