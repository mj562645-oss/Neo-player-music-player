package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.ListeningStatsEntity
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NeoIntBackendProviderTest {
    private val request = PlaylistRequest(prompt = "quiet evening drive", kind = "prompt")
    private val track = TrackEntity(
        id = 12L,
        title = "Local Track",
        artist = "Local Artist",
        album = "Local Album",
        genre = "Ambient",
        contentUri = "content://local/12",
        filePath = "/private/music/Local Track.flac",
        isFavourite = true
    )
    private val input = IntelligenceInput(
        tracks = listOf(track),
        stats = listOf(ListeningStatsEntity(trackId = track.id, plays = 8, completions = 5, skips = 1, replays = 2)),
        features = emptyList(),
        lyrics = listOf(LyricsEntity(trackId = track.id, plainLyrics = "PRIVATE_LYRICS_DO_NOT_SEND"))
    )

    @Test
    fun `posts exact Neo-int route and sends bounded metadata but no paths lyrics or history`() = runTest {
        val transport = CapturingTransport(
            NeoIntHttpResponse(200, responseJson(track.id.toString()))
        )
        val provider = NeoIntBackendProvider("https://neo.example", transport)

        val result = provider.generate(request, input)

        assertTrue(result is ConnectedPlaylistResult.Success)
        assertEquals("https://neo.example/api/playlists/generate", transport.url)
        val body = transport.body!!
        val json = JSONObject(body)
        assertEquals(request.prompt, json.getString("prompt"))
        assertEquals(20, json.getInt("maxTracks"))
        val summary = json.getJSONArray("libraryTracks").getJSONObject(0)
        assertEquals(track.id.toString(), summary.getString("id"))
        assertEquals(5, summary.getInt("completions"))
        assertTrue(summary.getBoolean("favorite"))
        assertTrue(json.getJSONObject("tasteProfile").has("favoriteArtists"))
        assertFalse(body.contains("contentUri"))
        assertFalse(body.contains("filePath"))
        assertFalse(body.contains("/private/music"))
        assertFalse(body.contains("PRIVATE_LYRICS_DO_NOT_SEND"))
        assertFalse(body.contains("ListeningHistoryEntity"))
    }

    @Test
    fun `request is capped at eighty accessible non-excluded library tracks`() = runTest {
        val available = (1L..81L).map { id ->
            TrackEntity(id=id,title="Song $id",artist="Artist $id",album="Album",contentUri="content://fixture/$id")
        }
        val unavailable = TrackEntity(
            id=82L,title="Unavailable",artist="Artist",album="Album",
            contentUri="content://fixture/82",availability="VOLUME_UNAVAILABLE"
        )
        val excluded = TrackEntity(
            id=83L,title="Excluded",artist="Artist",album="Album",
            contentUri="content://fixture/83",isExcluded=true
        )
        val transport = CapturingTransport(NeoIntHttpResponse(200, responseJson("1")))

        NeoIntBackendProvider("https://neo.example", transport).generate(
            request,
            IntelligenceInput(available + unavailable + excluded, emptyList(), emptyList())
        )

        val sent = JSONObject(transport.body!!).getJSONArray("libraryTracks")
        assertEquals(80, sent.length())
        val ids = (0 until sent.length()).map { sent.getJSONObject(it).getString("id") }.toSet()
        assertFalse("82" in ids)
        assertFalse("83" in ids)
    }

    @Test
    fun `accepts only HTTPS base URLs without embedded credentials or query`() {
        assertTrue(NeoIntBackendProvider.isSecureHttpsBaseUrl("https://neo.example"))
        assertFalse(NeoIntBackendProvider.isSecureHttpsBaseUrl("http://neo.example"))
        assertFalse(NeoIntBackendProvider.isSecureHttpsBaseUrl("https://user:pass@neo.example"))
        assertFalse(NeoIntBackendProvider.isSecureHttpsBaseUrl("https://neo.example?token=secret"))
    }

    @Test
    fun `tagging posts minimal metadata and parses provenance and confidence`() = runTest {
        val transport = CapturingTransport(
            NeoIntHttpResponse(200, taggingResponseJson())
        )
        val provider = NeoIntBackendProvider("https://neo.example", transport)

        val result = provider.identifyTagging(track)

        assertEquals("https://neo.example/api/tagging/identify", transport.url)
        val body = transport.body!!
        val json = JSONObject(body)
        assertEquals(track.currentFileName.takeIf { it.isNotBlank() }
            ?: track.originalFileName.takeIf { it.isNotBlank() }
            ?: track.title, json.getString("filename"))
        assertEquals(track.title, json.getString("embeddedTitle"))
        assertFalse(body.contains("PRIVATE_LYRICS_DO_NOT_SEND"))
        assertFalse(body.contains("contentUri"))
        assertTrue(json.getJSONObject("audioFeatures").length() == 0)
        assertTrue(json.getJSONArray("libraryContext").length() == 0)
        val success = result as ConnectedTaggingResult.Success
        assertEquals("Local Track", success.suggestion.title)
        assertEquals("Local Artist", success.suggestion.artist)
        assertEquals(91, success.suggestion.overallConfidence)
        assertTrue(success.suggestion.titleVerified)
        assertTrue(success.suggestion.artistVerified)
        assertEquals("A possible duplicate", success.suggestion.duplicateWarning)
    }

    @Test
    fun `tagging rejects unsafe cover urls and malformed responses`() = runTest {
        val unsafe = CapturingTransport(
            NeoIntHttpResponse(200, taggingResponseJson().replace(
                "https://coverartarchive.org/release/fixture/front-250",
                "http://example.invalid/private.jpg"
            ))
        )
        val unsafeProvider = NeoIntBackendProvider("https://neo.example", unsafe)
        val unsafeResult = unsafeProvider.identifyTagging(track) as ConnectedTaggingResult.Success
        assertNull(unsafeResult.suggestion.coverArtUrl)

        val malformedProvider = NeoIntBackendProvider(
            "https://neo.example",
            CapturingTransport(NeoIntHttpResponse(200, """{"suggested":"wrong"}"""))
        )
        assertTrue(malformedProvider.identifyTagging(track) is ConnectedTaggingResult.Unavailable)
    }

    @Test
    fun `rate limited and malformed backend responses are unavailable`() = runTest {
        val limited = NeoIntBackendProvider(
            "https://neo.example",
            CapturingTransport(NeoIntHttpResponse(429, """{"error":"quota"}"""))
        ).generate(request, input)
        assertTrue(limited is ConnectedPlaylistResult.Unavailable)
        assertTrue((limited as ConnectedPlaylistResult.Unavailable).reason.contains("rate limited"))

        val malformed = NeoIntBackendProvider(
            "https://neo.example",
            CapturingTransport(NeoIntHttpResponse(200, """{"title":"Missing contract"}"""))
        ).generate(request, input)
        assertTrue(malformed is ConnectedPlaylistResult.Unavailable)
    }

    @Test
    fun `cancellation reaches the HTTP transport`() = runTest {
        var cancelled = false
        val transport = NeoIntHttpTransport { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val provider = NeoIntBackendProvider("https://neo.example", transport)
        val job = launch { provider.generate(request, input) }

        runCurrent()
        job.cancelAndJoin()

        assertTrue(cancelled)
    }

    private fun responseJson(id: String) = """
        {
          "title": "Evening Drift",
          "description": "A low-key local sequence.",
          "intentProfile": {
            "moods": ["calm"],
            "genres": ["Ambient"],
            "bpmMin": 70,
            "bpmMax": 110,
            "energyMin": 0.1,
            "energyMax": 0.4,
            "valenceTarget": 0.5,
            "arcStrategy": "steady",
            "tasteWeightNote": "Local preferences"
          },
          "sequencedTracks": [
            {"trackId":"$id","matchScore":82,"transitionReason":"Shared ambient texture"}
          ]
        }
    """.trimIndent()

    private fun taggingResponseJson() = """
        {
          "source": "hybrid",
          "musicBrainzStatus": "matched",
          "musicBrainzQuery": "recording:\"Local Track\"",
          "alternateMatches": [],
          "result": {
            "suggested": {
              "title": "Local Track",
              "artist": "Local Artist",
              "featuredArtists": [],
              "albumArtist": "Local Artist",
              "album": "Local Album",
              "releaseType": "Album",
              "genre": "Ambient",
              "subgenre": "",
              "year": 2024,
              "trackNumber": 3,
              "versionType": "Original",
              "explicitStatus": "Clean",
              "isrc": "",
              "mood": "calm",
              "coverArtUrl": "https://coverartarchive.org/release/fixture/front-250"
            },
            "provenance": {
              "title": "verified",
              "artist": "verified",
              "album": "verified",
              "genre": "inferred",
              "year": "verified",
              "trackNumber": "inferred",
              "versionType": "unchanged",
              "explicitStatus": "unchanged"
            },
            "confidence": {
              "overall": 91,
              "filenameSignal": 70,
              "metadataSignal": 85,
              "databaseSignal": 90,
              "acousticSignal": 0
            },
            "reasoning": ["MusicBrainz corroborated title and artist."],
            "duplicateWarning": "A possible duplicate"
          }
        }
    """.trimIndent()

    private class CapturingTransport(
        private val response: NeoIntHttpResponse
    ) : NeoIntHttpTransport {
        var url: String? = null
        var body: String? = null

        override suspend fun post(url: String, body: String): NeoIntHttpResponse {
            this.url = url
            this.body = body
            return response
        }
    }
}
