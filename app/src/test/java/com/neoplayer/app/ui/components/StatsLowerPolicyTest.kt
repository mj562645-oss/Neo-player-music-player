package com.neoplayer.app.ui.components

import androidx.compose.ui.graphics.Color
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.ui.screens.*
import org.junit.Assert.*
import org.junit.Test

class StatsLowerPolicyTest {
    private fun event(id: Long, album: String = "Album", artist: String = "Artist", genre: String = "Rock", ms: Long = 120_000) =
        ListeningHistoryEntity(id, id, "Song", artist, album, genre, durationListenedMs = ms)
    @Test fun `aura ends in the exact solid canvas before the lower third in both themes`() {
        assertEquals(Color(0xFF0E0E12), statsCanvasColor(true))
        assertEquals(Color.White, statsCanvasColor(false))
        for (dark in listOf(true, false)) {
            val stops = statsAuraFadeStops(dark)
            assertEquals(0f, stops.first().second.alpha, 0f)
            assertEquals(0.70f, stops[2].first, 0f)
            assertEquals(statsCanvasColor(dark), stops[2].second)
            assertEquals(statsCanvasColor(dark), stops.last().second)
        }
    }
    @Test fun `chart and breakdown backgrounds have requested neutral opacities`() {
        assertEquals(Color.White.copy(alpha = 0.12f), statsTrackColor(true))
        assertEquals(Color.Black.copy(alpha = 0.08f), statsTrackColor(false))
    }
    @Test fun `albums preserve creator identity real measured minutes and play ranking`() {
        val albums = statsAlbumSummaries(listOf(event(1), event(2), event(3, artist = "Other Artist", ms = 60_000)))
        assertEquals(2, albums.size)
        assertEquals("Artist", albums.first().artist)
        assertEquals(4L, albums.first().minutes)
        assertEquals(2, albums.first().events.size)
        assertEquals(1L, albums.last().minutes)
        assertTrue(statsAlbumSummaries(emptyList()).isEmpty())
    }
    @Test fun `genre bars use the full play count denominator and group missing tags safely`() {
        val genres = statsGenreSummaries(listOf(event(1), event(2), event(3, genre = "")))
        assertEquals("Rock", genres.first().name)
        assertEquals(2, genres.first().plays); assertEquals(4L, genres.first().minutes)
        assertEquals(2f / 3f, genres.first().fraction, 0f)
        assertEquals("Other", genres.last().name)
        assertTrue(statsGenreSummaries(emptyList()).isEmpty())
    }
}
