package com.neoplayer.app.data.media

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException

enum class TagCatalogProvider(val label: String) { APPLE("Apple Music"), DEEZER("Deezer") }
enum class CatalogFailureKind { UNREACHABLE, TIMEOUT, RATE_LIMITED, HTTP, INVALID_RESPONSE, UNEXPECTED }

data class CatalogFailure(
    val provider: TagCatalogProvider,
    val kind: CatalogFailureKind,
    val httpCode: Int? = null
) {
    // Never expose exception text, query strings, response bodies or URLs in user-facing errors.
    val message: String get() = when (kind) {
        CatalogFailureKind.UNREACHABLE -> "${provider.label} catalogue is unreachable. Check your connection and retry."
        CatalogFailureKind.TIMEOUT -> "${provider.label} catalogue timed out. Please retry."
        CatalogFailureKind.RATE_LIMITED -> "${provider.label} catalogue is rate-limited. Wait a minute before retrying."
        CatalogFailureKind.HTTP -> "${provider.label} catalogue refused the request (HTTP $httpCode). Please retry later."
        CatalogFailureKind.INVALID_RESPONSE -> "${provider.label} catalogue returned an unreadable response. Please retry later."
        CatalogFailureKind.UNEXPECTED -> "${provider.label} catalogue search failed. Please retry."
    }
}

data class CandidateSearchReport(
    val candidates: List<SongMatchCandidate>,
    val failures: List<CatalogFailure> = emptyList()
) {
    /** Empty plus failures is NOT evidence that the catalogues have no match. */
    val isComplete: Boolean get() = failures.isEmpty()
    val notice: String? get() = if (isComplete) null else
        (if (candidates.isEmpty()) "Catalogue search incomplete. " else "Showing available matches. ") +
            failures.joinToString(" ") { it.message }
}

interface TagCatalogSource {
    suspend fun apple(query: String): List<ITunesTrackItem>
    suspend fun appleArtistSongs(artistId: Long): List<ITunesTrackItem>
    suspend fun deezer(query: String): List<DeezerTrackItem>
}

/** Monotonic, shared per repository, cancellation-aware pacing: no wall-clock jump or retry burst. */
internal class AppleSearchPacer(
    private val nowMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    private val wait: suspend (Long) -> Unit = { delay(it) },
    private val minGapMs: Long = 3100L
) {
    private val mutex = Mutex()
    private var lastCallMs: Long? = null
    suspend fun <T> call(block: suspend () -> T): T = mutex.withLock {
        lastCallMs?.let { previous ->
            val remaining = minGapMs - (nowMs() - previous)
            if (remaining > 0) wait(remaining)
        }
        lastCallMs = nowMs() // Count failed requests too: throttling is not a reason to burst.
        block()
    }
}

internal class RetrofitTagCatalogSource(
    private val appleApi: ITunesApi,
    private val deezerApi: DeezerApi,
    private val pacer: AppleSearchPacer = AppleSearchPacer()
) : TagCatalogSource {
    override suspend fun apple(query: String): List<ITunesTrackItem> = pacer.call {
        val response = appleApi.searchSongs(query)
        if (response.resultCount != null && response.resultCount != response.results.size) {
            throw JsonDataException("Invalid Apple result count")
        }
        if (response.results.any { it.trackName.isNullOrBlank() || it.artistName.isNullOrBlank() }) {
            throw JsonDataException("Invalid Apple song result")
        }
        response.results
    }

    override suspend fun appleArtistSongs(artistId: Long): List<ITunesTrackItem> = pacer.call {
        require(artistId > 0)
        val response = appleApi.lookupArtistSongs(artistId)
        if (response.resultCount != null && response.resultCount != response.results.size) {
            throw JsonDataException("Invalid Apple lookup count")
        }
        if (response.results.isEmpty()) return@call emptyList()
        val headers = response.results.filter { it.wrapperType == "artist" }
        if (headers.size != 1 || headers.single().artistId != artistId || headers.single().artistName.isNullOrBlank()) {
            throw JsonDataException("Invalid Apple lookup artist")
        }
        val songs = response.results.filter { it.wrapperType != "artist" }
        if (songs.any { it.wrapperType != "track" || it.kind != "song" ||
                it.trackName.isNullOrBlank() || it.artistName.isNullOrBlank() }) {
            throw JsonDataException("Invalid Apple lookup song")
        }
        songs
    }

    override suspend fun deezer(query: String): List<DeezerTrackItem> {
        val response = deezerApi.searchTracks(query)
        if (response.data.any { it.title.isNullOrBlank() || it.artist?.name.isNullOrBlank() }) {
            throw JsonDataException("Invalid Deezer song result")
        }
        return response.data
    }
}

internal data class TagCatalogMatches(
    val apple: List<ITunesTrackItem>,
    val deezer: List<DeezerTrackItem>,
    val failures: List<CatalogFailure>
)

/** No artist-name guessing: require one positive id across every exact-name search hit. */
internal fun selectAppleArtistId(rows: List<ITunesTrackItem>, expectedArtist: String): Long? {
    val artist = expectedArtist.trim()
    if (artist.isBlank() || artist.equals("Unknown Artist", true) || artist.equals("<unknown>", true)) return null
    val ids = rows.filter { it.artistName?.trim()?.equals(artist, ignoreCase = true) == true }
        .map { it.artistId }.distinct()
    return ids.singleOrNull()?.takeIf { it > 0 }
}

/**
 * Apple first, Deezer second, with separate deadlines so a slow primary cannot starve fallback.
 * Preserve earlier successes on a later query failure. No automatic retries of 403/429 responses.
 */
internal class TagCatalogLookup(
    private val source: TagCatalogSource,
    private val appleBudgetMs: Long = 10_000,
    private val deezerBudgetMs: Long = 6_000
) {
    suspend fun search(queries: List<String>, expectedArtist: String? = null): TagCatalogMatches {
        val apple = mutableListOf<ITunesTrackItem>()
        val deezer = mutableListOf<DeezerTrackItem>()
        val failures = mutableListOf<CatalogFailure>()
        val uniqueQueries = queries.map(String::trim).filter(String::isNotEmpty).distinct().take(3)
        if (uniqueQueries.isEmpty()) return TagCatalogMatches(apple, deezer, failures)

        suspend fun runProvider(provider: TagCatalogProvider, budgetMs: Long, call: suspend (String) -> Unit) {
            val completed = withTimeoutOrNull(budgetMs) {
                try {
                    for (query in uniqueQueries) call(query)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    failures += classify(provider, error)
                }
                true
            }
            if (completed == null) failures += CatalogFailure(provider, CatalogFailureKind.TIMEOUT)
        }
        runProvider(TagCatalogProvider.APPLE, appleBudgetMs) { query ->
            // Replace the artist-only slot, never add a fourth request or extend the deadline.
            // Manual searches have no expected artist; ambiguous/missing ids keep text search.
            val artistId = expectedArtist?.takeIf { query.equals(it.trim(), ignoreCase = true) }
                ?.let { selectAppleArtistId(apple, it) }
            apple += if (artistId != null) source.appleArtistSongs(artistId) else source.apple(query)
        }
        runProvider(TagCatalogProvider.DEEZER, deezerBudgetMs) { deezer += source.deezer(it) }
        return TagCatalogMatches(apple.toList(), deezer.toList(), failures.toList())
    }

    companion object {
        internal fun classify(provider: TagCatalogProvider, error: Exception): CatalogFailure {
            val kind = when (error) {
                is HttpException -> if (error.code() == 429) CatalogFailureKind.RATE_LIMITED else CatalogFailureKind.HTTP
                is SocketTimeoutException -> CatalogFailureKind.TIMEOUT
                is JsonDataException, is JsonEncodingException, is EOFException -> CatalogFailureKind.INVALID_RESPONSE
                is IOException -> CatalogFailureKind.UNREACHABLE
                else -> CatalogFailureKind.UNEXPECTED
            }
            return CatalogFailure(provider, kind, (error as? HttpException)?.code())
        }
    }
}
