package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.*
import org.junit.Assert.*
import org.junit.Test

class SituationPlaylistTest {
    private fun track(id: Long, title: String = "Untitled") = TrackEntity(id = id, title = title, artist = "Artist", album = "Album", contentUri = "content://test/$id")
    @Test fun `the four editorial situations parse without strict genre filters`() {
        listOf("heartbreak and moving on", "rainy late-night drive", "confident workout", "Sunday morning").forEach {
            val request = LocalPlaylistParser.parse(it)
            assertTrue(request.issues.toString(), request.issues.isEmpty())
            assertNotNull(request.situation)
            assertNull(request.genre)
            assertNull(request.mood)
        }
    }
    @Test fun `lyrics outrank title cues across genres with honest provenance`() {
        val request = LocalPlaylistParser.parse("moving on")
        val tracks = listOf(track(1, "Goodbye").copy(genre = "Pop"), track(2).copy(genre = "Metal"), track(3).copy(genre = "Pop"))
        val lyrics = LyricsEntity(2, plainLyrics = "I miss you, but I must let go. Moving on without you.", source = "LRCLIB cached")
        val result = OfflineNeoIntelligence.generate(request, IntelligenceInput(tracks, emptyList(), emptyList(), lyrics = listOf(lyrics)))
        assertEquals(listOf(2L, 1L), result.map { it.track.id })
        assertTrue(result.first().reasons.any { it.contains("Inferred") && it.contains("LRCLIB") && it.contains("not verified") })
    }
    @Test fun `matching genre alone never invents situation evidence`() {
        val request = LocalPlaylistParser.parse("rainy drive")
        assertTrue(OfflineNeoIntelligence.generate(request, IntelligenceInput(listOf(track(1).copy(genre = "Jazz")), emptyList(), emptyList())).isEmpty())
    }
    @Test fun `missing tempo never passes numeric filters even with matching themes`() {
        val request = LocalPlaylistParser.parse("Sunday morning bpm:90-120;")
        assertTrue(OfflineNeoIntelligence.generate(request, IntelligenceInput(listOf(track(1, "Sunday Sunrise")), emptyList(), emptyList())).isEmpty())
    }
    @Test fun `word boundaries prevent rain matching train`() {
        val intent = SituationPlaylist.intent("rainy drive")!!
        assertEquals(0.0, SituationPlaylist.evidence(intent, track(1, "Train to Somewhere"), null).score, 0.0)
    }
    @Test fun `explicit filters stay strict on situation requests`() {
        val request = LocalPlaylistParser.parse("moving on artist:Absent;")
        assertTrue(OfflineNeoIntelligence.generate(request, IntelligenceInput(listOf(track(1, "Goodbye")), emptyList(), emptyList())).isEmpty())
    }
}
