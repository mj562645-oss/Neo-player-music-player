package com.example.data.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.data.local.LyricsDao
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.min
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
import okhttp3.Response
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory

data class YouTubeAudioItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String = "YouTube Audio",
    val durationMs: Long = 0L,
    val thumbnailUrl: String,
    val channelTitle: String = "",
    val viewCountLabel: String = "",
    val sourceLabel: String = "YouTube · No Sign-In",
    val directStreamUrl: String? = null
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
        .retryOnConnectionFailure(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var cachedVisitorData: String? = null
    @Volatile
    private var visitorDataFetchedAtMs: Long = 0L

    init {
        runCatching { TagOptionSingleton.getInstance().isAndroid = true }
    }

    companion object {
        // Always download googlevideo in 2 MB ranged chunks — even 3 MB songs get throttled if un-ranged!
        private const val GOOGLEVIDEO_DL_CHUNK_BYTES = 2_097_152L
        private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"
        private const val SAAVN_DES_KEY = "38346591"

        const val UA_WEB =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        const val UA_ANDROID_VR =
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        const val UA_ANDROID =
            "com.google.android.youtube/19.44.38 (Linux; U; Android 14; en_US) gzip"
        const val UA_IOS =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"

        private val PIPED_INSTANCES = listOf(
            "https://api.piped.private.coffee",
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.drgns.space"
        )

        private val INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://invidious.jing.rocks"
        )

        private val SAAVN_MIRRORS = listOf(
            "https://saavn.dev",
            "https://saavn.sumit.co"
        )

        data class SaavnVariant(val url: String, val bitrate: Int)

        /**
         * Every bitrate variant that can exist for a Saavn CDN url, highest first.
         * `.../x_saavncdn/…/abc_96.mp4` -> `abc_320.mp4`, `abc_160.mp4`, `abc_96.mp4`.
         * The raw url is always included last as the safest fallback.
         */
        fun saavnBitrateVariants(baseUrl: String): List<SaavnVariant> {
            val slash = baseUrl.lastIndexOf('/')
            val dir = if (slash >= 0) baseUrl.substring(0, slash + 1) else ""
            val fileName = baseUrl.substringAfterLast('/')
            // `abc_96.mp4` -> `abc` (drop the ".mp4" suffix, then the "_96" bitrate suffix)
            val stem = fileName.substringBeforeLast('.').replace(Regex("_[0-9]{2,3}$"), "")

            val out = linkedSetOf<SaavnVariant>()
            val isSaavnCdn = baseUrl.contains("saavncdn", ignoreCase = true) ||
                baseUrl.contains("jiosaavn", ignoreCase = true) ||
                fileName.contains(".mp4", ignoreCase = true)
            if (isSaavnCdn && stem.isNotBlank()) {
                for (bitrate in listOf(320, 160, 96)) {
                    out.add(SaavnVariant("$dir${stem}_$bitrate.mp4", bitrate * 1000))
                }
            }
            // The untouched url is always tried as the last, safest fallback (only when the
            // catalogue url is not already one of the generated bitrate variants).
            out.add(SaavnVariant(baseUrl, out.firstOrNull()?.bitrate ?: 320_000))
            return out.distinctBy { it.url }
        }

        /** Desktop-ish browser UA: required by the JioSaavn web API and its Akamai CDN. */
        const val UA_BROWSER =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/122.0.0.0 Safari/537.36"

        fun selectUserAgentForStreamUrl(url: String): String {
            // Saavn/Akamai + proxied mirror URLs are plain media servers: a browser UA is correct.
            // Only signed googlevideo URLs need the exact InnerTube client that minted them.
            val lower = url.lowercase()
            val isGoogleVideo = lower.contains("googlevideo.com")
            return when {
                !isGoogleVideo -> UA_BROWSER
                url.contains("c=ANDROID_VR", ignoreCase = true) -> UA_ANDROID_VR
                url.contains("c=IOS", ignoreCase = true) -> UA_IOS
                url.contains("c=ANDROID", ignoreCase = true) -> UA_ANDROID
                else -> UA_WEB
            }
        }

        fun extractYouTubeVideoId(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank() || trimmed.startsWith("saavn:")) return null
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
            val cleanedChannel = decodeHtmlEntities(fallbackChannel)
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Unknown Artist" }

            val strippedTitle = decodeHtmlEntities(rawTitle)
                .replace(
                    Regex(
                        """\s*[\(\[](?:Official\s*(?:Music\s*)?(?:Video|Audio|Visualizer|Lyric\s*Video)|Lyrics?|Audio|HD|4K|HQ)[\)\]]""",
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

        private fun decodeHtmlEntities(input: String): String {
            return input
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&apos;", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
    }

    /**
     * Fetches a fresh anonymous YouTube visitorData token (zero sign-in, zero cookies)
     * so mobile InnerTube `/player` calls are not rejected with LOGIN_REQUIRED.
     */
    private fun ensureFreshVisitorData(): String? {
        val now = System.currentTimeMillis()
        cachedVisitorData?.let { existing ->
            if (now - visitorDataFetchedAtMs < 25 * 60 * 1000L) return existing
        }
        val fetched = runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/sw.js_data")
                .header("User-Agent", UA_WEB)
                .header("Accept", "*/*")
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val m = Regex("""(Cgt[A-Za-z0-9_%-]{12,})""").find(raw)
                m?.groupValues?.getOrNull(1)?.let { token ->
                    runCatching { URLDecoder.decode(token, "UTF-8") }.getOrDefault(token)
                }
            }
        }.getOrNull()

        if (!fetched.isNullOrBlank()) {
            cachedVisitorData = fetched
            visitorDataFetchedAtMs = now
        }
        return cachedVisitorData
    }

    /**
     * Verifies that a resolved stream URL actually returns HTTP 200 or 206 audio bytes
     * rather than a 403/410 CDN rejection.
     */
    private fun verifyStreamPlayable(stream: ResolvedAudioStream): ResolvedAudioStream? {
        return runCatching {
            val isGv = stream.streamUrl.contains("googlevideo.com", ignoreCase = true)
            val probeUrl = if (isGv) {
                val clean = stream.streamUrl.replace(Regex("""([?&])range=[0-9-]+(&?)""")) { m ->
                    if (m.groupValues[1] == "?" && m.groupValues[2] == "&") "?"
                    else if (m.groupValues[2] == "&") "&"
                    else ""
                }
                val sep = if (clean.contains("?")) "&" else "?"
                "${clean}${sep}range=0-2047"
            } else {
                stream.streamUrl
            }

            val (resp, workingUa) = executeWithUserAgentFallback(probeUrl, stream.userAgent)
                ?: return@runCatching null
            resp.use {
                if (resp.code != 200 && resp.code != 206) return@use null
                val body = resp.body ?: return@use null
                val sample = ByteArray(128)
                val read = body.byteStream().read(sample)
                if (read <= 0) return@use null

                // Also capture exact total contentLength from Content-Range if missing!
                var discoveredTotal = stream.contentLength
                val cr = resp.header("Content-Range")
                if (cr != null && cr.contains("/")) {
                    val afterSlash = cr.substringAfterLast('/').trim().toLongOrNull()
                    if (afterSlash != null && afterSlash > 0L) {
                        discoveredTotal = afterSlash
                    }
                } else if (resp.code == 200 && body.contentLength() > 2048L) {
                    discoveredTotal = body.contentLength()
                }
                stream.copy(contentLength = discoveredTotal, userAgent = workingUa)
            }
        }.getOrNull()
    }

    /**
     * Sign-in-free YouTube + Studio Audio search. Supports direct YouTube links OR text queries.
     */
    suspend fun searchYouTubeNoSignIn(query: String, limit: Int = 25): List<YouTubeAudioItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()

            // Direct YouTube URL or 11-char Video ID
            val directVideoId = extractYouTubeVideoId(trimmed)
            if (directVideoId != null) {
                val stream = resolveYouTubeAudioStream(directVideoId)
                val (artist, cleanTitle) = cleanSongTitleAndArtist(
                    stream?.title?.takeIf { it.isNotBlank() } ?: "YouTube Audio ($directVideoId)",
                    stream?.author.orEmpty()
                )
                return@withContext listOf(
                    YouTubeAudioItem(
                        videoId = directVideoId,
                        title = cleanTitle,
                        artist = artist,
                        durationMs = stream?.durationMs ?: 0L,
                        thumbnailUrl = stream?.thumbnailUrl?.takeIf { it.isNotBlank() }
                            ?: "https://i.ytimg.com/vi/$directVideoId/hqdefault.jpg",
                        channelTitle = stream?.author.orEmpty(),
                        sourceLabel = "Direct YouTube Link · No Sign-In",
                        directStreamUrl = stream?.streamUrl
                    )
                )
            }

            val results = LinkedHashMap<String, YouTubeAudioItem>()

            // 1. Direct YouTube Music InnerTube Search (WEB_REMIX — zero sign-in)
            runCatching {
                searchInnerTubeMusic(trimmed).forEach { item ->
                    if (results.size < limit) results.putIfAbsent(item.videoId, item)
                }
            }

            // 2. Direct YouTube Web InnerTube Search (WEB — catches remixes, leaks, live sets, videos)
            if (results.size < limit) {
                runCatching {
                    searchInnerTubeWeb(trimmed).forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                }
            }

            // 3. Supplement / Fallback from JioSaavn 320kbps Studio Audio (zero sign-in, instant .m4a)
            if (results.size < 8) {
                runCatching {
                    searchJioSaavnCatalog(trimmed, maxItems = 12).forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                }
            }

            // 4. Public Piped / Invidious fallback if still empty
            if (results.isEmpty()) {
                for (base in PIPED_INSTANCES) {
                    val piped = runCatching { searchPiped(base, trimmed) }.getOrDefault(emptyList())
                    piped.forEach { item ->
                        if (results.size < limit) results.putIfAbsent(item.videoId, item)
                    }
                    if (results.isNotEmpty()) break
                }
            }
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

    /**
     * Resolves a VERIFIED (HTTP 200/206 probed) sign-in-free audio stream!
     * Tries fixed multi-client YouTube InnerTube (with visitorData & no Origin header) ->
     * Piped/Invidious mirrors -> JioSaavn 320kbps .m4a studio audio failover!
     */
    suspend fun resolveYouTubeAudioStream(
        videoId: String,
        titleHint: String = "",
        artistHint: String = ""
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        // If item came directly from JioSaavn 320kbps catalog (`saavn:...`)
        if (videoId.startsWith("saavn:")) {
            searchJioSaavnBestStream("$artistHint $titleHint".trim())?.let { return@withContext it }
        }

        val cleanVid = extractYouTubeVideoId(videoId) ?: videoId.takeIf { it.length == 11 }
        var discoveredTitle = titleHint
        var discoveredAuthor = artistHint

        if (cleanVid != null) {
            val visitorData = ensureFreshVisitorData()

            // Tier 1A: ANDROID_VR against youtubei.googleapis.com (NO Origin header!)
            runCatching {
                fetchInnerTubePlayerStream(
                    endpointUrl = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false",
                    videoId = cleanVid,
                    clientName = "ANDROID_VR",
                    clientVersion = "1.61.48",
                    userAgent = UA_ANDROID_VR,
                    clientIdHeader = "28",
                    visitorData = visitorData,
                    extraClientFields = mapOf(
                        "deviceMake" to "Oculus",
                        "deviceModel" to "Quest 3",
                        "osName" to "Android",
                        "osVersion" to "12L",
                        "androidSdkVersion" to 32
                    )
                )
            }.getOrNull()?.let { candidate ->
                if (candidate.title.isNotBlank()) discoveredTitle = candidate.title
                if (candidate.author.isNotBlank()) discoveredAuthor = candidate.author
                verifyStreamPlayable(candidate)?.let { return@withContext it }
            }

            // Tier 1B: ANDROID with player params "CgIQBg==" against youtubei.googleapis.com
            runCatching {
                fetchInnerTubePlayerStream(
                    endpointUrl = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false",
                    videoId = cleanVid,
                    clientName = "ANDROID",
                    clientVersion = "19.44.38",
                    userAgent = UA_ANDROID,
                    clientIdHeader = "3",
                    visitorData = visitorData,
                    playerParams = "CgIQBg==",
                    extraClientFields = mapOf(
                        "osName" to "Android",
                        "osVersion" to "14",
                        "androidSdkVersion" to 34
                    )
                )
            }.getOrNull()?.let { candidate ->
                if (candidate.title.isNotBlank()) discoveredTitle = candidate.title
                if (candidate.author.isNotBlank()) discoveredAuthor = candidate.author
                verifyStreamPlayable(candidate)?.let { return@withContext it }
            }

            // Tier 1C: IOS against youtubei.googleapis.com
            runCatching {
                fetchInnerTubePlayerStream(
                    endpointUrl = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false",
                    videoId = cleanVid,
                    clientName = "IOS",
                    clientVersion = "20.10.4",
                    userAgent = UA_IOS,
                    clientIdHeader = "5",
                    visitorData = visitorData,
                    extraClientFields = mapOf(
                        "deviceMake" to "Apple",
                        "deviceModel" to "iPhone16,2",
                        "osName" to "iPhone",
                        "osVersion" to "18.3.2.22D82"
                    )
                )
            }.getOrNull()?.let { candidate ->
                if (candidate.title.isNotBlank()) discoveredTitle = candidate.title
                if (candidate.author.isNotBlank()) discoveredAuthor = candidate.author
                verifyStreamPlayable(candidate)?.let { return@withContext it }
            }

            // Tier 1D: TVHTML5_SIMPLY_EMBEDDED_PLAYER
            runCatching {
                fetchInnerTubePlayerStream(
                    endpointUrl = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                    videoId = cleanVid,
                    clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                    clientVersion = "2.0",
                    userAgent = UA_WEB,
                    clientIdHeader = "85",
                    visitorData = visitorData,
                    isEmbeddedPlayer = true,
                    extraClientFields = emptyMap()
                )
            }.getOrNull()?.let { candidate ->
                if (candidate.title.isNotBlank()) discoveredTitle = candidate.title
                if (candidate.author.isNotBlank()) discoveredAuthor = candidate.author
                verifyStreamPlayable(candidate)?.let { return@withContext it }
            }

            // Tier 2: Public Piped /streams/{videoId} (probed!)
            for (base in PIPED_INSTANCES) {
                val piped = runCatching { fetchPipedStream(base, cleanVid) }.getOrNull()
                if (piped != null) {
                    if (piped.title.isNotBlank() && discoveredTitle.isBlank()) discoveredTitle = piped.title
                    if (piped.author.isNotBlank() && discoveredAuthor.isBlank()) discoveredAuthor = piped.author
                    verifyStreamPlayable(piped)?.let { return@withContext it }
                }
            }

            // Tier 3: Public Invidious /api/v1/videos/{videoId} (probed!)
            for (base in INVIDIOUS_INSTANCES) {
                val inv = runCatching { fetchInvidiousStream(base, cleanVid) }.getOrNull()
                if (inv != null) {
                    if (inv.title.isNotBlank() && discoveredTitle.isBlank()) discoveredTitle = inv.title
                    if (inv.author.isNotBlank() && discoveredAuthor.isBlank()) discoveredAuthor = inv.author
                    verifyStreamPlayable(inv)?.let { return@withContext it }
                }
            }

            // Tier 4: Third-party *proxied* audio (Invidious `local=true` / Piped `latest_version`).
            // These are NOT signed googlevideo URLs, so they cannot be refused with 403 for
            // "wrong client / wrong IP" — the only failure mode we still see on mobile networks.
            resolveProxiedStream(cleanVid)?.let { return@withContext it }

            // Fetch oEmbed title/author if YouTube blocked /player so the studio-audio failover
            // knows the exact song.
            if (discoveredTitle.isBlank()) {
                fetchYouTubeOEmbedMetadata(cleanVid)?.let { (oTitle, oAuthor) ->
                    val (cleanArt, cleanT) = cleanSongTitleAndArtist(oTitle, oAuthor)
                    discoveredTitle = cleanT
                    discoveredAuthor = cleanArt
                }
            }
        }

        // Tier 5: Studio audio failover (JioSaavn DES-decrypted Akamai CDN) — never a signed
        // googlevideo URL, so it works even when the CDN refuses this device.
        val lookupQuery = listOf(discoveredAuthor, discoveredTitle)
            .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            .joinToString(" ")
            .trim()
        if (lookupQuery.isNotBlank()) {
            searchJioSaavnBestStream(lookupQuery)?.let { return@withContext it }
        }

        null
    }

    /**
     * Converts a proxy-resolved stream into a verified [ResolvedAudioStream].
     * Proxies serve plain HTTPS bytes, so no User-Agent/signature games are needed.
     */
    private fun resolveProxiedStream(videoId: String): ResolvedAudioStream? {
        val proxied = runCatching { NeoProxyStreamResolver.resolve(videoId) }.getOrNull() ?: return null
        val candidate = ResolvedAudioStream(
            videoId = proxied.videoId,
            streamUrl = proxied.url,
            mimeType = proxied.mimeType,
            extension = proxied.extension,
            bitrate = proxied.bitrate,
            contentLength = proxied.contentLength,
            durationMs = proxied.durationMs,
            userAgent = UA_WEB,
            title = proxied.title,
            author = proxied.author,
            thumbnailUrl = proxied.thumbnailUrl
        )
        return verifyStreamPlayable(candidate)
    }

    private fun fetchYouTubeOEmbedMetadata(videoId: String): Pair<String, String>? {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json")
                .header("User-Agent", UA_WEB)
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val t = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val a = obj["author_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (t.isNotBlank()) t to a else null
            }
        }.getOrNull()
    }

    private fun fetchInnerTubePlayerStream(
        endpointUrl: String,
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        clientIdHeader: String,
        visitorData: String?,
        playerParams: String? = null,
        isEmbeddedPlayer: Boolean = false,
        extraClientFields: Map<String, Any>
    ): ResolvedAudioStream? {
        val payload = buildJsonObject {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            if (!playerParams.isNullOrBlank()) {
                put("params", playerParams)
            }
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", clientName)
                    put("clientVersion", clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    if (!visitorData.isNullOrBlank()) {
                        put("visitorData", visitorData)
                    }
                    extraClientFields.forEach { (k, v) ->
                        when (v) {
                            is Int -> put(k, v)
                            is String -> put(k, v)
                        }
                    }
                }
                if (isEmbeddedPlayer) {
                    putJsonObject("thirdParty") {
                        put("embedUrl", "https://www.youtube.com/")
                    }
                }
            }
        }.toString()

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .header("User-Agent", userAgent)
            .header("X-YouTube-Client-Name", clientIdHeader)
            .header("X-YouTube-Client-Version", clientVersion)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))

        if (!visitorData.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }
        // IMPORTANT: NEVER send Origin: https://www.youtube.com on mobile clients (ANDROID_VR / ANDROID / IOS)!
        if (isEmbeddedPlayer) {
            reqBuilder.header("Origin", "https://www.youtube.com")
            reqBuilder.header("Referer", "https://www.youtube.com/embed/$videoId")
        }

        val bodyStr = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(bodyStr).jsonObject
        val videoDetails = root["videoDetails"]?.jsonObject
        val title = videoDetails?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = videoDetails?.get("author")?.jsonPrimitive?.contentOrNull.orEmpty()
        val lengthSeconds = videoDetails?.get("lengthSeconds")?.jsonPrimitive?.longOrNull ?: 0L

        val playability = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (playability != null && playability != "OK") return null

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
            val itag = fmt["itag"]?.jsonPrimitive?.intOrNull ?: 0
            val isAudioOnly = mime.startsWith("audio/")
            val isMuxedMp4Fallback = itag == 18 && mime.startsWith("video/mp4")
            if (!isAudioOnly && !isMuxedMp4Fallback) return@mapNotNull null

            val bitrate = fmt["averageBitrate"]?.jsonPrimitive?.intOrNull
                ?: fmt["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val contentLength = fmt["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L
            val approxDur = fmt["approxDurationMs"]?.jsonPrimitive?.longOrNull ?: (lengthSeconds * 1000L)
            val isMp4 = mime.startsWith("audio/mp4") || itag == 140 || itag == 141 || itag == 139 || isMuxedMp4Fallback
            val priority = when {
                mime.startsWith("audio/mp4") || itag == 140 -> 3
                mime.startsWith("audio/webm") -> 2
                else -> 1
            }
            Triple(
                priority,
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

        return audioCandidates
            .sortedWith(compareByDescending<Triple<Int, Int, ResolvedAudioStream>> { it.first }.thenByDescending { it.second })
            .firstOrNull()
            ?.third
    }

    /**
     * Direct Sign-In-Free JioSaavn 320kbps .m4a Search & DES Stream Resolver
     * (Global Akamai CDN `aac.saavncdn.com` — zero bot blocks, fast progressive .m4a!)
     */
    private fun searchJioSaavnCatalog(query: String, maxItems: Int = 12): List<YouTubeAudioItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=$maxItems&q=$encoded")
            .header("User-Agent", UA_BROWSER)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "https://www.jiosaavn.com/")
            .build()

        val bodyStr = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()

        if (!bodyStr.isNullOrBlank()) {
            val parsed = runCatching {
                val root = json.parseToJsonElement(bodyStr).jsonObject
                val results = root["results"] as? JsonArray ?: JsonArray(emptyList())
                results.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val rawTitle = decodeHtmlEntities(obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null)
                    val more = obj["more_info"] as? JsonObject
                    val primaryArtists = ((more?.get("artistMap") as? JsonObject)?.get("primary_artists") as? JsonArray)
                        ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
                        ?.joinToString(", ")
                        ?.let { decodeHtmlEntities(it) }
                        .orEmpty()
                        .ifBlank { decodeHtmlEntities(obj["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty()) }
                        .ifBlank { "Unknown Artist" }
                    val album = decodeHtmlEntities(more?.get("album")?.jsonPrimitive?.contentOrNull.orEmpty()).ifBlank { "Single" }
                    val durationSec = more?.get("duration")?.jsonPrimitive?.longOrNull ?: 0L
                    val encryptedUrl = more?.get("encrypted_media_url")?.jsonPrimitive?.contentOrNull
                    val decrypted320 = encryptedUrl?.let { decryptJioSaavnMediaUrl(it) }
                    val image = obj["image"]?.jsonPrimitive?.contentOrNull
                        ?.replace("150x150", "500x500")
                        ?.replace("http://", "https://")
                        .orEmpty()

                    YouTubeAudioItem(
                        videoId = "saavn:$id",
                        title = rawTitle,
                        artist = primaryArtists,
                        album = album,
                        durationMs = durationSec * 1000L,
                        thumbnailUrl = image,
                        channelTitle = primaryArtists,
                        sourceLabel = "HQ 320k Audio · No Sign-In",
                        directStreamUrl = decrypted320
                    )
                }
            }.getOrDefault(emptyList())

            if (parsed.isNotEmpty()) return parsed
        }

        // Mirror fallback (`saavn.dev` / `saavn.sumit.co`)
        for (mirror in SAAVN_MIRRORS) {
            val mirrorItems = runCatching {
                val mReq = Request.Builder()
                    .url("$mirror/api/search/songs?query=$encoded&limit=$maxItems")
                    .header("User-Agent", UA_WEB)
                    .build()
                httpClient.newCall(mReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val arr = root["data"]?.jsonObject?.get("results") as? JsonArray ?: return@use emptyList()
                    arr.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val name = decodeHtmlEntities(obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null)
                        val artistName = ((obj["artists"] as? JsonObject)?.get("primary") as? JsonArray)
                            ?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                            ?.let { decodeHtmlEntities(it) }
                            ?: "Unknown Artist"
                        val albumName = obj["album"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                            ?.let { decodeHtmlEntities(it) } ?: "Single"
                        val durSec = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                        val imgArr = obj["image"] as? JsonArray
                        val bestImg = imgArr?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val dlArr = obj["downloadUrl"] as? JsonArray
                        val bestDl = dlArr?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                        YouTubeAudioItem(
                            videoId = "saavn:$id",
                            title = name,
                            artist = artistName,
                            album = albumName,
                            durationMs = durSec * 1000L,
                            thumbnailUrl = bestImg,
                            channelTitle = artistName,
                            sourceLabel = "HQ 320k Audio · No Sign-In",
                            directStreamUrl = bestDl
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (mirrorItems.isNotEmpty()) return mirrorItems
        }

        return emptyList()
    }

    /**
     * Resolves a *verified* JioSaavn 320 kbps `.m4a` stream.
     *
     * The catalog only ever hands back the exact bitrate variant that exists on the CDN (usually
     * `_96.mp4`); blindly rewriting that to `_320.mp4` used to produce URLs that 404, which is why
     * downloads failed with "YouTube CDN HTTP 404". Only real bitrate variants are probed, and
     * every candidate must answer HTTP 200/206 before it is used.
     */
    private fun searchJioSaavnBestStream(query: String): ResolvedAudioStream? {
        val items = searchJioSaavnCatalog(query, maxItems = 6)
        for (item in items) {
            val baseUrl = item.directStreamUrl?.takeIf { it.isNotBlank() } ?: continue
            val variants = saavnBitrateVariants(baseUrl)
            for (variant in variants) {
                val candidate = ResolvedAudioStream(
                    videoId = item.videoId,
                    streamUrl = variant.url,
                    mimeType = "audio/mp4",
                    extension = "m4a",
                    bitrate = variant.bitrate,
                    contentLength = 0L,
                    durationMs = item.durationMs,
                    userAgent = UA_BROWSER,
                    title = item.title,
                    author = item.artist,
                    thumbnailUrl = item.thumbnailUrl
                )
                // Only accept the real bytes served for THIS url (no bitrate guessing).
                verifyStreamPlayable(candidate)?.let { return it }
            }
        }
        return null
    }

    private fun decryptJioSaavnMediaUrl(encryptedBase64: String): String? {
        return runCatching {
            val cipherBytes = Base64.decode(encryptedBase64.trim(), Base64.DEFAULT)
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            val secretKey = SecretKeySpec(SAAVN_DES_KEY.toByteArray(Charsets.UTF_8), "DES")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val decrypted = String(cipher.doFinal(cipherBytes), Charsets.UTF_8).trim()
            decrypted
                .replace("http://", "https://")
                .replace("_96.mp4", "_320.mp4")
                .takeIf { it.startsWith("https://") }
        }.getOrNull()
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
     * Resolves a song query ("Artist - Title") without sign-in and returns a verified playable
     * TrackEntity for ExoPlayer!
     */
    suspend fun resolveStreamableTrackForSong(
        title: String,
        artist: String,
        album: String,
        artworkUri: String?,
        durationMs: Long = 0L,
        fallbackPreviewUrl: String? = null
    ): TrackEntity? = withContext(Dispatchers.IO) {
        // 1. Try YouTube search + verified stream extraction (with automatic JioSaavn 320k failover inside!)
        val searchHits = searchYouTubeNoSignIn("$artist $title official audio", limit = 4)
        val bestHit = searchHits.firstOrNull()
        val verifiedStream = if (bestHit != null) {
            if (!bestHit.directStreamUrl.isNullOrBlank()) {
                verifyStreamPlayable(
                    ResolvedAudioStream(
                        videoId = bestHit.videoId,
                        streamUrl = bestHit.directStreamUrl,
                        mimeType = "audio/mp4",
                        extension = "m4a",
                        bitrate = 320_000,
                        contentLength = 0L,
                        durationMs = bestHit.durationMs,
                        userAgent = UA_WEB,
                        title = bestHit.title,
                        author = bestHit.artist,
                        thumbnailUrl = bestHit.thumbnailUrl
                    )
                ) ?: resolveYouTubeAudioStream(bestHit.videoId, title, artist)
            } else {
                resolveYouTubeAudioStream(bestHit.videoId, title, artist)
            }
        } else {
            searchJioSaavnBestStream("$artist $title")
        }

        val finalUrl = verifiedStream?.streamUrl
            ?: fallbackPreviewUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext null

        val transientId = bestHit?.transientTrackId() ?: -(abs("$artist|$title".hashCode().toLong()) + 50_000L)

        TrackEntity(
            id = transientId,
            title = title,
            artist = artist,
            album = album.ifBlank { "Online Release" },
            durationMs = verifiedStream?.durationMs?.takeIf { it > 0L } ?: durationMs,
            contentUri = finalUrl,
            artworkUri = artworkUri?.takeIf { it.isNotBlank() } ?: bestHit?.thumbnailUrl ?: verifiedStream?.thumbnailUrl,
            mimeType = verifiedStream?.mimeType ?: "audio/mpeg"
        )
    }

    /**
     * Resolves a YouTubeAudioItem into a verified playable TrackEntity for ExoPlayer!
     */
    suspend fun resolvePlayableTrackForItem(item: YouTubeAudioItem): TrackEntity? = withContext(Dispatchers.IO) {
        val directVerified = item.directStreamUrl?.takeIf { it.isNotBlank() }?.let { directUrl ->
            verifyStreamPlayable(
                ResolvedAudioStream(
                    videoId = item.videoId,
                    streamUrl = directUrl,
                    mimeType = "audio/mp4",
                    extension = "m4a",
                    bitrate = 320_000,
                    contentLength = 0L,
                    durationMs = item.durationMs,
                    userAgent = UA_BROWSER,
                    title = item.title,
                    author = item.artist,
                    thumbnailUrl = item.thumbnailUrl
                )
            )
        }
        // 1. A URL the catalog already handed us (Saavn 320k / direct link), probed for real bytes.
        // 2. Exact artist+title studio audio. This is the most dependable source on mobile networks
        //    because it never depends on a signed googlevideo URL.
        // 3. Full YouTube resolution (InnerTube -> proxies -> Saavn failover).
        val stream = directVerified
            ?: searchJioSaavnBestStream("${item.artist} ${item.title}")
            ?: resolveYouTubeAudioStream(
                videoId = item.videoId,
                titleHint = item.title,
                artistHint = item.artist
            )
            ?: return@withContext null

        TrackEntity(
            id = item.transientTrackId(),
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = stream.durationMs.takeIf { it > 0L } ?: item.durationMs,
            contentUri = stream.streamUrl,
            artworkUri = item.thumbnailUrl.ifBlank { stream.thumbnailUrl },
            mimeType = stream.mimeType
        )
    }

    /** Turns a raw HTTP status into something a user can act on. */
    /**
     * Executes a GET with the exact client User-Agent the URL was minted for; on a CDN refusal
     * (403/410) it retries with the other known audio User-Agents and returns the winning one.
     */
    private fun executeWithUserAgentFallback(url: String, preferredUserAgent: String): Pair<Response, String>? {
        val isGoogleVideo = url.contains("googlevideo.com", ignoreCase = true)
        val candidates = if (isGoogleVideo) {
            linkedSetOf(preferredUserAgent, UA_WEB, UA_IOS, UA_ANDROID_VR)
        } else {
            // Plain media hosts (Saavn/Akamai, Invidious/Piped) want an ordinary browser UA.
            linkedSetOf(preferredUserAgent, UA_BROWSER, UA_WEB)
        }.filter { it.isNotBlank() }

        var lastResponse: Response? = null
        for (ua in candidates) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .build()
            val resp = runCatching { httpClient.newCall(req).execute() }.getOrNull() ?: continue
            if (resp.isSuccessful) {
                lastResponse?.close()
                return resp to ua
            }
            if (resp.code != 403 && resp.code != 410 && resp.code != 400) {
                lastResponse?.close()
                return resp to ua
            }
            lastResponse?.close()
            lastResponse = resp
        }
        return lastResponse?.let { it to preferredUserAgent }
    }

    private fun describeHttpFailure(code: Int): String = when (code) {
        403, 401 -> "HTTP $code · access denied by the audio server"
        404, 410 -> "HTTP $code · audio file moved or removed"
        429 -> "HTTP 429 · too many requests, wait a minute"
        in 500..599 -> "HTTP $code · server error, try again"
        else -> "HTTP $code"
    }

    /**
     * Downloads a YouTube item (or Artist Discography track) directly into local device storage
     * (`Music/NeoPlayer/Artist - Title.m4a`), embeds metadata + 600px cover art + LRCLIB lyrics,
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
        directStreamHintUrl: String? = null,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): Result<TrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            // Never create a second library row for a song we already have on disk.
            val alreadyLocal = runCatching {
                trackDao.getAllTracksOnce().firstOrNull { row ->
                    row.title.equals(title, ignoreCase = true) &&
                        row.artist.equals(artist, ignoreCase = true) &&
                        (row.filePath.isBlank() || File(row.filePath).let { it.isFile && it.length() > 8_192L })
                }
            }.getOrNull()
            if (alreadyLocal != null) {
                onProgress(100, "Already saved in Local Files")
                return@runCatching alreadyLocal
            }

            onProgress(4, "Resolving verified audio stream...")
            val stream: ResolvedAudioStream = run {
                // 1. Direct pre-resolved stream hint if provided
                val directVerified = directStreamHintUrl?.takeIf { it.isNotBlank() }?.let { dUrl ->
                    verifyStreamPlayable(
                        ResolvedAudioStream(
                            videoId = videoIdOrNull.orEmpty().ifBlank { "direct_${title.hashCode()}" },
                            streamUrl = dUrl,
                            mimeType = "audio/mp4",
                            extension = "m4a",
                            bitrate = 320_000,
                            contentLength = 0L,
                            durationMs = 0L,
                            userAgent = UA_WEB,
                            title = title,
                            author = artist,
                            thumbnailUrl = artworkHintUrl.orEmpty()
                        )
                    )
                }
                if (directVerified != null) return@run directVerified

                // 2. Video ID resolution (tries YouTube multi-client + Piped/Invidious + JioSaavn 320k failover)
                if (!videoIdOrNull.isNullOrBlank()) {
                    onProgress(6, "Resolving YouTube audio for this video...")
                    resolveYouTubeAudioStream(videoIdOrNull, titleHint = title, artistHint = artist)
                        ?.let { return@run it }
                }

                // 3. Exact "Artist Title" studio audio from the Saavn catalog (fast + always playable)
                onProgress(8, "Looking up the original studio audio...")
                searchJioSaavnBestStream("$artist $title")?.let { return@run it }

                // 3b. Audio proxied through a mirror (never a signed googlevideo URL)
                if (!videoIdOrNull.isNullOrBlank()) {
                    onProgress(10, "Trying proxied audio...")
                    resolveProxiedStream(videoIdOrNull)?.let { return@run it }
                }

                // 4. Search by Artist + Title across YouTube, then resolve each hit
                val hits = searchYouTubeNoSignIn("$artist $title official audio", limit = 4)
                for (hit in hits) {
                    resolveYouTubeAudioStream(hit.videoId, titleHint = title, artistHint = artist)
                        ?.let { return@run it }
                }

                // 5. Last resort: match title/artist straight from the search catalog
                val catalogMatch = hits.firstOrNull {
                    it.title.contains(title, ignoreCase = true) ||
                        title.contains(it.title, ignoreCase = true)
                }
                catalogMatch?.directStreamUrl?.takeIf { it.isNotBlank() }?.let { directUrl ->
                    verifyStreamPlayable(
                        ResolvedAudioStream(
                            videoId = catalogMatch.videoId,
                            streamUrl = directUrl,
                            mimeType = "audio/mp4",
                            extension = "m4a",
                            bitrate = 320_000,
                            contentLength = 0L,
                            durationMs = catalogMatch.durationMs,
                            userAgent = UA_WEB,
                            title = catalogMatch.title,
                            author = catalogMatch.artist,
                            thumbnailUrl = catalogMatch.thumbnailUrl
                        )
                    )?.let { return@run it }
                }

                error(
                    "No playable audio found for \"$artist - $title\".\n" +
                        "• YouTube refused this video (HTTP 403 / access denied)\n" +
                        "• Proxied mirrors and studio audio were unavailable\n" +
                        "Try another search result, or retry on a different network."
                )
            }

            onProgress(12, "Downloading audio...")
            val safeFileId = abs("${stream.videoId}_${System.currentTimeMillis()}".hashCode())
            val tempDir = File(context.cacheDir, "yt_downloads").apply { mkdirs() }
            var activeExtension = stream.extension
            val tempAudio = File(tempDir, "dl_${safeFileId}.$activeExtension")

            try {
                // A freshly minted stream can be invalidated between probing and downloading
                // ("HTTP 403 / expired URL"). Retry once with a brand-new resolution before failing.
                val resolvedForDownload = runCatching {
                    downloadStreamChunked(stream, tempAudio) { pct ->
                        val mapped = 12 + ((pct * 64) / 100)
                        onProgress(mapped.coerceIn(12, 76), "Downloading audio ($pct%)...")
                    }
                }.getOrElse { firstError ->
                    if (tempAudio.exists()) tempAudio.delete()
                    onProgress(14, "Audio link expired — refreshing...")
                    val fresh = resolveYouTubeAudioStream(
                        videoId = stream.videoId,
                        titleHint = title,
                        artistHint = artist
                    ) ?: searchJioSaavnBestStream("$artist $title") ?: throw firstError
                    val retryFile = File(tempDir, "dl_retry_${safeFileId}.${fresh.extension}")
                    try {
                        downloadStreamChunked(fresh, retryFile) { pct ->
                            val mapped = 12 + ((pct * 64) / 100)
                            onProgress(mapped.coerceIn(12, 76), "Downloading audio ($pct%)...")
                        }
                        tempAudio.delete()
                        activeExtension = fresh.extension
                        retryFile.copyTo(tempAudio, overwrite = true)
                        retryFile.delete()
                        fresh
                    } catch (_: Throwable) {
                        retryFile.delete()
                        throw firstError
                    }
                }

                if (!tempAudio.exists() || tempAudio.length() < 8_192L) {
                    error(
                        "Downloaded audio was incomplete (${tempAudio.length()} bytes). " +
                            "Try again on a stronger connection."
                    )
                }

                onProgress(80, "Fetching 600px artwork & embedded lyrics...")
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
                val finalAlbum = albumHint.takeIf {
                    it.isNotBlank() && it != "YouTube Audio" && it != "YouTube Music"
                } ?: bestCandidate?.album?.ifBlank { "$finalArtist - Single" } ?: "$finalArtist - Single"
                val finalGenre = bestCandidate?.genre?.ifBlank { "Music" } ?: "Music"
                val finalYear = yearHint.takeIf { it > 0 } ?: bestCandidate?.year ?: 0
                val finalTrackNo = trackNumberHint.takeIf { it > 0 } ?: bestCandidate?.trackNumber ?: 0

                val coverUrl = bestCandidate?.artworkUrl?.takeIf { it.isNotBlank() }
                    ?: artworkHintUrl?.takeIf { it.isNotBlank() }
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

                // Embed MP4 / M4A tags + Cover Art + Lyrics via JAudioTagger before saving to local storage
                if (activeExtension == "m4a") {
                    onProgress(86, "Embedding tags, cover art & lyrics...")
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
                            val artTemp = File(tempDir, "art_${safeFileId}.jpg")
                            artTemp.writeBytes(coverBytes)
                            val artwork = ArtworkFactory.createArtworkFromFile(artTemp)
                            runCatching { tag.deleteArtworkField() }
                            tag.setField(artwork)
                            artTemp.delete()
                        }
                        audioFile.commit()
                    }
                }

                onProgress(92, "Saving to local Music/NeoPlayer folder...")
                val desiredName = NeoSonicCurator.sanitizeAudioFileName(
                    artist = finalArtist,
                    title = finalTitle,
                    extension = activeExtension
                )
                // If a previous copy of this very song already sits in NeoPlayer's folder, drop the
                // stale row + file first so the download re-uses the clean name instead of "(2)".
                val staleOwnRow = runCatching {
                    trackDao.getAllTracksOnce().firstOrNull { row ->
                        row.title.equals(finalTitle, ignoreCase = true) &&
                            row.artist.equals(finalArtist, ignoreCase = true) &&
                            (row.currentFileName.equals(desiredName, ignoreCase = true) ||
                                row.filePath.contains("/NeoPlayer/", ignoreCase = true))
                    }
                }.getOrNull()
                if (staleOwnRow != null) {
                    runCatching {
                        if (staleOwnRow.filePath.isNotBlank()) {
                            val stale = File(staleOwnRow.filePath)
                            if (stale.isFile && stale.length() > 0L) stale.delete()
                        }
                    }
                    runCatching { trackDao.deleteTracksByIds(listOf(staleOwnRow.id)) }
                }
                val cleanDisplayName = NeoFileDeduplicator.uniqueDisplayName(
                    desired = desiredName,
                    isTaken = { candidate -> NeoFileDeduplicator.mediaStoreHasDisplayName(context.contentResolver, candidate) }
                )

                val (savedUri, savedPath) = publishAudioFileToPublicMusicFolder(
                    sourceTempFile = tempAudio,
                    displayName = cleanDisplayName,
                    mimeType = if (activeExtension == "m4a") "audio/mp4" else stream.mimeType,
                    extension = activeExtension,
                    title = finalTitle,
                    artist = finalArtist,
                    album = finalAlbum,
                    year = finalYear,
                    trackNumber = finalTrackNo,
                    durationMs = stream.durationMs
                )

                // Save local cached high-res artwork file as guaranteed artwork fallback
                var localArtworkUri: String? = null
                if (coverBytes != null && coverBytes.isNotEmpty()) {
                    val artDir = File(context.filesDir, "downloaded_covers").apply { mkdirs() }
                    val artFile = File(artDir, "dl_cover_${safeFileId}.jpg")
                    artFile.writeBytes(coverBytes)
                    localArtworkUri = Uri.fromFile(artFile).toString()
                }

                onProgress(97, "Indexing in Neo local library...")
                runCatching { mediaStoreScanner.scanDirectoriesAndMediaStore() }
                if (staleOwnRow != null) {
                    // The scanned row now owns the new file; make sure no orphaned duplicate row
                    // survives this download.
                    runCatching { mediaStoreScanner.pruneDuplicateAndGhostTracks() }
                }

                val insertedTrack = trackDao.getTrackByUri(savedUri.toString())
                    ?: trackDao.getAllTracksOnce().firstOrNull {
                        it.currentFileName.equals(cleanDisplayName, ignoreCase = true) ||
                            (it.title.equals(finalTitle, ignoreCase = true) &&
                                it.artist.equals(finalArtist, ignoreCase = true))
                    }
                    ?: run {
                        val mediaStoreId = runCatching { ContentUris.parseId(savedUri) }.getOrDefault(0L)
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
                            durationMs = stream.durationMs.takeIf { it > 0L } ?: (bestCandidate?.durationMs ?: 0L),
                            contentUri = savedUri.toString(),
                            filePath = savedPath,
                            originalFileName = cleanDisplayName,
                            currentFileName = cleanDisplayName,
                            artworkUri = localArtworkUri,
                            mimeType = if (activeExtension == "m4a") "audio/mp4" else stream.mimeType,
                            moodTag = classify.moodTag,
                            situationTag = classify.situationTag
                        )
                        trackDao.insertTracks(listOf(manualEntity))
                        mediaStoreScanner.rebuildAlbumsAndArtists()
                        trackDao.getTrackByUri(savedUri.toString())
                            ?: trackDao.getAllTracksOnce().firstOrNull {
                                it.title.equals(finalTitle, ignoreCase = true) &&
                                    it.artist.equals(finalArtist, ignoreCase = true)
                            }
                            ?: manualEntity
                    }

                val finalEntity = if (insertedTrack.artworkUri.isNullOrBlank() && localArtworkUri != null) {
                    val withArt = insertedTrack.copy(artworkUri = localArtworkUri)
                    trackDao.updateTrack(withArt)
                    mediaStoreScanner.rebuildAlbumsAndArtists()
                    withArt
                } else {
                    insertedTrack
                }

                if (finalEntity.id > 0L) {
                    // Prefer the lyrics that are actually embedded inside the file we just wrote,
                    // and fall back to the freshly fetched ones only when the file carries none.
                    val fromFile = runCatching {
                        EmbeddedLyricsReader(context).read(finalEntity)
                    }.getOrNull()
                    val lyricsRow = when {
                        fromFile?.hasContent == true -> LyricsEntity(
                            trackId = finalEntity.id,
                            plainLyrics = fromFile.plain,
                            syncedLrc = fromFile.synced,
                            source = fromFile.origin
                        )
                        fetchedLyrics != null -> LyricsEntity(
                            trackId = finalEntity.id,
                            plainLyrics = fetchedLyrics.plainLyrics,
                            syncedLrc = fetchedLyrics.syncedLrc,
                            source = fetchedLyrics.source.ifBlank { "LRCLIB" }
                        )
                        else -> null
                    }
                    if (lyricsRow != null) lyricsDao.upsertLyrics(lyricsRow)
                }

                onProgress(100, "Saved to Music/NeoPlayer/$cleanDisplayName")
                finalEntity
            } finally {
                runCatching { tempAudio.delete() }
            }
        }
    }

    /**
     * ALWAYS uses 2 MB ranged chunks on `googlevideo.com` (even for 2–4 MB songs!) so YouTube CDN
     * never throttles or resets the connection.
     */
    private fun downloadStreamChunked(
        stream: ResolvedAudioStream,
        destFile: File,
        onPercent: (Int) -> Unit
    ) {
        val isGoogleVideo = stream.streamUrl.contains("googlevideo.com", ignoreCase = true)
        FileOutputStream(destFile).use { out ->
            if (isGoogleVideo) {
                val cleanBase = stream.streamUrl.replace(Regex("""([?&])range=[0-9-]+(&?)""")) { m ->
                    if (m.groupValues[1] == "?" && m.groupValues[2] == "&") "?"
                    else if (m.groupValues[2] == "&") "&"
                    else ""
                }
                var totalLen = stream.contentLength
                var downloaded = 0L

                while (true) {
                    val end = if (totalLen > 0L) {
                        min(downloaded + GOOGLEVIDEO_DL_CHUNK_BYTES - 1L, totalLen - 1L)
                    } else {
                        downloaded + GOOGLEVIDEO_DL_CHUNK_BYTES - 1L
                    }
                    val sep = if (cleanBase.contains("?")) "&" else "?"
                    val rangedUrl = "${cleanBase}${sep}range=$downloaded-$end"

                    var bytesInThisChunk = 0L
                    val (chunkResp, _) = executeWithUserAgentFallback(rangedUrl, stream.userAgent)
                        ?: error("Could not reach the audio server. Check your connection.")
                    chunkResp.use { resp ->
                        if (!resp.isSuccessful) {
                            error(
                                "YouTube CDN refused the audio (${describeHttpFailure(resp.code)}). " +
                                    "Try another result."
                            )
                        }
                        val cr = resp.header("Content-Range")
                        if (totalLen <= 0L && cr != null && cr.contains("/")) {
                            cr.substringAfterLast('/').trim().toLongOrNull()
                                ?.takeIf { it > 0L }
                                ?.let { totalLen = it }
                        }
                        val body = resp.body ?: error("Empty chunk body")
                        body.byteStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                out.write(buf, 0, read)
                                downloaded += read
                                bytesInThisChunk += read
                                if (totalLen > 0L) {
                                    onPercent(((downloaded * 100L) / totalLen).toInt().coerceIn(1, 100))
                                }
                            }
                        }
                    }

                    if (bytesInThisChunk <= 0L) break
                    if (totalLen > 0L && downloaded >= totalLen) break
                    if (totalLen <= 0L && bytesInThisChunk < GOOGLEVIDEO_DL_CHUNK_BYTES) break
                }
            } else {
                val (directResp, _) = executeWithUserAgentFallback(stream.streamUrl, stream.userAgent)
                    ?: error("Could not reach the audio server. Check your connection.")
                directResp.use { resp ->
                    if (!resp.isSuccessful) {
                        error(
                            "Audio server refused the download (${describeHttpFailure(resp.code)}). " +
                                "Try another result — this song's audio may be region-locked."
                        )
                    }
                    val body = resp.body ?: error("Empty response body")
                    val expected = body.contentLength().takeIf { it > 0L } ?: stream.contentLength
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        val buf = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            downloaded += read
                            if (expected > 0L) {
                                onPercent(((downloaded * 100L) / expected).toInt().coerceIn(1, 100))
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Multi-tier Android 8–16 local storage publisher:
     * 1. Android 10+ MediaStore.Audio.Media (`Music/NeoPlayer/`) for standard audio containers (`.m4a`, `.mp3`).
     * 2. Android 10+ MediaStore.Downloads (`Download/NeoPlayer/`) if OEM MediaStore.Audio rejects `.webm` MIME.
     * 3. App-accessible Music directory fallback (`getExternalFilesDir(MUSIC)/NeoPlayer/`) so saving NEVER fails!
     */
    private suspend fun publishAudioFileToPublicMusicFolder(
        sourceTempFile: File,
        displayName: String,
        mimeType: String,
        extension: String,
        title: String,
        artist: String,
        album: String,
        year: Int,
        trackNumber: Int,
        durationMs: Long
    ): Pair<Uri, String> {
        val resolver = context.contentResolver
        val fileBytes = sourceTempFile.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Tier A: Public Music/NeoPlayer via MediaStore.Audio.Media (for m4a / mp3 / ogg / flac)
            val safeAudioMime = when (extension.lowercase(Locale.ROOT)) {
                "m4a", "mp4" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                else -> null
            }

            if (safeAudioMime != null) {
                val mediaStoreSaved = runCatching {
                    val relativePath = "${Environment.DIRECTORY_MUSIC}/NeoPlayer"
                    // Remove any existing row with the exact same display name owned by our app so re-downloads succeed cleanly
                    runCatching {
                        resolver.delete(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                            arrayOf(displayName)
                        )
                    }
                    val uniqueName = displayName
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, uniqueName)
                        put(MediaStore.Audio.Media.MIME_TYPE, safeAudioMime)
                        put(MediaStore.Audio.Media.TITLE, title)
                        put(MediaStore.Audio.Media.ARTIST, artist)
                        put(MediaStore.Audio.Media.ALBUM, album)
                        if (year > 0) put(MediaStore.Audio.Media.YEAR, year)
                        if (trackNumber > 0) put(MediaStore.Audio.Media.TRACK, trackNumber)
                        if (durationMs > 0L) put(MediaStore.Audio.Media.DURATION, durationMs)
                        if (fileBytes > 0L) put(MediaStore.Audio.Media.SIZE, fileBytes)
                        put(MediaStore.Audio.Media.IS_MUSIC, 1)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values)
                        ?: run {
                            // Deduplicate filename if another app owns a file with the same name
                            val altName = displayName.substringBeforeLast('.') +
                                " (${System.currentTimeMillis() % 1000})." +
                                displayName.substringAfterLast('.')
                            values.put(MediaStore.Audio.Media.DISPLAY_NAME, altName)
                            resolver.insert(collection, values)
                        } ?: error("MediaStore.Audio insert returned null")

                    resolver.openOutputStream(itemUri)?.use { out ->
                        sourceTempFile.inputStream().use { it.copyTo(out) }
                    } ?: error("MediaStore.Audio openOutputStream returned null")

                    val publishValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    resolver.update(itemUri, publishValues, null, null)
                    itemUri to "/storage/emulated/0/$relativePath/$uniqueName"
                }.getOrNull()

                if (mediaStoreSaved != null) return mediaStoreSaved
            }

            // Tier B: Public Download/NeoPlayer via MediaStore.Downloads (accepts ALL extensions including .webm!)
            val downloadsSaved = runCatching {
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/NeoPlayer"
                val dlValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val dlCollection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val dlUri = resolver.insert(dlCollection, dlValues)
                    ?: error("MediaStore.Downloads insert returned null")
                resolver.openOutputStream(dlUri)?.use { out ->
                    sourceTempFile.inputStream().use { it.copyTo(out) }
                } ?: error("MediaStore.Downloads openOutputStream returned null")
                val publish = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(dlUri, publish, null, null)
                dlUri to "/storage/emulated/0/$relativePath/$displayName"
            }.getOrNull()

            if (downloadsSaved != null) return downloadsSaved
        }

        // Tier C: Direct Music folder (< Android 10) or App External Music folder fallback
        val targetDir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NeoPlayer")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "NeoPlayer")
        }.apply { mkdirs() }

        val destFile = File(targetDir, displayName)
        sourceTempFile.copyTo(destFile, overwrite = true)

        val scannedUri = runCatching {
            suspendCancellableCoroutine<Uri?> { cont ->
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(mimeType)
                ) { _, uri ->
                    if (cont.isActive) cont.resume(uri)
                }
            }
        }.getOrNull()

        return (scannedUri ?: Uri.fromFile(destFile)) to destFile.absolutePath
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
