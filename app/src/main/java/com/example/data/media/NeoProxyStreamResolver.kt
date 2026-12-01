package com.example.data.media

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Resolves YouTube audio that is **proxied through a third-party server** instead of being
 * fetched from `googlevideo.com` directly.
 *
 * Why this exists: `googlevideo.com` signs every URL for one specific client + IP. On mobile
 * networks (carrier NAT, changing IP) or when the URL is a few seconds old, the CDN answers
 * `HTTP 403` / "Access denied by server" — which is exactly the silent playback and download
 * failure users hit. Invidious (`?local=true`) and Piped (`/latest_version`) fetch the audio on
 * their own servers and hand our app plain bytes over HTTPS, so no CDN signature is involved.
 */
object NeoProxyStreamResolver {

    data class ProxyStream(
        val url: String,
        val videoId: String,
        val mimeType: String,
        val extension: String,
        val bitrate: Int,
        val contentLength: Long,
        val durationMs: Long,
        val title: String = "",
        val author: String = "",
        val thumbnailUrl: String = ""
    )

    /**
     * Public Invidious instances that still allow anonymous API access and return
     * instance-proxied (`local=true`) media URLs.
     */
    private val INVIDIOUS_INSTANCES = listOf(
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://invidious.jing.rocks",
        "https://yewtu.be",
        "https://invidious.f5.si"
    )

    /** Piped API instances; their `/latest_version` endpoint proxies the audio bytes. */
    private val PIPED_INSTANCES = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee",
        "https://pipedapi.drgns.space"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Mobile Safari/537.36"

    private val cache = object : LinkedHashMap<String, ProxyStream>(12, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ProxyStream>?) = size > 10
    }

    /** The audio formats we prefer, best first (m4a 128k is universally available). */
    private val preferredItags = listOf(140, 139, 251, 250, 249, 141)

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    /**
     * Finds the first proxy URL that really serves audio bytes for [videoId].
     * Runs on the calling (background) thread; each instance is given a short timeout.
     */
    @Synchronized
    fun resolve(videoId: String): ProxyStream? {
        val cleanId = videoId.trim()
        if (cleanId.length != 11) return null
        synchronized(cache) { cache[cleanId] }?.let { cached ->
            if (bytesAvailable(cached.url)) return cached
            synchronized(cache) { cache.remove(cleanId) }
        }

        resolveViaInvidious(cleanId)?.let { found ->
            synchronized(cache) { cache[cleanId] = found }
            return found
        }
        resolveViaPiped(cleanId)?.let { found ->
            synchronized(cache) { cache[cleanId] = found }
            return found
        }
        return null
    }

    // ---------------------------------------------------------------- Invidious

    private fun resolveViaInvidious(videoId: String): ProxyStream? {
        for (base in INVIDIOUS_INSTANCES) {
            val meta = fetchMeta("$base/api/v1/videos/$videoId?local=true") ?: continue
            val candidate = pickBestFormat(meta, videoId, base, proxied = true) ?: continue
            if (bytesAvailable(candidate.url)) return candidate
        }
        return null
    }

    // ---------------------------------------------------------------- Piped

    private fun resolveViaPiped(videoId: String): ProxyStream? {
        for (base in PIPED_INSTANCES) {
            val meta = fetchMeta("$base/streams/$videoId") ?: continue
            val audioStreams = meta["audioStreams"] as? JsonArray

            // Piped reports whether it proxies media; if so its URLs are already safe.
            val directProxied = audioStreams?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (!url.startsWith(base, ignoreCase = true)) return@mapNotNull null
                val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
                val clen = obj["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L
                val isMp4 = mime.contains("mp4", true)
                ProxyStream(
                    url = url,
                    videoId = videoId,
                    mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                    extension = if (isMp4) "m4a" else "webm",
                    bitrate = bitrate,
                    contentLength = clen,
                    durationMs = (meta["duration"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L,
                    title = meta["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    author = meta["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            }?.sortedByDescending { it.bitrate }

            directProxied?.forEach { stream ->
                if (bytesAvailable(stream.url)) return stream
            }

            // Otherwise ask Piped to stream the audio itself (`/latest_version` proxies bytes).
            for (itag in preferredItags) {
                val url = "$base/latest_version?id=$videoId&itag=$itag"
                if (!bytesAvailable(url)) continue
                val isMp4 = itag == 140 || itag == 139 || itag == 141
                return ProxyStream(
                    url = url,
                    videoId = videoId,
                    mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                    extension = if (isMp4) "m4a" else "webm",
                    bitrate = if (isMp4) 128_000 else 160_000,
                    contentLength = 0L,
                    durationMs = (meta["duration"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L,
                    title = meta["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    author = meta["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            }
        }
        return null
    }

    // ---------------------------------------------------------------- helpers

    private fun fetchMeta(url: String): JsonObject? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .header("Accept-Encoding", "identity")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
        }
    }.getOrNull()

    private fun pickBestFormat(meta: JsonObject, videoId: String, base: String, proxied: Boolean): ProxyStream? {
        val formats = meta["adaptiveFormats"] as? JsonArray ?: return null
        val audio = formats.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!type.startsWith("audio/")) return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            // With local=true Invidious routes media through itself; anything else still points at
            // googlevideo and would keep the 403 problem, so skip it.
            if (proxied && !url.startsWith(base, ignoreCase = true)) return@mapNotNull null
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val clen = obj["clen"]?.jsonPrimitive?.longOrNull ?: 0L
            val isMp4 = type.startsWith("audio/mp4")
            ProxyStream(
                url = url,
                videoId = videoId,
                mimeType = if (isMp4) "audio/mp4" else "audio/webm",
                extension = if (isMp4) "m4a" else "webm",
                bitrate = bitrate,
                contentLength = clen,
                durationMs = 0L,
                title = meta["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                author = meta["author"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            )
        }.sortedWith(compareByDescending<ProxyStream> {
            it.mimeType == "audio/mp4"
        }.thenByDescending { it.bitrate })
        return audio.firstOrNull()
    }

    /** Cheap byte probe: a proxy that cannot serve audio must never be handed to ExoPlayer. */
    fun bytesAvailable(url: String): Boolean = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-2047")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use false
            val body = resp.body ?: return@use false
            val buf = ByteArray(64)
            body.byteStream().read(buf) > 0
        }
    }.getOrDefault(false)
}
