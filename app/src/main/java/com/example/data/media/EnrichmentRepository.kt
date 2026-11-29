package com.example.data.media

import android.content.Context
import android.net.Uri
import com.example.data.local.ArtistDao
import com.example.data.local.ArtistRadarDao
import com.example.data.local.ArtistRadarEntity
import com.example.data.local.LyricsDao
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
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
import java.util.concurrent.TimeUnit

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
data class ITunesSearchResponse(
    val results: List<ITunesTrackItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ITunesTrackItem(
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val primaryGenreName: String? = null,
    val releaseDate: String? = null,
    val trackNumber: Int? = null,
    val artworkUrl100: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerTracksResponse(
    val data: List<DeezerTrackItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerTrackItem(
    val id: Long = 0,
    val title: String? = null,
    val preview: String? = null,
    val artist: DeezerArtist? = null,
    val album: DeezerAlbum? = null,
    @Json(name = "release_date") val releaseDate: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerArtist(
    val id: Long = 0,
    val name: String? = null,
    @Json(name = "picture_medium") val pictureMedium: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerAlbum(
    val id: Long = 0,
    val title: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null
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

interface ITunesApi {
    @GET("search")
    suspend fun searchTrack(
        @Query("term") term: String,
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 5
    ): ITunesSearchResponse
}

interface DeezerApi {
    @GET("chart/0/tracks")
    suspend fun getGlobalChart(@Query("limit") limit: Int = 20): DeezerTracksResponse

    @GET("search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 10
    ): DeezerTracksResponse

    @GET("artist/{id}/top")
    suspend fun getArtistTop(
        @Path("id") artistId: Long,
        @Query("limit") limit: Int = 5
    ): DeezerTracksResponse
}

data class EnrichmentDiff(
    val trackId: Long,
    val suggestedTitle: String,
    val suggestedArtist: String,
    val suggestedAlbum: String,
    val suggestedGenre: String,
    val suggestedYear: Int,
    val suggestedTrackNumber: Int,
    val suggestedArtworkUri: String?,
    val suggestedPlainLyrics: String?,
    val suggestedSyncedLrc: String?,
    val sourceLabel: String
)

class EnrichmentRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val lyricsDao: LyricsDao,
    private val artistDao: ArtistDao,
    private val radarDao: ArtistRadarDao,
    private val tagEditor: TagEditorRepository
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "NeoPlayerAndroid/1.0")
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

    private val enrichedCoverDir = File(context.filesDir, "enriched_covers").apply { mkdirs() }

    suspend fun fetchLyricsFromLrcLib(track: TrackEntity): LyricsEntity? = withContext(Dispatchers.IO) {
        val cleanArtist = track.artist.takeIf { it != "Unknown Artist" } ?: ""
        val result = runCatching {
            if (cleanArtist.isNotBlank()) {
                lrcLib.getLyrics(track.title, cleanArtist, track.album.takeIf { it != "Single" })
            } else {
                lrcLib.searchLyrics(track.title).firstOrNull()
            }
        }.getOrNull() ?: runCatching {
            lrcLib.searchLyrics("${track.title} $cleanArtist".trim()).firstOrNull()
        }.getOrNull() ?: return@withContext null

        val plain = result.plainLyrics.orEmpty()
        val synced = result.syncedLyrics.orEmpty()
        if (plain.isBlank() && synced.isBlank()) return@withContext null

        val entity = LyricsEntity(
            trackId = track.id,
            plainLyrics = plain,
            syncedLrc = synced,
            source = "LRCLIB"
        )
        lyricsDao.upsertLyrics(entity)
        entity
    }

    suspend fun searchLrcLibCandidates(query: String): List<LrcLibResponse> = withContext(Dispatchers.IO) {
        runCatching { lrcLib.searchLyrics(query) }.getOrDefault(emptyList())
    }

    suspend fun fetchEnrichmentSuggestion(track: TrackEntity): EnrichmentDiff? = withContext(Dispatchers.IO) {
        val query = buildString {
            append(track.title.replace("SongsLover.com", "", ignoreCase = true).trim())
            if (track.artist != "Unknown Artist") {
                append(" ")
                append(track.artist)
            }
        }
        val itunesMatch = runCatching {
            iTunes.searchTrack(query).results.firstOrNull()
        }.getOrNull()

        val lrcMatch = runCatching {
            val artist = itunesMatch?.artistName ?: track.artist.takeIf { it != "Unknown Artist" } ?: ""
            val title = itunesMatch?.trackName ?: track.title
            if (artist.isNotBlank()) lrcLib.getLyrics(title, artist, itunesMatch?.collectionName)
            else lrcLib.searchLyrics(title).firstOrNull()
        }.getOrNull()

        if (itunesMatch == null && lrcMatch == null) return@withContext null

        val highResArtUrl = itunesMatch?.artworkUrl100?.replace("100x100bb", "600x600bb")
        val downloadedArtUri = highResArtUrl?.let { downloadImageToCache(track.id, it) }

        val year = itunesMatch?.releaseDate?.take(4)?.toIntOrNull() ?: track.year

        EnrichmentDiff(
            trackId = track.id,
            suggestedTitle = itunesMatch?.trackName ?: track.title,
            suggestedArtist = itunesMatch?.artistName ?: track.artist,
            suggestedAlbum = itunesMatch?.collectionName ?: track.album,
            suggestedGenre = itunesMatch?.primaryGenreName ?: track.genre,
            suggestedYear = year,
            suggestedTrackNumber = itunesMatch?.trackNumber ?: track.trackNumber,
            suggestedArtworkUri = downloadedArtUri ?: track.artworkUri,
            suggestedPlainLyrics = lrcMatch?.plainLyrics,
            suggestedSyncedLrc = lrcMatch?.syncedLyrics,
            sourceLabel = listOfNotNull(
                if (itunesMatch != null) "iTunes/MusicBrainz" else null,
                if (lrcMatch != null) "LRCLIB" else null
            ).joinToString(" + ")
        )
    }

    suspend fun applyEnrichmentDiff(diff: EnrichmentDiff): TrackEntity? = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(diff.trackId) ?: return@withContext null
        tagEditor.saveSnapshotForUndo(track)
        if (!diff.suggestedPlainLyrics.isNullOrBlank() || !diff.suggestedSyncedLrc.isNullOrBlank()) {
            lyricsDao.upsertLyrics(
                LyricsEntity(
                    trackId = track.id,
                    plainLyrics = diff.suggestedPlainLyrics.orEmpty(),
                    syncedLrc = diff.suggestedSyncedLrc.orEmpty(),
                    source = "LRCLIB"
                )
            )
        }
        val result = tagEditor.applyTagEdit(
            TagEditRequest(
                trackId = track.id,
                title = diff.suggestedTitle,
                artist = diff.suggestedArtist,
                album = diff.suggestedAlbum,
                albumArtist = diff.suggestedArtist,
                genre = diff.suggestedGenre,
                year = diff.suggestedYear,
                trackNumber = diff.suggestedTrackNumber,
                moodTag = track.moodTag,
                newArtworkUri = diff.suggestedArtworkUri
            ),
            writeToAudioFile = false
        )
        (result as? TagWriteResult.Success)?.updatedTrack
    }

    suspend fun autoEnrichMissingTracks(limit: Int = 15): Int = withContext(Dispatchers.IO) {
        val candidates = trackDao.getAllTracksOnce()
            .filter { it.artworkUri.isNullOrBlank() || it.artist == "Unknown Artist" || it.album == "Single" }
            .take(limit)
        var enrichedCount = 0
        candidates.forEach { track ->
            val diff = fetchEnrichmentSuggestion(track)
            if (diff != null) {
                if (applyEnrichmentDiff(diff) != null) enrichedCount++
            }
        }
        enrichedCount
    }

    suspend fun syncMusicRadar(region: String): Int = withContext(Dispatchers.IO) {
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
            .take(5)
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

    private fun downloadImageToCache(trackId: Long, url: String): String? {
        return runCatching {
            val req = okhttp3.Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val outFile = File(enrichedCoverDir, "enrich_${trackId}.jpg")
                FileOutputStream(outFile).use { it.write(bytes) }
                Uri.fromFile(outFile).toString()
            }
        }.getOrNull()
    }
}
