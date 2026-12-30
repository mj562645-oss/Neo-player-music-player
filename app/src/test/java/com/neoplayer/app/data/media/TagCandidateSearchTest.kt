package com.neoplayer.app.data.media

import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.NeoPlayerApplication
import com.neoplayer.app.data.local.TrackEntity
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Repository mapping/ranking with a fake catalogue; never contacts Apple, Deezer or LRCLIB. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = NeoPlayerApplication::class)
class TagCandidateSearchTest {
    private class Source : TagCatalogSource {
        val calls = mutableListOf<String>()
        var appleCall: suspend (String) -> List<ITunesTrackItem> = { emptyList() }
        var artistCall: suspend (Long) -> List<ITunesTrackItem> = { emptyList() }
        override suspend fun appleArtistSongs(artistId: Long): List<ITunesTrackItem> {
            calls += "artist:$artistId"; return artistCall(artistId)
        }
        var deezerCall: suspend (String) -> List<DeezerTrackItem> = { emptyList() }
        override suspend fun apple(query: String): List<ITunesTrackItem> {
            calls += "apple:$query"; return appleCall(query)
        }
        override suspend fun deezer(query: String): List<DeezerTrackItem> {
            calls += "deezer:$query"; return deezerCall(query)
        }
    }
    private val track = TrackEntity(title = "Digits", artist = "Young Thug", album = "Local",
        durationMs = 176000, contentUri = "content://fixture/song")
    private val apple = ITunesTrackItem(trackId = 101010, trackName = "Digits", artistName = "Young Thug",
        collectionName = "Fixture Album", releaseDate = "2016-03-25T07:00:00Z", trackNumber = 4,
        primaryGenreName = "Hip-Hop/Rap", trackTimeMillis = 176000,
        artworkUrl100 = "https://example.invalid/art/100x100bb.jpg")
    private val deezer = DeezerTrackItem(id = 123, title = "Digits", duration = 176,
        artist = DeezerArtist(name = "Young Thug"),
        album = DeezerAlbum(title = "Fixture Album", releaseDate = "2016-03-25"))

    private fun repository(source: TagCatalogSource): EnrichmentRepository {
        val context = ApplicationProvider.getApplicationContext<NeoPlayerApplication>()
        val c = context.container
        val db = c.database
        return EnrichmentRepository(context, db.trackDao(), db.lyricsDao(), db.artistDao(),
            db.artistRadarDao(), db.playlistDao(), db.listeningHistoryDao(),
            c.tagEditorRepository, c.scanner, source)
    }

    @Test fun `known song fixture becomes trusted Apple Music candidate with complete mapping`() = runBlocking {
        val source = Source().apply { appleCall = { listOf(apple) } }
        val report = repository(source).searchTrackCandidatesReport(track, "Young Thug Digits")
        val candidate = report.candidates.single()
        assertTrue(report.isComplete); assertNull(report.notice)
        assertEquals("Apple Music", candidate.provider); assertEquals("Hip-Hop/Rap", candidate.genre)
        assertEquals(2016, candidate.year); assertEquals(4, candidate.trackNumber)
        assertEquals(176000L, candidate.durationMs)
        assertTrue(candidate.artworkUrl!!.endsWith("600x600bb.jpg"))
        assertTrue(EnrichmentRepository.isTrustedMatch(candidate))
        assertEquals(listOf("apple:Young Thug Digits", "deezer:Young Thug Digits"), source.calls)
    }

    @Test fun `later Apple query beats duplicate Deezer identity from an earlier query`() = runBlocking {
        val source = Source().apply {
            appleCall = { if (it == "Young Thug") listOf(apple) else emptyList() }
            deezerCall = { listOf(deezer) }
        }
        val report = repository(source).searchTrackCandidatesReport(track)
        assertEquals(1, report.candidates.size)
        assertEquals("Apple Music", report.candidates.single().provider)
    }

    @Test fun `offline primary returns partial Deezer results and persistent warning`() = runBlocking {
        val source = Source().apply {
            appleCall = { throw IOException() }; deezerCall = { listOf(deezer) }
        }
        val report = repository(source).searchTrackCandidatesReport(track)
        assertFalse(report.isComplete)
        assertEquals("Deezer", report.candidates.single().provider)
        assertTrue(report.notice!!.startsWith("Showing available matches."))
        assertTrue(report.notice!!.contains("Apple Music catalogue is unreachable"))
    }

    @Test fun `both offline cannot produce a no match success`() = runBlocking {
        val source = Source().apply {
            appleCall = { throw IOException() }; deezerCall = { throw IOException() }
        }
        val report = repository(source).searchTrackCandidatesReport(track)
        assertTrue(report.candidates.isEmpty()); assertFalse(report.isComplete)
        assertEquals(2, report.failures.size)
        assertFalse(report.notice!!.contains("no match", ignoreCase = true))
    }

    @Test fun `successful zero results are distinct and unrelated songs fail existing trust gate`() = runBlocking {
        val source = Source()
        val repo = repository(source)
        val empty = repo.searchTrackCandidatesReport(track)
        assertTrue(empty.isComplete); assertTrue(empty.candidates.isEmpty())
        source.appleCall = { listOf(apple.copy(trackName = "Unrelated Recording", artistName = "Someone Else")) }
        val report = repo.searchTrackCandidatesReport(track)
        assertFalse(EnrichmentRepository.isTrustedMatch(report.candidates.single()))
    }
    @Test fun `automatic search maps artist lookup song through existing trust gate`() = runBlocking {
        val source = Source().apply {
            appleCall = { if (it == "Young Thug Digits") listOf(apple.copy(trackName = "Other", artistId = 202020)) else emptyList() }
            artistCall = { assertEquals(202020L, it); listOf(apple) }
        }
        val report = repository(source).searchTrackCandidatesReport(track)
        val candidate = report.candidates.single { it.title == "Digits" }
        assertTrue(report.isComplete); assertEquals("Apple Music", candidate.provider)
        assertTrue(EnrichmentRepository.isTrustedMatch(candidate))
        assertTrue(source.calls.contains("artist:202020")); assertFalse(source.calls.contains("apple:Young Thug"))
    }

    @Test fun `manual artist text stays manual instead of triggering automatic lookup`() = runBlocking {
        val source = Source().apply { appleCall = { listOf(apple.copy(artistId = 202020)) } }
        repository(source).searchTrackCandidatesReport(track, "Young Thug")
        assertEquals(listOf("apple:Young Thug", "deezer:Young Thug"), source.calls)
    }

}
