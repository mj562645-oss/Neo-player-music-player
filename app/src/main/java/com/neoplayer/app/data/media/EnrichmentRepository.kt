package com.neoplayer.app.data.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.neoplayer.app.MainActivity
import com.neoplayer.app.R
import com.neoplayer.app.data.local.ArtistDao
import com.neoplayer.app.data.local.ArtistRadarDao
import com.neoplayer.app.data.local.ArtistRadarEntity
import com.neoplayer.app.data.local.ListeningHistoryDao
import com.neoplayer.app.data.local.LyricsDao
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.PlaylistDao
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.PlaylistTrackCrossRef
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class LrcLibResponse(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerTracksResponse(
    val data: List<DeezerTrackItem>
)

@JsonClass(generateAdapter = true)
data class DeezerTrackItem(
    val id: Long = 0,
    val title: String? = null,
    val duration: Int = 0,
    val bpm: Float? = null,
    val preview: String? = null,
    @Json(name = "track_position") val trackPosition: Int? = null,
    val artist: DeezerArtist? = null,
    val album: DeezerAlbum? = null,
    @Json(name = "release_date") val releaseDate: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerArtistSearchResponse(
    val data: List<DeezerArtist> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerArtist(
    val id: Long = 0,
    val name: String? = null,
    @Json(name = "picture_medium") val pictureMedium: String? = null,
    @Json(name = "picture_big") val pictureBig: String? = null,
    @Json(name = "picture_xl") val pictureXl: String? = null,
    @Json(name = "nb_album") val albumCount: Int? = null,
    @Json(name = "nb_fan") val fanCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class DeezerAlbumsResponse(
    val data: List<DeezerAlbum> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerAlbum(
    val id: Long = 0,
    val title: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_xl") val coverXl: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "record_type") val recordType: String? = null,
    val artist: DeezerArtist? = null
)

interface LrcLibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null
    ): LrcLibResponse

    @GET("api/search")
    suspend fun searchLyrics(@Query("q") query: String): List<LrcLibResponse>
}


/**
 * Apple's public iTunes Search catalogue - the metadata behind Apple Music.
 *
 * It is the primary tag source: key-free, no account, and it answers with the fields a tag fixer
 * actually needs (title, artist, album, track number, year, genre, 600x600 artwork). Previews are
 * here too, but Neo never treats them as playable: 30-second previews are for album and artist
 * discovery, and tags are what this is for.
 */
interface ITunesApi {
    /** `media=music` + `entity=song` is what brings back tracks rather than apps or podcasts. */
    @GET("search")
    suspend fun searchSongs(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 25
    ): ITunesSearchResponse

    /** Resolve songs through a provider-returned artist id when text search misses recordings. */
    @GET("lookup")
    suspend fun lookupArtistSongs(
        @Query("id") artistId: Long,
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 200,
        @Query("explicit") explicit: String = "yes"
    ): ITunesSearchResponse
}

@JsonClass(generateAdapter = true)
data class ITunesSearchResponse(
    @Json(name = "results") val results: List<ITunesTrackItem>,
    @Json(name = "resultCount") val resultCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class ITunesTrackItem(
    @Json(name = "trackId") val trackId: Long? = null,
    @Json(name = "trackName") val trackName: String? = null,
    @Json(name = "artistName") val artistName: String? = null,
    @Json(name = "collectionName") val collectionName: String? = null,
    @Json(name = "artistId") val artistId: Long? = null,
    @Json(name = "trackNumber") val trackNumber: Int? = null,
    @Json(name = "releaseDate") val releaseDate: String? = null,
    @Json(name = "primaryGenreName") val primaryGenreName: String? = null,
    @Json(name = "trackTimeMillis") val trackTimeMillis: Long? = null,
    @Json(name = "artworkUrl100") val artworkUrl100: String? = null,
    @Json(name = "wrapperType") val wrapperType: String? = null,
    @Json(name = "kind") val kind: String? = null
)

interface DeezerApi {
    @GET("chart/0/tracks")
    suspend fun getGlobalChart(@Query("limit") limit: Int = 20): DeezerTracksResponse

    @GET("search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 25
    ): DeezerTracksResponse

    @GET("track/{id}")
    suspend fun getTrackDetails(@Path("id") trackId: Long): DeezerTrackItem

    @GET("search/artist")
    suspend fun searchArtists(
        @Query("q") query: String,
        @Query("limit") limit: Int = 5
    ): DeezerArtistSearchResponse

    @GET("artist/{id}/albums")
    suspend fun getArtistAlbums(
        @Path("id") artistId: Long,
        @Query("limit") limit: Int = 35
    ): DeezerAlbumsResponse

    @GET("search/album")
    suspend fun searchAlbums(
        @Query("q") query: String,
        @Query("limit") limit: Int = 10
    ): DeezerAlbumsResponse

    @GET("album/{id}/tracks")
    suspend fun getAlbumTracks(
        @Path("id") albumId: Long,
        @Query("limit") limit: Int = 50
    ): DeezerTracksResponse

    @GET("artist/{id}/top")
    suspend fun getArtistTop(
        @Path("id") artistId: Long,
        @Query("limit") limit: Int = 5
    ): DeezerTracksResponse
}

data class SongMatchCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val durationMs: Long,
    val artworkUrl: String?,
    val provider: String,
    val durationDeltaSec: Int,
    val deezerTrackId: Long? = null,
    val deezerArtistId: Long? = null,
    /** Apple's catalogue id, when this candidate came from Apple Music. */
    val appleTrackId: Long? = null,
    val artistPictureUrl: String? = null,
    /** 0..100 confidence that this candidate really is the user's file, from title/artist/duration. */
    val matchScore: Int = 0,
    /** True only when the title itself matches strongly (>= 80). */
    val titleMatches: Boolean = false
)

data class ArtistDiscographyRelease(
    val id: String,
    val title: String,
    val artistName: String,
    val releaseDate: String,
    val year: Int,
    val recordType: String,
    val artworkUrl: String?,
    val inLibrary: Boolean,
    val isRecentRelease: Boolean
)

data class DiscographyRemoteTrack(
    val id: String,
    val trackNumber: Int,
    val title: String,
    val artistName: String,
    val albumTitle: String,
    val year: Int,
    val durationMs: Long,
    val artworkUrl: String?,
    val previewUrl: String? = null,
    val localTrack: TrackEntity? = null
)

data class ArtistProfileDetails(
    val artistName: String,
    val portraitUri: String?,
    val bioSummary: String,
    val fanCount: Int,
    val releases: List<ArtistDiscographyRelease>
)

/** A plain-language "this song is…" description, sourced from Apple Music's release data. */
data class SongDescription(
    val album: String = "",
    val artist: String = "",
    val year: Int = 0,
    val genre: String = "",
    val sourceLabel: String = "Apple Music"
) {
    /** True when nothing worth describing was found, so the UI can stay quiet. */
    val isEmpty: Boolean
        get() = album.isBlank() && artist.isBlank() && year <= 0 && genre.isBlank()

    /** Fills the gaps in one side with the other, so a Deezer match plus local tags still reads. */
    fun mergedWith(other: SongDescription): SongDescription = SongDescription(
        album = album.ifBlank { other.album },
        artist = artist.ifBlank { other.artist },
        year = if (year > 0) year else other.year,
        genre = genre.ifBlank { other.genre },
        sourceLabel = if (other.isEmpty) sourceLabel else other.sourceLabel
    )

    /**
     * "Album · Artist · 1977 · Gospel". Deliberately short and artless: the user asked for a line
     * that tells them what the song is, not a paragraph.
     */
    fun describe(): String = listOf(album, artist, year.takeIf { it > 0 }?.toString().orEmpty(), genre)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
}

data class EnrichmentDiff(
    val trackId: Long,
    val suggestedTitle: String,
    val suggestedArtist: String,
    val suggestedAlbum: String,
    val suggestedAlbumArtist: String = "",
    val suggestedGenre: String,
    val suggestedYear: Int,
    val suggestedTrackNumber: Int,
    val suggestedArtworkUri: String?,
    val suggestedPlainLyrics: String?,
    val suggestedSyncedLrc: String?,
    val sourceLabel: String,
    /** Confidence (0..100) that the suggested match really is this file. */
    val matchScore: Int = 0,
    /** Artist the match is NOT certain about; shown as a warning instead of silently applied. */
    val artistChanged: Boolean = false,
    /** True when the title was verified, so only "safe" fields may be rewritten. */
    val titleVerified: Boolean = false,
    val albumArtistVerified: Boolean = false,
    val genreVerified: Boolean = false,
    val yearVerified: Boolean = false,
    val trackNumberVerified: Boolean = false,
    val suggestedMood: String = "",
    val reasoning: List<String> = emptyList(),
    val duplicateWarning: String = ""
)

class EnrichmentRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao,
    private val artistDao: ArtistDao,
    private val radarDao: ArtistRadarDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: ListeningHistoryDao,
    private val tagEditor: TagEditorRepository,
    private val scanner: MediaStoreScanner,
    catalogSource: TagCatalogSource? = null,
    private val connectedTaggingProvider: NeoIntBackendProvider? = null,
    private val hasConnectedTaggingConsent: suspend () -> Boolean = { false }
) {
    companion object {
        const val CHANNEL_ARTIST_RADAR = "neo_artist_radar_alerts"
        private const val RADAR_NOTIF_ID = 7400

        /** Minimum confidence before a candidate may change a file's identity at all. */
        const val MIN_TRUST_SCORE = 62

        /**
         * Decides whether a catalogue hit is trustworthy enough to rewrite a song's identity.
         *
         * The title must corroborate (token overlap >= 0.8) and the weighted score must clear
         * [MIN_TRUST_SCORE]. Anything below that is still shown to the user as a suggestion but is
         * never applied silently — that is what kept renaming "I'm Upset" into a different artist's
         * track.
         */
        fun isTrustedMatch(candidate: SongMatchCandidate): Boolean =
            candidate.titleMatches && candidate.matchScore >= MIN_TRUST_SCORE

        /**
         * Deezer does not return a genre on track search, so derive the best available label from the
         * release name and title. This is deliberately conservative — an honest bucket beats a guess.
         */
        fun inferGenreFromRelease(title: String, album: String): String {
            val probe = "${title.lowercase(Locale.ROOT)} ${album.lowercase(Locale.ROOT)}"
            return when {
                Regex("\\b(gospel|worship|praise|hymn)\\b").containsMatchIn(probe) -> "Gospel"
                Regex("\\b(soul|rnb|r&b|neo soul)\\b").containsMatchIn(probe) -> "R&B/Soul"
                Regex("\\b(hip[- ]hop|rap|trap|drill)\\b").containsMatchIn(probe) -> "Hip-Hop/Rap"
                Regex("\\b(amapiano|afrobeats|afrobeat|highlife|kwaito)\\b").containsMatchIn(probe) -> "Afrobeats"
                Regex("\\b(reggae|dancehall|ska)\\b").containsMatchIn(probe) -> "Reggae"
                Regex("\\b(house|techno|trance|edm|electronica|dubstep|drum & bass)\\b").containsMatchIn(probe) -> "Dance/Electronic"
                Regex("\\b(jazz|bebop|swing)\\b").containsMatchIn(probe) -> "Jazz"
                Regex("\\b(classical|symphony|concerto|sonata|orchestra)\\b").containsMatchIn(probe) -> "Classical"
                Regex("\\b(rock|metal|punk|grunge|indie)\\b").containsMatchIn(probe) -> "Rock"
                Regex("\\b(country|bluegrass|folk)\\b").containsMatchIn(probe) -> "Country/Folk"
                Regex("\\b(lofi|lo-fi|chill|ambient)\\b").containsMatchIn(probe) -> "Chill/Lo-Fi"
                Regex("\\b(remix|remastered|sped up|slowed)\\b").containsMatchIn(probe) -> "Electronic"
                Regex("\\b(live|acoustic|unplugged)\\b").containsMatchIn(probe) -> "Live/Acoustic"
                Regex("\\b(carol|christmas|xmas)\\b").containsMatchIn(probe) -> "Holiday"
                else -> "Pop"
            }
        }

        /**
         * Builds the descriptive line from whatever is already on the device — used before (and
         * when) the Apple Music lookup has nothing better to say. Local tags stay labelled "Your
         * Tags" so the line never claims an outside source filled it in.
         */
        /**
         * Apple encodes the artwork size in the URL (`.../100x100bb.jpg`). 600 square is what a
         * cover needs to be to embed in a file and still look right on a tablet.
         */
        fun upgradeAppleArtworkUrl(url: String?): String? = url
            ?.replace("100x100bb", "600x600bb")
            ?.replace("60x60bb", "600x600bb")
            ?.replace("30x30bb", "600x600bb")
            ?.replace("http://", "https://")

        fun describeLocalSong(track: TrackEntity): SongDescription = SongDescription(
            album = track.album.takeUnless { it.isBlank() || it.equals("Unknown Album", ignoreCase = true) }.orEmpty(),
            artist = track.artist.takeUnless { it.isBlank() || it.equals("Unknown Artist", ignoreCase = true) }.orEmpty(),
            year = track.year,
            genre = track.genre.takeUnless {
                it.isBlank() || it.equals("Other", ignoreCase = true) || it.equals("Unknown", ignoreCase = true)
            }.orEmpty(),
            sourceLabel = "Your Tags"
        )

        /** Words that carry no identity in a song title and must be ignored when comparing. */
        private val TITLE_NOISE = setOf(
            "the", "a", "an", "and", "of", "feat", "ft", "featuring", "with", "remix", "remaster",
            "remastered", "version", "edit", "original", "mix", "live", "audio", "video", "lyrics",
            "official", "explicit", "clean", "deluxe", "bonus", "track", "mono", "stereo"
        )

        /** Lowercases, strips bracketed qualifiers and punctuation, and drops noise words. */
        fun normaliseForMatch(raw: String): String = raw.lowercase(Locale.ROOT)
            .replace(Regex("""\s*[\(\[].{0,60}[\)\]]"""), " ")
            .replace(Regex("""\s*-\s*.*$"""), " ")
            .replace(Regex("""[^a-z0-9 ]+"""), " ")
            .split(' ')
            .filter { it.isNotBlank() && it !in TITLE_NOISE }
            .joinToString(" ")

        /** Overlap ratio (0..1) between the identity words of two strings. */
        fun tokenOverlap(a: String, b: String): Double {
            val left = normaliseForMatch(a).split(' ').filter { it.isNotBlank() }.toSet()
            val right = normaliseForMatch(b).split(' ').filter { it.isNotBlank() }.toSet()
            if (left.isEmpty() || right.isEmpty()) return 0.0
            val shared = left.intersect(right).size
            return shared.toDouble() / maxOf(left.size, right.size)
        }

        /**
         * Confidence that [candidate] is really the local [track], combining how well the title and
         * artist agree with how close the durations are.
         *
         * The old behaviour took the first search hit and rewrote every field, which is how a
         * song could come back as a completely different artist. Nothing here is applied unless
         * the title itself actually matches.
         */
        fun scoreCandidate(
            requestedTitle: String,
            requestedArtist: String,
            candidate: SongMatchCandidate
        ): Int {
            val titleScore = tokenOverlap(requestedTitle, candidate.title)
            val artistSimilarity = tokenOverlap(requestedArtist, candidate.artist)
            // An identical artist is far stronger evidence than partial word overlap.
            val artistScore = when {
                requestedArtist.isBlank() ||
                    requestedArtist.equals("Unknown Artist", ignoreCase = true) -> 0.5
                requestedArtist.equals(candidate.artist, ignoreCase = true) -> 1.0
                artistSimilarity >= 0.99 -> 1.0
                artistSimilarity >= 0.5 -> 0.8
                artistSimilarity > 0.0 -> 0.5
                else -> 0.0
            }
            val durationScore = when {
                candidate.durationDeltaSec >= 999 -> 0.5
                candidate.durationDeltaSec <= 3 -> 1.0
                candidate.durationDeltaSec <= 10 -> 0.85
                candidate.durationDeltaSec <= 25 -> 0.55
                else -> 0.2
            }
            val weighted = titleScore * 0.55 + artistScore * 0.3 + durationScore * 0.15
            return (weighted * 100).roundToInt().coerceIn(0, 100)
        }

    }

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "NeoPlayerAndroid/2.0")
                .build()
            chain.proceed(req)
        }
        .build()

    private val lrcLib: LrcLibApi = Retrofit.Builder()
        .baseUrl("https://lrclib.net/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(LrcLibApi::class.java)

    private val iTunes: ITunesApi = Retrofit.Builder()
        .baseUrl("https://itunes.apple.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ITunesApi::class.java)

    private val deezer: DeezerApi = Retrofit.Builder()
        .baseUrl("https://api.deezer.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(DeezerApi::class.java)

    private val tagCatalog = TagCatalogLookup(catalogSource ?: RetrofitTagCatalogSource(iTunes, deezer))

    private val enrichedCoverDir = File(context.filesDir, "enriched_covers").apply { mkdirs() }
    private val artistPhotoDir = File(context.filesDir, "artist_photos").apply { mkdirs() }

    /**
     * Song matcher backed by **Apple Music's iTunes catalogue first, Deezer second**.
     *
     * Apple is the primary tag source: its results carry album artist, track number, release year
     * and a real genre, which is what a tag fix is for. Deezer is kept as the second pass so a song
     * Apple does not carry can still be fixed rather than left alone - and because Deezer is where
     * BPM and artist portraits come from.
     *
     * Three targeted requests are merged (title+artist, artist slot, title-only) so singles,
     * remixes and alternate editions show up, then everything is scored and ranked by confidence.
     * The artist slot uses an unambiguous provider-returned artist id when available, otherwise text.
     * `customQuery` runs a manual search instead.
     */
    suspend fun searchTrackCandidates(
        track: TrackEntity,
        customQuery: String? = null
    ): List<SongMatchCandidate> = searchTrackCandidatesReport(track, customQuery).candidates

    /** Includes provider failures, including partial searches; used by all interactive fix flows. */
    suspend fun searchTrackCandidatesReport(
        track: TrackEntity,
        customQuery: String? = null
    ): CandidateSearchReport = withContext(Dispatchers.IO) {
        val manual = customQuery?.trim()?.takeIf { it.isNotBlank() }
        val queries = if (manual != null) {
            listOf(manual)
        } else {
            listOf(
                buildSmartDefaultQuery(track),
                track.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) },
                cleanMessyTag(
                    track.title.takeUnless { it.isBlank() || it.startsWith("Unknown", ignoreCase = true) }
                        ?: track.originalFileName.ifBlank { track.currentFileName }
                )
            ).filterNotNull().map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }
        if (queries.isEmpty()) return@withContext CandidateSearchReport(emptyList())

        val results = mutableListOf<SongMatchCandidate>()
        val seenKeys = hashSetOf<String>()
        val localSec = (track.durationMs / 1000L).toInt()

        val lookup = tagCatalog.search(queries, expectedArtist = if (manual == null) track.artist else null)
        // Merge every Apple query before Deezer so fallback cannot replace a later Apple hit.
        for (it_ in lookup.apple) {
            val title = it_.trackName?.trim().orEmpty()
            val artist = it_.artistName?.trim().orEmpty()
            if (title.isBlank() || artist.isBlank()) continue
            val album = it_.collectionName?.trim().orEmpty().ifBlank { "Single" }
            val year = it_.releaseDate?.take(4)?.toIntOrNull() ?: 0
            val key = "${artist.lowercase(Locale.ROOT)}|${title.lowercase(Locale.ROOT)}|${album.lowercase(Locale.ROOT)}|$year"
            if (!seenKeys.add(key)) continue

            val candMs = it_.trackTimeMillis ?: 0L
            val candSec = (candMs / 1000L).toInt()
            val delta = if (localSec > 0 && candSec > 0) abs(localSec - candSec) else 999
            results.add(
                SongMatchCandidate(
                    id = "ap_${it_.trackId ?: key.hashCode()}",
                    title = title,
                    artist = artist,
                    album = album,
                    albumArtist = artist,
                    // Apple is the one source here that reliably states a genre, so it is handed
                    // straight through instead of being guessed from the release title.
                    genre = it_.primaryGenreName?.takeIf { g -> g.isNotBlank() && g != "Music" }.orEmpty(),
                    year = year,
                    trackNumber = it_.trackNumber ?: 0,
                    durationMs = candMs,
                    artworkUrl = upgradeAppleArtwork(it_.artworkUrl100),
                    provider = "Apple Music",
                    durationDeltaSec = delta,
                    appleTrackId = it_.trackId
                )
            )
        }

        for (dz in lookup.deezer) {
            val title = dz.title?.trim().orEmpty()
            val artist = dz.artist?.name?.trim().orEmpty()
            if (title.isBlank() || artist.isBlank()) continue
            val album = dz.album?.title?.trim().orEmpty().ifBlank { "Single" }
            val year = (dz.releaseDate ?: dz.album?.releaseDate)?.take(4)?.toIntOrNull() ?: 0
            val key = "${artist.lowercase(Locale.ROOT)}|${title.lowercase(Locale.ROOT)}|${album.lowercase(Locale.ROOT)}|$year"
            if (!seenKeys.add(key)) continue

            val candMs = dz.duration * 1000L
            val delta = if (localSec > 0 && dz.duration > 0) abs(localSec - dz.duration) else 999
            val artUrl = (dz.album?.coverXl ?: dz.album?.coverBig ?: dz.album?.coverMedium)?.replace("http://", "https://")
            val artistPic = (dz.artist?.pictureXl ?: dz.artist?.pictureBig ?: dz.artist?.pictureMedium)?.replace("http://", "https://")

            results.add(
                SongMatchCandidate(
                    id = "dz_${dz.id}",
                    title = title,
                    artist = artist,
                    album = album,
                    albumArtist = artist,
                    genre = "",
                    year = year,
                    trackNumber = dz.trackPosition ?: 0,
                    durationMs = candMs,
                    artworkUrl = artUrl,
                    provider = "Deezer",
                    durationDeltaSec = delta,
                    deezerTrackId = dz.id,
                    deezerArtistId = dz.artist?.id,
                    artistPictureUrl = artistPic
                )
            )
        }

        // Score every hit against the file we actually have, then rank by confidence. Duration is
        // only a tiebreaker now: ranking on duration alone is how a completely different song could
        // win and overwrite the title.
        val requestedTitle = buildSmartDefaultQuery(track).let { q ->
            // Prefer the on-disk title for comparison when the tag is missing/garbage.
            if (track.title.isBlank() || track.title.startsWith("Unknown", ignoreCase = true)) {
                track.originalFileName.ifBlank { track.currentFileName }.ifBlank { q }
            } else {
                cleanMessyTag(track.title).ifBlank { track.title }
            }
        }
        val ranked = results
            .map { candidate ->
                val score = scoreCandidate(requestedTitle, track.artist, candidate)
                candidate.copy(
                    matchScore = score,
                    titleMatches = tokenOverlap(requestedTitle, candidate.title) >= 0.8
                )
            }
            .sortedWith(
                compareByDescending<SongMatchCandidate> { it.matchScore }
                    .thenByDescending { it.titleMatches }
                    .thenBy { it.durationDeltaSec }
            )
        CandidateSearchReport(ranked, lookup.failures)
    }

    /**
     * Apple returns artwork at a size encoded in the URL (`.../100x100bb.jpg`). Asking for 600 keeps
     * the cover sharp enough to embed in a file, which is the point of fetching it at all.
     */
    private fun upgradeAppleArtwork(url: String?): String? = upgradeAppleArtworkUrl(url)

    private fun buildSmartDefaultQuery(track: TrackEntity): String {
        val rawTitle = if (track.title.startsWith("Unknown", ignoreCase = true) || track.title.isBlank()) {
            track.originalFileName.ifBlank { track.currentFileName }
        } else track.title
        val cleanTitle = cleanMessyTag(rawTitle)
        val cleanArtist = track.artist.takeUnless {
            it.isBlank() || it.equals("Unknown Artist", ignoreCase = true) || it.equals("<unknown>", ignoreCase = true)
        }?.trim().orEmpty()
        return "$cleanArtist $cleanTitle".trim()
    }

    private fun cleanMessyTag(raw: String): String {
        return raw
            .substringBeforeLast('.')
            .replace("SongsLover.com", "", ignoreCase = true)
            .replace(Regex("^\\d{1,3}[\\s._-]+"), "")
            .replace(Regex("\\((?:official|audio|video|lyrics?|lyric video|visualizer|hd|hq|mp3|320kbps)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[(?:official|audio|video|lyrics?|hd|hq|www\\.[^]]+)[^]]*]", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Applies any selected `SongMatchCandidate` as a COMPLETE real file fix:
     * downloads 600x600 cover art, fetches LRCLIB synced/plain lyrics, classifies Mood & Situation,
     * embeds tags + cover art + LYRICS directly into the audio file, preserves `originalFileName`,
     * and renames the audio file (`Artist - Title.ext`)!
     */
    suspend fun applyCandidateFixToTrack(
        track: TrackEntity,
        candidate: SongMatchCandidate,
        scoped: Boolean = false
    ): TagWriteResult = withContext(Dispatchers.IO) {
        val freshTrack = trackDao.getTrackById(track.id) ?: track

        val downloadedCoverUri = candidate.artworkUrl?.let { url ->
            downloadImageToFile(url, File(enrichedCoverDir, "enrich_${freshTrack.id}_${System.currentTimeMillis()}.jpg"))
        } ?: freshTrack.artworkUri

        val lrcEntity = fetchLyricsByMetadata(
            trackId = freshTrack.id,
            title = candidate.title,
            artist = candidate.artist,
            album = candidate.album
        ) ?: lyricsDao.getLyricsForTrack(freshTrack.id)

        val bpm = candidate.deezerTrackId?.let { dzId ->
            runCatching { deezer.getTrackDetails(dzId).bpm }.getOrNull()
        }

        val trackHistory = runCatching {
            historyDao.getAllHistoryOnce().filter { it.trackId == freshTrack.id }
        }.getOrDefault(emptyList())

        val probe = freshTrack.copy(
            title = candidate.title,
            artist = candidate.artist,
            album = candidate.album,
            genre = candidate.genre.ifBlank { freshTrack.genre }
        )
        val classified = NeoSonicCurator.classifyTrack(
            track = probe,
            lyrics = lrcEntity,
            deezerBpm = bpm,
            extraGenreHint = candidate.genre,
            trackHistory = trackHistory
        )

        if (!candidate.artistPictureUrl.isNullOrBlank()) {
            cacheArtistPortrait(
                artistName = candidate.artist,
                portraitUrl = candidate.artistPictureUrl,
                deezerArtistId = candidate.deezerArtistId ?: 0L
            )
        }

        val req = TagEditRequest(
            trackId = freshTrack.id,
            title = candidate.title,
            artist = candidate.artist,
            album = candidate.album,
            albumArtist = candidate.albumArtist.ifBlank { candidate.artist },
            genre = candidate.genre.ifBlank { freshTrack.genre.ifBlank { "Pop" } },
            year = if (candidate.year > 0) candidate.year else freshTrack.year,
            trackNumber = if (candidate.trackNumber > 0) candidate.trackNumber else freshTrack.trackNumber,
            moodTag = classified.moodTag,
            situationTag = classified.situationTag,
            newArtworkUri = downloadedCoverUri,
            plainLyrics = lrcEntity?.plainLyrics,
            syncedLrc = lrcEntity?.syncedLrc,
            lyricsSource = lrcEntity?.source ?: "LRCLIB",
            renameFile = !scoped
        )

        val writeRes = tagEditor.applyTagEdit(req, writeToAudioFile = true, rebuildCollections = !scoped)
        if (writeRes is TagWriteResult.Success) {
            runCatching { ensureSingleArtistPortrait(writeRes.updatedTrack.artist) }
        }
        writeRes
    }

    /** Re-read only this file; never invokes MediaStore enumeration or a library rescan. */
    internal suspend fun rereadScopedTags(track: TrackEntity): TrackEntity = withContext(Dispatchers.IO) {
        val reader = android.media.MediaMetadataRetriever()
        try {
            reader.setDataSource(context, Uri.parse(track.contentUri))
            fun tag(key: Int, current: String): String = reader.extractMetadata(key)?.trim()?.takeIf { it.isNotBlank() } ?: current.trim()
            val title = tag(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE, track.title).replace(Regex("[_\\s]+"), " ").trim()
            val artist = tag(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST, track.artist).replace(Regex("[_\\s]+"), " ").trim()
            val embedded = if (track.artworkUri.isNullOrBlank()) reader.embeddedPicture?.let { bytes ->
                File(enrichedCoverDir, "embedded_${track.id}.jpg").apply { writeBytes(bytes) }.toURI().toString()
            } else track.artworkUri
            track.copy(title = title, artist = artist,
                album = tag(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM, track.album),
                albumArtist = tag(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST, track.albumArtist),
                genre = tag(android.media.MediaMetadataRetriever.METADATA_KEY_GENRE, track.genre),
                year = reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull() ?: track.year,
                artworkUri = embedded).also { if (it != track) trackDao.updateTrack(it) }
        } finally { reader.release() }
    }

    internal suspend fun refreshScopedArtistPortrait(name: String) = withContext(Dispatchers.IO) { ensureSingleArtistPortrait(name) }

    suspend fun fetchLyricsFromLrcLib(track: TrackEntity): LyricsEntity? = withContext(Dispatchers.IO) {
        val entity = fetchLyricsByMetadata(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album.takeIf { it != "Single" }
        ) ?: return@withContext null

        // Embed fetched lyrics directly into the audio file & update Mood/Situation!
        tagEditor.embedLyricsIntoTrackFile(
            trackId = track.id,
            plain = entity.plainLyrics,
            syncedLrc = entity.syncedLrc,
            source = entity.source
        )
        entity
    }

    suspend fun fetchLyricsByMetadata(
        trackId: Long,
        title: String,
        artist: String,
        album: String?,
        persistToDb: Boolean = true
    ): LyricsEntity? = withContext(Dispatchers.IO) {
        val cleanArtist = artist.takeIf { !it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        val cleanTitle = cleanMessyTag(title)
        val result = runCatching {
            if (cleanArtist.isNotBlank()) {
                lrcLib.getLyrics(cleanTitle, cleanArtist, album?.takeIf { it != "Single" })
            } else {
                lrcLib.searchLyrics(cleanTitle).firstOrNull()
            }
        }.getOrNull() ?: runCatching {
            lrcLib.searchLyrics("$cleanTitle $cleanArtist".trim()).firstOrNull()
        }.getOrNull() ?: return@withContext null

        val plain = result.plainLyrics.orEmpty()
        val synced = result.syncedLyrics.orEmpty()
        if (plain.isBlank() && synced.isBlank()) return@withContext null

        val entity = LyricsEntity(
            trackId = trackId,
            plainLyrics = plain,
            syncedLrc = synced,
            source = "LRCLIB"
        )
        if (persistToDb && trackId > 0L) {
            lyricsDao.upsertLyrics(entity)
        }
        entity
    }

    suspend fun searchLrcLibCandidates(query: String): List<LrcLibResponse> = withContext(Dispatchers.IO) {
        runCatching { lrcLib.searchLyrics(query) }.getOrDefault(emptyList())
    }

    /**
     * Looks up the "this song is…" description on Deezer. Never invents detail: if Deezer has no
     * trusted match, the caller falls back to the file's own tags via [describeLocalSong].
     */
    suspend fun describeSong(track: TrackEntity): SongDescription = withContext(Dispatchers.IO) {
        val local = describeLocalSong(track)
        val best = runCatching { searchTrackCandidates(track) }.getOrDefault(emptyList())
            .firstOrNull { isTrustedMatch(it) } ?: return@withContext local
        val remote = SongDescription(
            album = best.album.takeUnless { it.isBlank() || it.equals("Single", ignoreCase = true) }.orEmpty(),
            artist = best.artist,
            year = best.year,
            genre = best.genre.ifBlank { inferGenreFromRelease(best.title, best.album) },
            sourceLabel = best.provider
        )
        remote.mergedWith(local)
    }

    /**
     * Builds a suggestion for one file, with a safety rule:
     *
     *  - the title is only replaced when the candidate's title actually matches,
     *  - when the title matches but the artist is unverified, the file keeps its own title and
     *    only gains artwork / lyrics / album metadata,
     *  - nothing at all is suggested when no candidate corroborates the title.
     *
     * Previously this function took `searchTrackCandidates(track).firstOrNull()` (ranked purely by
     * duration) and rewrote title + artist + album together, so an unrelated track of similar
     * length could rename a perfectly good file.
     */
    suspend fun fetchNeoIntTagSuggestion(track: TrackEntity): EnrichmentDiff? = withContext(Dispatchers.IO) {
        val provider = connectedTaggingProvider
        if (provider == null || !provider.taggingIsConfigured) return@withContext null
        val consent = try {
            hasConnectedTaggingConsent()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return@withContext null
        }
        if (!consent) return@withContext null

        val result = try {
            provider.identifyTagging(track)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ConnectedTaggingResult.Unavailable("Neo-int could not be reached")
        }
        val suggestion = (result as? ConnectedTaggingResult.Success)?.suggestion
            ?: return@withContext null
        val titleVerified = suggestion.titleVerified && suggestion.overallConfidence >= MIN_TRUST_SCORE
        val artistVerified = suggestion.artistVerified && suggestion.overallConfidence >= MIN_TRUST_SCORE
        val mayRewriteIdentity = titleVerified && artistVerified
        val keepRealArtist = track.artist.isNotBlank() &&
            !track.artist.equals("Unknown Artist", ignoreCase = true)
        val downloadedArtwork = suggestion.coverArtUrl?.let { downloadImageToCache(track.id, it) }
        val artistChanged = !suggestion.artist.equals(track.artist, ignoreCase = true)

        EnrichmentDiff(
            trackId = track.id,
            suggestedTitle = if (mayRewriteIdentity) suggestion.title else track.title,
            suggestedArtist = if (mayRewriteIdentity) {
                suggestion.artist
            } else if (keepRealArtist) {
                track.artist
            } else {
                suggestion.artist
            },
            suggestedAlbum = if (suggestion.albumVerified || mayRewriteIdentity) {
                suggestion.album.ifBlank { track.album }
            } else {
                track.album
            },
            suggestedAlbumArtist = if (suggestion.albumArtist.isNotBlank()) {
                suggestion.albumArtist
            } else {
                if (mayRewriteIdentity) suggestion.artist else track.albumArtist
            },
            suggestedGenre = if (suggestion.genreVerified) {
                suggestion.genre.ifBlank { track.genre }
            } else {
                track.genre
            },
            suggestedYear = if (suggestion.yearVerified && suggestion.year > 0) suggestion.year else track.year,
            suggestedTrackNumber = if (suggestion.trackNumberVerified && suggestion.trackNumber > 0) {
                suggestion.trackNumber
            } else {
                track.trackNumber
            },
            suggestedArtworkUri = downloadedArtwork ?: track.artworkUri,
            suggestedPlainLyrics = null,
            suggestedSyncedLrc = null,
            sourceLabel = buildString {
                append("Neo-int Gemini")
                if (suggestion.musicBrainzStatus.isNotBlank()) {
                    append(" + MusicBrainz (${suggestion.musicBrainzStatus})")
                }
            },
            matchScore = suggestion.overallConfidence,
            artistChanged = artistChanged && !mayRewriteIdentity,
            titleVerified = titleVerified,
            albumArtistVerified = mayRewriteIdentity,
            genreVerified = suggestion.genreVerified,
            yearVerified = suggestion.yearVerified,
            trackNumberVerified = suggestion.trackNumberVerified,
            suggestedMood = suggestion.mood,
            reasoning = suggestion.reasoning,
            duplicateWarning = suggestion.duplicateWarning
        )
    }

    suspend fun fetchEnrichmentSuggestion(
        track: TrackEntity,
        rankedCandidates: List<SongMatchCandidate>? = null
    ): EnrichmentDiff? = withContext(Dispatchers.IO) {
        val ranked = rankedCandidates ?: searchTrackCandidates(track)
        // Trust threshold: a candidate must corroborate the title before it may rename anything.
        val bestCandidate = ranked.firstOrNull { isTrustedMatch(it) }

        // Lyrics are only looked up against the identity we are actually going to write. If Deezer
        // gave us a trusted match that is Deezer's metadata; otherwise it stays the file's own tags,
        // so we never mix one artist's lyrics with another artist's title.
        // bestCandidate is already filtered by isTrustedMatch above, so it is Deezer's own identity.
        val lrcMatch = fetchLyricsByMetadata(
            trackId = track.id,
            title = bestCandidate?.title ?: track.title,
            artist = bestCandidate?.artist ?: track.artist,
            album = bestCandidate?.album ?: track.album
        )

        if (bestCandidate == null && lrcMatch == null) return@withContext null

        val downloadedArtUri = bestCandidate?.artworkUrl?.let { downloadImageToCache(track.id, it) }
        val artistChanged = bestCandidate != null &&
            !bestCandidate.artist.equals(track.artist, ignoreCase = true)
        val artistVerified = bestCandidate != null &&
            (!artistChanged || tokenOverlap(track.artist, bestCandidate.artist) >= 0.8)

        // Keep our own title unless the artist also lines up: a right title with a wrong artist is a
        // better outcome than a confident-looking rewrite of everything.
        val mayRewriteIdentity = bestCandidate != null && artistVerified
        val keepOriginalArtist = track.artist.isNotBlank() &&
            !track.artist.equals("Unknown Artist", ignoreCase = true)

        EnrichmentDiff(
            trackId = track.id,
            suggestedTitle = if (bestCandidate != null && mayRewriteIdentity) {
                bestCandidate.title
            } else {
                track.title
            },
            suggestedArtist = when {
                bestCandidate == null -> track.artist
                mayRewriteIdentity -> bestCandidate.artist
                // Unverified artist: never replace a real artist name with a guess.
                keepOriginalArtist -> track.artist
                else -> bestCandidate.artist
            },
            suggestedAlbum = if (bestCandidate != null && mayRewriteIdentity) {
                bestCandidate.album
            } else {
                track.album
            },
            suggestedGenre = bestCandidate?.genre?.takeIf { it.isNotBlank() }
                ?: if (bestCandidate != null && isTrustedMatch(bestCandidate)) {
                    inferGenreFromRelease(bestCandidate.title, bestCandidate.album)
                } else {
                    track.genre
                },
            suggestedYear = bestCandidate?.year?.takeIf { it > 0 } ?: track.year,
            suggestedTrackNumber = bestCandidate?.trackNumber?.takeIf { it > 0 } ?: track.trackNumber,
            suggestedArtworkUri = downloadedArtUri ?: track.artworkUri,
            suggestedPlainLyrics = lrcMatch?.plainLyrics,
            suggestedSyncedLrc = lrcMatch?.syncedLrc,
            sourceLabel = listOfNotNull(
                bestCandidate?.provider,
                if (lrcMatch != null) "LRCLIB" else null
            ).joinToString(" + ").ifBlank { "Online Catalog" },
            matchScore = bestCandidate?.matchScore ?: 0,
            artistChanged = artistChanged && !mayRewriteIdentity,
            titleVerified = bestCandidate != null
        )
    }

    /**
     * Real file fix on diff apply: writes tags + artwork + embedded lyrics to the audio file AND renames the file!
     */
    suspend fun applyEnrichmentDiff(diff: EnrichmentDiff): TagWriteResult = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(diff.trackId)
            ?: return@withContext TagWriteResult.Error("Track not found")
        val lrcStub = if (!diff.suggestedPlainLyrics.isNullOrBlank() || !diff.suggestedSyncedLrc.isNullOrBlank()) {
            LyricsEntity(
                trackId = track.id,
                plainLyrics = diff.suggestedPlainLyrics.orEmpty(),
                syncedLrc = diff.suggestedSyncedLrc.orEmpty(),
                source = "LRCLIB"
            )
        } else lyricsDao.getLyricsForTrack(track.id)

        val classified = NeoSonicCurator.classifyTrack(
            track = track.copy(
                title = diff.suggestedTitle,
                artist = diff.suggestedArtist,
                album = diff.suggestedAlbum,
                genre = diff.suggestedGenre
            ),
            lyrics = lrcStub,
            extraGenreHint = diff.suggestedGenre
        )

        val res = tagEditor.applyTagEdit(
            TagEditRequest(
                trackId = track.id,
                title = diff.suggestedTitle,
                artist = diff.suggestedArtist,
                album = diff.suggestedAlbum,
                albumArtist = diff.suggestedAlbumArtist.ifBlank { diff.suggestedArtist },
                genre = diff.suggestedGenre,
                year = diff.suggestedYear,
                trackNumber = diff.suggestedTrackNumber,
                moodTag = diff.suggestedMood.ifBlank { classified.moodTag },
                situationTag = classified.situationTag,
                newArtworkUri = diff.suggestedArtworkUri,
                plainLyrics = diff.suggestedPlainLyrics,
                syncedLrc = diff.suggestedSyncedLrc,
                lyricsSource = if (diff.sourceLabel.startsWith("Neo-int Gemini")) "Neo-int Gemini" else "LRCLIB",
                renameFile = true
            ),
            writeToAudioFile = true
        )
        if (res is TagWriteResult.Success) {
            runCatching { ensureSingleArtistPortrait(res.updatedTrack.artist) }
        }
        res
    }

    suspend fun autoEnrichMissingTracks(limit: Int = 20): Int = withContext(Dispatchers.IO) {
        val existingLyrics = lyricsDao.getAllLyricsOnce().associateBy { it.trackId }
        val candidates = trackDao.getAllTracksOnce()
            .filter {
                it.artworkUri.isNullOrBlank() ||
                    it.artist == "Unknown Artist" ||
                    it.album == "Single" ||
                    existingLyrics[it.id] == null
            }
            .take(limit)
        var enrichedCount = 0
        candidates.forEach { track ->
            // Same safety rule as the interactive flow: only a candidate that corroborates the
            // title may be applied, and never as a blind "first hit wins".
            val best = searchTrackCandidates(track).firstOrNull {
                isTrustedMatch(it)
            }
            if (best != null) {
                val res = applyCandidateFixToTrack(track, best)
                if (res is TagWriteResult.Success) enrichedCount++
            } else {
                // No trustworthy match: take the lyrics only and leave the file's identity alone.
                fetchLyricsFromLrcLib(track)
            }
        }
        syncArtistPortraitsAndReleases()
        curateMadeForYouPlaylists()
        enrichedCount
    }

    /**
     * Downloads real artist portrait photos (`picture_xl` / `picture_big`) from Deezer,
     * checks artist discographies (`artist/{id}/albums`) for recent/missing releases,
     * inserts unread `ArtistRadarEntity` items, and sends a device notification alert!
     */
    suspend fun syncArtistPortraitsAndReleases(
        region: String = "US",
        postDeviceNotification: Boolean = true
    ): Int = withContext(Dispatchers.IO) {
        val artists = artistDao.getAllArtistsOnce()
            .filter { !it.name.equals("Unknown Artist", ignoreCase = true) && it.name.isNotBlank() }
        if (artists.isEmpty()) return@withContext 0

        val allTracks = trackDao.getAllTracksOnce()
        val knownAlbumsLower = allTracks.map { it.album.lowercase(Locale.ROOT).trim() }.toHashSet()
        var updatedPortraits = 0
        val freshReleaseAlerts = mutableListOf<ArtistRadarEntity>()

        for (artist in artists.take(25)) {
            val dzArtist = runCatching {
                deezer.searchArtists(query = artist.name, limit = 3).data.firstOrNull {
                    it.name.equals(artist.name, ignoreCase = true)
                } ?: deezer.searchArtists(query = artist.name, limit = 1).data.firstOrNull()
            }.getOrNull() ?: continue

            val portraitUrl = (dzArtist.pictureXl ?: dzArtist.pictureBig ?: dzArtist.pictureMedium)
                ?.replace("http://", "https://")
            val needsPhoto = artist.artworkUri.isNullOrBlank() || !artist.artworkUri.contains("artist_photos")

            var finalPhotoUri = artist.artworkUri
            if (!portraitUrl.isNullOrBlank() && needsPhoto) {
                val slug = artist.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").take(40)
                val saved = downloadImageToFile(portraitUrl, File(artistPhotoDir, "artist_${slug}_${dzArtist.id}.jpg"))
                if (saved != null) {
                    finalPhotoUri = saved
                    updatedPortraits++
                }
            }

            val bio = listOfNotNull(
                dzArtist.fanCount?.takeIf { it > 0 }?.let { "${formatCompactCount(it)} fans" },
                dzArtist.albumCount?.takeIf { it > 0 }?.let { "$it releases" }
            ).joinToString(" · ").ifBlank { artist.bio }

            artistDao.updateArtistProfile(
                artistName = artist.name,
                artworkUri = finalPhotoUri,
                deezerId = dzArtist.id,
                bio = bio
            )

            if (dzArtist.id > 0L) {
                val albums = runCatching {
                    deezer.getArtistAlbums(artistId = dzArtist.id, limit = 12).data
                }.getOrDefault(emptyList())

                albums
                    .filter { !it.title.isNullOrBlank() }
                    .sortedByDescending { it.releaseDate.orEmpty() }
                    .take(3)
                    .forEach { rel ->
                        val relTitle = rel.title?.trim().orEmpty()
                        if (relTitle.lowercase(Locale.ROOT) !in knownAlbumsLower) {
                            val rType = rel.recordType?.replaceFirstChar { it.uppercase() } ?: "Album"
                            val radarEntity = ArtistRadarEntity(
                                artistName = artist.name,
                                title = relTitle,
                                releaseType = rType,
                                releaseDate = rel.releaseDate.orEmpty().ifBlank { "Latest" },
                                artworkUri = (rel.coverBig ?: rel.coverMedium)?.replace("http://", "https://"),
                                previewUrl = null,
                                region = region,
                                isTrending = false,
                                chartRank = 0,
                                isRead = false
                            )
                            freshReleaseAlerts.add(radarEntity)
                        }
                    }
            }
        }

        if (freshReleaseAlerts.isNotEmpty()) {
            radarDao.insertRadarItems(freshReleaseAlerts)
            if (postDeviceNotification) {
                postArtistReleaseNotification(freshReleaseAlerts.first(), freshReleaseAlerts.size)
            }
        }
        updatedPortraits
    }

    /**
     * Fetches an artist's HD portrait photo, fan summary, and full sorted Discography
     * (Albums, EPs, Singles) straight from Deezer for the Artist Detail Screen.
     */
    suspend fun fetchArtistDiscography(artistName: String): ArtistProfileDetails = withContext(Dispatchers.IO) {
        val localTracks = trackDao.getAllTracksOnce().filter { it.artist.equals(artistName, ignoreCase = true) }
        val localAlbumsLower = localTracks.map { it.album.lowercase(Locale.ROOT).trim() }.toHashSet()
        val artistEntity = artistDao.getArtistByName(artistName)

        var portraitUri = artistEntity?.artworkUri
        var dzArtistId = artistEntity?.deezerArtistId ?: 0L
        var fanCount = 0

        val dzArtist = runCatching {
            deezer.searchArtists(query = artistName, limit = 3).data.firstOrNull {
                it.name.equals(artistName, ignoreCase = true)
            } ?: deezer.searchArtists(query = artistName, limit = 1).data.firstOrNull()
        }.getOrNull()

        if (dzArtist != null) {
            dzArtistId = dzArtist.id
            fanCount = dzArtist.fanCount ?: 0
            val picUrl = (dzArtist.pictureXl ?: dzArtist.pictureBig ?: dzArtist.pictureMedium)?.replace("http://", "https://")
            if (!picUrl.isNullOrBlank() && (portraitUri.isNullOrBlank() || !portraitUri.contains("artist_photos"))) {
                val slug = artistName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").take(40)
                val saved = downloadImageToFile(picUrl, File(artistPhotoDir, "artist_${slug}_${dzArtist.id}.jpg"))
                if (saved != null) {
                    portraitUri = saved
                    val bio = listOfNotNull(
                        fanCount.takeIf { it > 0 }?.let { "${formatCompactCount(it)} fans" },
                        dzArtist.albumCount?.takeIf { it > 0 }?.let { "$it releases" }
                    ).joinToString(" · ")
                    artistDao.updateArtistProfile(artistName, saved, dzArtist.id, bio)
                }
            }
        }

        val releases = mutableListOf<ArtistDiscographyRelease>()
        val seenTitles = hashSetOf<String>()

        if (dzArtistId > 0L) {
            val dzAlbums = runCatching {
                deezer.getArtistAlbums(artistId = dzArtistId, limit = 35).data
            }.getOrDefault(emptyList())

            for (alb in dzAlbums) {
                val title = alb.title?.trim().orEmpty()
                val key = title.lowercase(Locale.ROOT)
                if (key.isBlank() || !seenTitles.add(key)) continue
                val dateStr = alb.releaseDate.orEmpty()
                val yr = dateStr.take(4).toIntOrNull() ?: 0
                val recType = when (alb.recordType?.lowercase(Locale.ROOT)) {
                    "ep" -> "EP"
                    "single" -> "Single"
                    "compile", "compilation" -> "Compilation"
                    else -> "Album"
                }
                releases.add(
                    ArtistDiscographyRelease(
                        id = "dz_${alb.id}",
                        title = title,
                        artistName = artistName,
                        releaseDate = dateStr,
                        year = yr,
                        recordType = recType,
                        artworkUrl = (alb.coverXl ?: alb.coverBig ?: alb.coverMedium)?.replace("http://", "https://"),
                        inLibrary = key in localAlbumsLower,
                        isRecentRelease = yr >= 2025
                    )
                )
            }
        }

        val sorted = releases.sortedWith(
            compareByDescending<ArtistDiscographyRelease> { it.releaseDate.ifBlank { "${it.year}-01-01" } }
                .thenBy { it.title }
        )

        val summary = buildString {
            if (fanCount > 0) append("${formatCompactCount(fanCount)} fans · ")
            append("${sorted.size} releases · ${localTracks.size} in library")
        }

        ArtistProfileDetails(
            artistName = artistName,
            portraitUri = portraitUri,
            bioSummary = summary,
            fanCount = fanCount,
            releases = sorted
        )
    }

    /**
     * Fetches the full playable/downloadable tracklist for any Artist Discography release
     * (Albums, EPs, Singles) from Deezer, automatically linking any songs
     * already present in local device files!
     */
    suspend fun fetchDiscographyReleaseTracks(
        release: ArtistDiscographyRelease
    ): List<DiscographyRemoteTrack> = withContext(Dispatchers.IO) {
        val allLocal = trackDao.getAllTracksOnce()
        val artistLocal = allLocal.filter {
            it.artist.equals(release.artistName, ignoreCase = true) ||
                it.album.equals(release.title, ignoreCase = true)
        }

        fun findMatchingLocal(trackTitle: String): TrackEntity? {
            val normTarget = trackTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            return artistLocal.firstOrNull { local ->
                val normLocal = local.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
                normLocal == normTarget ||
                    (normLocal.length >= 4 && normTarget.length >= 4 &&
                        (normLocal.contains(normTarget) || normTarget.contains(normLocal)))
            }
        }

        val results = mutableListOf<DiscographyRemoteTrack>()
        val seenTitles = hashSetOf<String>()

        // 1. Exact Deezer Album Tracklist if release id comes from Deezer
        val dzAlbumId = release.id.removePrefix("dz_").toLongOrNull()
        if (dzAlbumId != null && dzAlbumId > 0L) {
            val dzTracks = runCatching {
                deezer.getAlbumTracks(albumId = dzAlbumId, limit = 50).data
            }.getOrDefault(emptyList())

            dzTracks.forEachIndexed { idx, item ->
                val title = item.title?.trim().orEmpty()
                val key = title.lowercase(Locale.ROOT)
                if (key.isNotBlank() && seenTitles.add(key)) {
                    results.add(
                        DiscographyRemoteTrack(
                            id = "dz_trk_${item.id}",
                            trackNumber = item.trackPosition ?: (idx + 1),
                            title = title,
                            artistName = item.artist?.name?.ifBlank { release.artistName } ?: release.artistName,
                            albumTitle = release.title,
                            year = release.year,
                            durationMs = item.duration.coerceAtLeast(0) * 1000L,
                            artworkUrl = release.artworkUrl,
                            previewUrl = item.preview,
                            localTrack = findMatchingLocal(title)
                        )
                    )
                }
            }
        }

        // 2. Fallback for releases whose id did not come from Deezer: find the album on Deezer by
        // name, then read its tracklist. Deezer stays the one and only metadata source.
        if (results.isEmpty()) {
            val dzAlbumId = runCatching {
                deezer.searchAlbums(query = "${release.artistName} ${release.title}", limit = 10).data
                    .filter { it.title?.trim().equals(release.title, ignoreCase = true) }
                    .sortedByDescending {
                        tokenOverlap(release.artistName, it.artist?.name.orEmpty())
                    }
                    .firstOrNull()
                    ?.id
            }.getOrNull()

            if (dzAlbumId != null && dzAlbumId > 0L) {
                val dzTracks = runCatching {
                    deezer.getAlbumTracks(albumId = dzAlbumId, limit = 50).data
                }.getOrDefault(emptyList())

                dzTracks.forEachIndexed { idx, item ->
                    val title = item.title?.trim().orEmpty()
                    val key = title.lowercase(Locale.ROOT)
                    if (key.isNotBlank() && seenTitles.add(key)) {
                        results.add(
                            DiscographyRemoteTrack(
                                id = "dz_trk_${item.id}",
                                trackNumber = item.trackPosition ?: (idx + 1),
                                title = title,
                                artistName = item.artist?.name?.ifBlank { release.artistName } ?: release.artistName,
                                albumTitle = release.title,
                                year = release.year,
                                durationMs = item.duration.coerceAtLeast(0) * 1000L,
                                artworkUrl = release.artworkUrl,
                                previewUrl = item.preview,
                                localTrack = findMatchingLocal(title)
                            )
                        )
                    }
                }
            }
        }

        // 3. Also include any local tracks in this album that weren't listed remotely
        artistLocal
            .filter { it.album.equals(release.title, ignoreCase = true) }
            .forEach { local ->
                val key = local.title.lowercase(Locale.ROOT)
                if (seenTitles.add(key)) {
                    results.add(
                        DiscographyRemoteTrack(
                            id = "loc_${local.id}",
                            trackNumber = local.trackNumber.takeIf { it > 0 } ?: (results.size + 1),
                            title = local.title,
                            artistName = local.artist,
                            albumTitle = local.album,
                            year = local.year.takeIf { it > 0 } ?: release.year,
                            durationMs = local.durationMs,
                            artworkUrl = local.artworkUri ?: release.artworkUrl,
                            localTrack = local
                        )
                    )
                }
            }

        // If a single still returned 0 items, expose the single title itself so it can still be
        // streamed from a licensed catalogue or matched manually.
        if (results.isEmpty()) {
            results.add(
                DiscographyRemoteTrack(
                    id = "single_${release.id}",
                    trackNumber = 1,
                    title = release.title,
                    artistName = release.artistName,
                    albumTitle = release.title,
                    year = release.year,
                    durationMs = 0L,
                    artworkUrl = release.artworkUrl,
                    localTrack = findMatchingLocal(release.title)
                )
            )
        }

        results.sortedBy { it.trackNumber }
    }

    /**
     * Classifies every song using lyrics + online metadata + listening habits and materializes
     * Spotify-style "Made for you by Neo" smart playlists into Room!
     */
    suspend fun curateMadeForYouPlaylists(): List<NeoGeneratedMix> = withContext(Dispatchers.IO) {
        (context.applicationContext as com.neoplayer.app.NeoPlayerApplication).container.intelligence.mixes()
    }

    suspend fun syncMusicRadar(region: String, postNotifications: Boolean = true): Int = withContext(Dispatchers.IO) {
        syncArtistPortraitsAndReleases(region = region, postDeviceNotification = postNotifications)

        val items = mutableListOf<ArtistRadarEntity>()
        val countryKeyword = when (region) {
            "ZW" -> "Zimbabwe"
            "ZA" -> "South Africa"
            "NG" -> "Nigeria"
            "GB" -> "UK"
            "JP" -> "Japan"
            "BR" -> "Brazil"
            else -> ""
        }

        val chartTracks = runCatching {
            if (countryKeyword.isBlank()) deezer.getGlobalChart(12).data
            else deezer.searchTracks("$countryKeyword top hits", 10).data.ifEmpty { deezer.getGlobalChart(12).data }
        }.getOrDefault(emptyList())

        chartTracks.forEachIndexed { idx, item ->
            val title = item.title ?: return@forEachIndexed
            val artist = item.artist?.name ?: return@forEachIndexed
            items.add(
                ArtistRadarEntity(
                    artistName = artist,
                    title = title,
                    releaseType = "Chart",
                    releaseDate = item.releaseDate ?: "2026",
                    artworkUri = item.album?.coverBig ?: item.album?.coverMedium ?: item.artist.pictureMedium,
                    previewUrl = item.preview,
                    region = region,
                    isTrending = true,
                    chartRank = idx + 1,
                    isRead = false
                )
            )
        }

        val artists = trackDao.getAllTracksOnce()
            .filter { it.artist != "Unknown Artist" }
            .groupBy { it.artist }
            .entries
            .sortedByDescending { it.value.sumOf { t -> t.playCount + 1 } }
            .take(8)
            .map { it.key }

        artists.forEach { artistName ->
            val hits = runCatching { deezer.searchTracks("artist:\"$artistName\"", 3).data }.getOrDefault(emptyList())
            hits.forEach { hit ->
                val title = hit.title ?: return@forEach
                items.add(
                    ArtistRadarEntity(
                        artistName = artistName,
                        title = title,
                        releaseType = "Release",
                        releaseDate = hit.releaseDate ?: "Latest",
                        artworkUri = hit.album?.coverBig ?: hit.album?.coverMedium,
                        previewUrl = hit.preview,
                        region = region,
                        isTrending = false,
                        chartRank = 0,
                        isRead = false
                    )
                )
            }
        }

        if (items.isNotEmpty()) {
            radarDao.insertRadarItems(items)
        }
        items.size
    }

    private suspend fun ensureSingleArtistPortrait(artistName: String) {
        if (artistName.isBlank() || artistName.equals("Unknown Artist", ignoreCase = true)) return
        val existing = artistDao.getArtistByName(artistName)
        if (existing?.artworkUri?.contains("artist_photos") == true) return
        val dzArtist = runCatching {
            deezer.searchArtists(query = artistName, limit = 2).data.firstOrNull()
        }.getOrNull() ?: return
        val url = (dzArtist.pictureXl ?: dzArtist.pictureBig ?: dzArtist.pictureMedium)?.replace("http://", "https://")
        if (!url.isNullOrBlank()) {
            cacheArtistPortrait(artistName, url, dzArtist.id, dzArtist.fanCount, dzArtist.albumCount)
        }
    }

    private suspend fun cacheArtistPortrait(
        artistName: String,
        portraitUrl: String,
        deezerArtistId: Long = 0L,
        fanCount: Int? = null,
        albumCount: Int? = null
    ) {
        val slug = artistName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").take(40)
        val saved = downloadImageToFile(portraitUrl, File(artistPhotoDir, "artist_${slug}_${deezerArtistId}.jpg")) ?: return
        val bio = listOfNotNull(
            fanCount?.takeIf { it > 0 }?.let { "${formatCompactCount(it)} fans" },
            albumCount?.takeIf { it > 0 }?.let { "$it releases" }
        ).joinToString(" · ")
        artistDao.updateArtistProfile(artistName, saved, deezerArtistId, bio)
    }

    private fun postArtistReleaseNotification(sample: ArtistRadarEntity, count: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ARTIST_RADAR,
                "Artist Release Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when artists in your Neo library release new albums, EPs, or singles"
            }
        )
        val tapIntent = PendingIntent.getActivity(
            context,
            410,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (count == 1) {
            "New Release from ${sample.artistName}"
        } else {
            "$count Artist Releases on Your Neo Radar"
        }
        val body = if (count == 1) {
            "${sample.title} (${sample.releaseType} · ${sample.releaseDate})"
        } else {
            "${sample.artistName} — ${sample.title} + ${count - 1} more"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ARTIST_RADAR)
            .setSmallIcon(R.drawable.ic_notification_note)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(RADAR_NOTIF_ID, notif) }
    }

    private fun downloadImageToCache(trackId: Long, url: String): String? =
        downloadImageToFile(url, File(enrichedCoverDir, "enrich_${trackId}.jpg"))

    private fun downloadImageToFile(url: String, outFile: File): String? {
        return runCatching {
            val req = okhttp3.Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.size < 256) return null
                FileOutputStream(outFile).use { it.write(bytes) }
                Uri.fromFile(outFile).toString()
            }
        }.getOrNull()
    }

    private fun formatCompactCount(n: Int): String {
        return when {
            n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000f)
            n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000f)
            else -> n.toString()
        }
    }
}
