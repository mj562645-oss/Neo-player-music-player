package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.ListeningStatsEntity
import com.neoplayer.app.data.local.TrackEntity
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal data class NeoIntHttpResponse(val statusCode: Int, val body: String?)

internal fun interface NeoIntHttpTransport {
    suspend fun post(url: String, body: String): NeoIntHttpResponse
}

private class OkHttpNeoIntTransport : NeoIntHttpTransport {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun post(url: String, body: String): NeoIntHttpResponse {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val call = client.newCall(request)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: okhttp3.Response) {
                    val result = try {
                        response.use { NeoIntHttpResponse(it.code, readBoundedBody(it.body)) }
                    } catch (e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                        return
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            })
        }
    }

    private fun readBoundedBody(body: okhttp3.ResponseBody?): String? {
        body ?: return null
        if (body.contentLength() > MAX_RESPONSE_BYTES) return null
        val source = body.source()
        val buffer = Buffer()
        var total = 0L
        while (total <= MAX_RESPONSE_BYTES) {
            val read = source.read(buffer, minOf(8_192L, MAX_RESPONSE_BYTES + 1 - total))
            if (read == -1L) break
            total += read
        }
        return if (total > MAX_RESPONSE_BYTES) null else buffer.readUtf8()
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        const val MAX_RESPONSE_BYTES = 256 * 1024L
    }
}

/**
 * Adapter for Neo-int's POST /api/playlists/generate contract.
 * The provider key remains on Neo-int; this client sends no credentials or request logs.
 */
internal class NeoIntBackendProvider(
    baseUrl: String,
    private val transport: NeoIntHttpTransport = OkHttpNeoIntTransport()
) : ConnectedPlaylistIntelligenceProvider {
    private val endpoint = playlistEndpoint(baseUrl)
    private val taggingEndpoint = taggingEndpoint(baseUrl)
    override val isConfigured: Boolean get() = endpoint != null
    val taggingIsConfigured: Boolean get() = taggingEndpoint != null

    suspend fun identifyTagging(track: TrackEntity): ConnectedTaggingResult {
        val url = taggingEndpoint
            ?: return ConnectedTaggingResult.Unavailable("HTTPS endpoint is not configured")
        val filename = track.currentFileName.takeIf { it.isNotBlank() }
            ?: track.originalFileName.takeIf { it.isNotBlank() }
            ?: track.title
        val payload = JSONObject()
            .put("filename", filename.take(MAX_FIELD_LENGTH))
            .put("embeddedTitle", track.title.take(MAX_FIELD_LENGTH))
            .put("embeddedArtist", track.artist.take(MAX_FIELD_LENGTH))
            .put("embeddedAlbum", track.album.take(MAX_FIELD_LENGTH))
            .put("embeddedGenre", track.genre.take(MAX_FIELD_LENGTH))
            .put("embeddedYear", track.year.coerceIn(0, 2030))
            .put("embeddedTrackNumber", track.trackNumber.coerceIn(0, 200))
            .put("durationSeconds", (track.durationMs / 1000).coerceIn(0, 7200))
            .put("isrc", "")
            .put("audioFeatures", JSONObject())
            .put("libraryContext", JSONArray())

        return try {
            val response = transport.post(url, payload.toString())
            if (response.statusCode == 429) {
                return ConnectedTaggingResult.Unavailable("Neo-int is rate limited (HTTP 429)")
            }
            if (response.statusCode == 503) {
                return ConnectedTaggingResult.Unavailable("Neo-int tagging is unavailable (HTTP 503)")
            }
            if (response.statusCode !in 200..299) {
                return ConnectedTaggingResult.Unavailable("Neo-int tagging returned HTTP ${response.statusCode}")
            }
            parseTaggingResponse(response.body)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ConnectedTaggingResult.Unavailable("Neo-int could not be reached")
        }
    }

    override suspend fun generate(
        request: PlaylistRequest,
        input: IntelligenceInput
    ): ConnectedPlaylistResult {
        val url = endpoint ?: return ConnectedPlaylistResult.Unavailable("HTTPS endpoint is not configured")
        if (request.kind != "prompt") {
            return ConnectedPlaylistResult.Unavailable("Connected generation is limited to prompted previews")
        }
        if (request.issues.any { !it.startsWith("Not understood:") }) {
            return ConnectedPlaylistResult.Unavailable("Prompt filters are invalid")
        }

        val candidates = OfflineNeoIntelligence.generate(
            request.copy(issues = emptyList(), limit = MAX_LIBRARY_TRACKS),
            input
        ).map { it.track }.distinctBy { it.id }.take(MAX_LIBRARY_TRACKS)
        if (candidates.isEmpty()) {
            return ConnectedPlaylistResult.Unavailable("No accessible local tracks match the supported filters")
        }

        val payload = buildRequestJson(request, input, candidates).toString()
        return try {
            val response = transport.post(url, payload)
            if (response.statusCode !in 200..299) {
                val reason = when (response.statusCode) {
                    429 -> "Neo-int is rate limited (HTTP 429)"
                    503 -> "Neo-int is unavailable (HTTP 503)"
                    else -> "Neo-int returned HTTP ${response.statusCode}"
                }
                return ConnectedPlaylistResult.Unavailable(reason)
            }
            parseResponse(response.body)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ConnectedPlaylistResult.Unavailable("Neo-int could not be reached")
        }
    }

    private fun buildRequestJson(
        request: PlaylistRequest,
        input: IntelligenceInput,
        candidates: List<TrackEntity>
    ): JSONObject {
        val stats = input.stats.associateBy { it.trackId }
        val trackSummary = JSONArray()
        candidates.forEach { track ->
            val stat = stats[track.id]
            trackSummary.put(
                JSONObject()
                    .put("id", track.id.toString())
                    .put("title", track.title.take(MAX_FIELD_LENGTH))
                    .put("artist", track.artist.take(MAX_FIELD_LENGTH))
                    .put("album", track.album.take(MAX_FIELD_LENGTH))
                    .put("genre", track.genre.take(MAX_FIELD_LENGTH))
                    .put("mood", track.moodTag.take(MAX_FIELD_LENGTH))
                    .put("situation", track.situationTag.take(MAX_FIELD_LENGTH))
                    .put("favorite", track.isFavourite)
                    .put("playCount", track.playCount.coerceAtLeast(0))
                    .put("plays", stat?.plays?.coerceAtLeast(0) ?: 0)
                    .put("completions", stat?.completions?.coerceAtLeast(0) ?: 0)
                    .put("skips", stat?.skips?.coerceAtLeast(0) ?: 0)
                    .put("replays", stat?.replays?.coerceAtLeast(0) ?: 0)
            )
        }

        val tasteProfile = JSONObject()
            .put("favoriteArtists", topValues(candidates, stats, TrackEntity::artist))
            .put("favoriteGenres", topValues(candidates, stats, TrackEntity::genre))
            .put("measuredCompletions", candidates.sumOf { stats[it.id]?.completions?.coerceAtLeast(0) ?: 0 })
            .put("measuredSkips", candidates.sumOf { stats[it.id]?.skips?.coerceAtLeast(0) ?: 0 })
            .put("favoriteTrackCount", candidates.count { it.isFavourite })

        return JSONObject()
            .put("prompt", request.prompt.take(MAX_PROMPT_LENGTH))
            .put("libraryTracks", trackSummary)
            .put("tasteProfile", tasteProfile)
            .put("maxTracks", request.limit.coerceIn(3, MAX_RECOMMENDED_TRACKS))
    }

    private fun topValues(
        tracks: List<TrackEntity>,
        stats: Map<Long, ListeningStatsEntity>,
        value: (TrackEntity) -> String
    ): JSONArray {
        val ranked = tracks.asSequence()
            .filter { it.isFavourite || (stats[it.id]?.completions ?: 0) > 0 }
            .map { track ->
                val label = value(track).trim()
                val stat = stats[track.id]
                label to ((if (track.isFavourite) 3 else 0) + (stat?.completions ?: 0) + (stat?.replays ?: 0))
            }
            .filter { it.first.isNotBlank() }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, weights) -> weights.sum() }
            .toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            .take(5)
        return JSONArray(ranked.map { it.first })
    }

    private fun parseResponse(body: String?): ConnectedPlaylistResult {
        if (body.isNullOrBlank()) {
            return ConnectedPlaylistResult.Unavailable("Neo-int returned an empty response")
        }
        return try {
            val root = JSONObject(body)
            val titleValue = root.opt("title")
            val descriptionValue = root.opt("description")
            val title = (titleValue as? String)?.trim().orEmpty()
            val description = (descriptionValue as? String)?.trim().orEmpty()
            val intentProfile = root.optJSONObject("intentProfile")
            val recommendations = root.optJSONArray("sequencedTracks")
            if (title.isBlank() || description.isBlank() || intentProfile == null || recommendations == null ||
                title.length > MAX_TITLE_LENGTH || description.length > MAX_DESCRIPTION_LENGTH ||
                !isValidIntentProfile(intentProfile) || recommendations.length() > MAX_RECOMMENDED_TRACKS
            ) {
                return ConnectedPlaylistResult.Unavailable("Neo-int returned an invalid playlist response")
            }
            val mapped = (0 until recommendations.length()).map { index ->
                val item = recommendations.optJSONObject(index)
                    ?: return ConnectedPlaylistResult.Unavailable("Neo-int returned an invalid track recommendation")
                val id = (item.opt("trackId") as? String)?.trim().orEmpty()
                val score = item.opt("matchScore")
                val reason = (item.opt("transitionReason") as? String)?.trim().orEmpty()
                if (id.isBlank() || !id.all { it in '0'..'9' } ||
                    score !is Number || !score.toDouble().isFinite() ||
                    score.toDouble() !in 0.0..100.0 ||
                    score.toDouble() != score.toInt().toDouble() || reason.isBlank() ||
                    id.toLongOrNull() == null
                ) {
                    return ConnectedPlaylistResult.Unavailable("Neo-int returned an invalid track recommendation")
                }
                ConnectedTrackRecommendation(id, score.toInt(), reason.take(MAX_FIELD_LENGTH))
            }
            ConnectedPlaylistResult.Success(ConnectedPlaylistResponse(title, description, mapped))
        } catch (_: Exception) {
            ConnectedPlaylistResult.Unavailable("Neo-int returned malformed JSON")
        }
    }

    private fun parseTaggingResponse(body: String?): ConnectedTaggingResult {
        if (body.isNullOrBlank()) {
            return ConnectedTaggingResult.Unavailable("Neo-int returned an empty tagging response")
        }
        return try {
            val root = JSONObject(body)
            val result = root.optJSONObject("result") ?: root
            val suggested = result.optJSONObject("suggested")
                ?: return ConnectedTaggingResult.Unavailable("Neo-int returned an invalid tagging response")
            val provenance = result.optJSONObject("provenance") ?: JSONObject()
            val confidence = result.optJSONObject("confidence") ?: JSONObject()
            val reasoningArray = result.optJSONArray("reasoning") ?: JSONArray()
            val reasoning = (0 until reasoningArray.length()).mapNotNull { index ->
                (reasoningArray.opt(index) as? String)?.trim()?.take(MAX_FIELD_LENGTH)
                    ?.takeIf { it.isNotEmpty() }
            }.take(8)
            val title = (suggested.opt("title") as? String)?.trim().orEmpty()
            val artist = (suggested.opt("artist") as? String)?.trim().orEmpty()
            val album = (suggested.opt("album") as? String)?.trim().orEmpty()
            val genre = (suggested.opt("genre") as? String)?.trim().orEmpty()
            if (title.isBlank() || artist.isBlank()) {
                return ConnectedTaggingResult.Unavailable("Neo-int returned no usable title or artist")
            }
            val featuredArray = suggested.optJSONArray("featuredArtists") ?: JSONArray()
            val featured = (0 until featuredArray.length()).mapNotNull {
                (featuredArray.opt(it) as? String)?.trim()?.takeIf { value -> value.isNotEmpty() }
            }.take(8)
            val yearValue = suggested.opt("year")
            val trackNumberValue = suggested.opt("trackNumber")
            val confidenceValue = confidence.opt("overall")
            val overall = confidenceValue.toBoundedConfidence()
            val suggestion = ConnectedTaggingSuggestion(
                title = title.take(MAX_FIELD_LENGTH),
                artist = artist.take(MAX_FIELD_LENGTH),
                featuredArtists = featured,
                albumArtist = (suggested.opt("albumArtist") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                album = album.take(MAX_FIELD_LENGTH),
                releaseType = (suggested.opt("releaseType") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                genre = genre.take(MAX_FIELD_LENGTH),
                subgenre = (suggested.opt("subgenre") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                year = yearValue.toValidatedInt(1900, 2030),
                trackNumber = trackNumberValue.toValidatedInt(1, 200),
                versionType = (suggested.opt("versionType") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                explicitStatus = (suggested.opt("explicitStatus") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                isrc = (suggested.opt("isrc") as? String)?.trim()?.take(32).orEmpty(),
                mood = (suggested.opt("mood") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                coverArtUrl = (suggested.opt("coverArtUrl") as? String)
                    ?.takeIf(::isSafeCoverUrl)
                    ?.take(MAX_FIELD_LENGTH),
                titleVerified = provenance.optString("title") == "verified",
                artistVerified = provenance.optString("artist") == "verified",
                albumVerified = provenance.optString("album") == "verified",
                genreVerified = provenance.optString("genre") == "verified",
                yearVerified = provenance.optString("year") == "verified",
                trackNumberVerified = provenance.optString("trackNumber") == "verified",
                overallConfidence = overall,
                filenameSignal = confidence.opt("filenameSignal").toBoundedConfidence(),
                metadataSignal = confidence.opt("metadataSignal").toBoundedConfidence(),
                databaseSignal = confidence.opt("databaseSignal").toBoundedConfidence(),
                acousticSignal = confidence.opt("acousticSignal").toBoundedConfidence(),
                reasoning = reasoning,
                duplicateWarning = (result.opt("duplicateWarning") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                musicBrainzStatus = (root.opt("musicBrainzStatus") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty(),
                musicBrainzQuery = (root.opt("musicBrainzQuery") as? String)?.trim()?.take(MAX_FIELD_LENGTH).orEmpty()
            )
            ConnectedTaggingResult.Success(suggestion)
        } catch (_: Exception) {
            ConnectedTaggingResult.Unavailable("Neo-int returned malformed tagging JSON")
        }
    }

    private fun isValidIntentProfile(profile: JSONObject): Boolean {
        fun hasStringArray(name: String): Boolean {
            val array = profile.optJSONArray(name) ?: return false
            return (0 until array.length()).all { array.opt(it) is String }
        }
        fun boundedNumber(name: String): Double? =
            (profile.opt(name) as? Number)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..1.0 }
        fun isInteger(name: String): Boolean {
            val value = profile.opt(name) as? Number ?: return false
            val number = value.toDouble()
            return number.isFinite() && number >= Int.MIN_VALUE && number <= Int.MAX_VALUE &&
                number == value.toInt().toDouble()
        }
        val bpmMin = (profile.opt("bpmMin") as? Number)?.toInt()
        val bpmMax = (profile.opt("bpmMax") as? Number)?.toInt()
        val energyMin = boundedNumber("energyMin")
        val energyMax = boundedNumber("energyMax")
        return hasStringArray("moods") && hasStringArray("genres") &&
            isInteger("bpmMin") && isInteger("bpmMax") && bpmMin != null && bpmMax != null &&
            bpmMin in 0..400 && bpmMax in 0..400 &&
            bpmMin <= bpmMax &&
            energyMin != null && energyMax != null && energyMin <= energyMax &&
            boundedNumber("valenceTarget") != null &&
            profile.optString("arcStrategy") in setOf("steady", "ascending", "descending", "wave") &&
            profile.opt("tasteWeightNote") is String
    }

    companion object {
        private const val MAX_LIBRARY_TRACKS = 80
        private const val MAX_RECOMMENDED_TRACKS = 20
        private const val MAX_PROMPT_LENGTH = 500
        private const val MAX_FIELD_LENGTH = 500
        private const val MAX_TITLE_LENGTH = 200
        private const val MAX_DESCRIPTION_LENGTH = 2_000

        fun isSecureHttpsBaseUrl(baseUrl: String): Boolean = playlistEndpoint(baseUrl) != null

        private fun playlistEndpoint(baseUrl: String): String? {
            val parsed = baseUrl.trim().toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "https" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
                parsed.query != null || parsed.fragment != null
            ) return null
            return parsed.newBuilder()
                .addPathSegments("api/playlists/generate")
                .build()
                .toString()
        }

        private fun taggingEndpoint(baseUrl: String): String? {
            val parsed = baseUrl.trim().toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "https" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
                parsed.query != null || parsed.fragment != null
            ) return null
            return parsed.newBuilder()
                .addPathSegments("api/tagging/identify")
                .build()
                .toString()
        }

        private fun isSafeCoverUrl(value: String): Boolean =
            runCatching {
                val url = value.toHttpUrlOrNull()
                url != null && url.scheme == "https" &&
                    url.host.equals("coverartarchive.org", ignoreCase = true)
            }.getOrDefault(false)
    }
}

private fun Any?.toBoundedConfidence(): Int =
    (this as? Number)?.toInt()?.coerceIn(0, 100) ?: 0

private fun Any?.toValidatedInt(min: Int, max: Int): Int =
    (this as? Number)?.toInt()?.takeIf { it in min..max } ?: 0
