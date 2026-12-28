package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.NeoVisualTier
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class NeoReplayAnalyticsTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-31T23:59:59Z").toEpochMilli()
    private val period = ReplayPeriod(ReplayRange.YEAR, 2026, 1)
    private fun row(id: Long = 1, at: String = "2026-01-02T12:00:00Z", millis: Long = 60_000,
        artist: String = "Artist", album: String = "Album", track: Long = id, year: Int? = null,
        playlist: Long? = null) = PlayEventEntity(id, track, "Song $track", artist, album, "Ambient", year,
            playlist, "LOCAL", Instant.parse(at).toEpochMilli(), millis)
    private fun report(rows: List<PlayEventEntity>, selected: ReplayPeriod = period, library: List<TrackEntity> = emptyList(), zone: ZoneId = utc) =
        neoReplayAnalytics(rows, library, selected, now, zone)

    @Test fun `qualification is thirty seconds or exactly half even for tiny and odd durations`() {
        fun qualifies(played: Long, duration: Long?) = com.neoplayer.app.data.local.qualifiesReplayPlay(played, duration)
        assertFalse(qualifies(29999, 120000)); assertTrue(qualifies(30000, 120000))
        assertFalse(qualifies(250, 501)); assertTrue(qualifies(251, 501))
        assertFalse(qualifies(29999, null)); assertTrue(qualifies(30000, null))
        assertFalse(qualifies(0, 0)); assertFalse(qualifies(-1, 1000))
    }
    @Test fun `empty history has no invented identity location era or comparison`() {
        val result = report(emptyList())
        assertNull(result.soundStatus); assertNull(result.listeningPlace); assertNull(result.releaseEra)
        assertNull(result.timeMachine); assertNull(result.intro); assertEquals(0, result.uniqueTracks)
        assertTrue(result.rankings.values.all { it.isEmpty() })
    }
    @Test fun `monthly yearly all time boundaries exclude future`() {
        val rows = listOf(row(), row(2, "2026-02-01T00:00:00Z"), row(3, "2025-12-31T23:59:59Z"), row(4, "2027-01-01T00:00:00Z"))
        assertEquals(2, report(rows).events.size)
        assertEquals(1, report(rows, period.copy(range = ReplayRange.MONTHS)).events.size)
        assertEquals(3, report(rows, period.copy(range = ReplayRange.ALL_TIME)).events.size)
    }
    @Test fun `month boundaries respect selected timezone`() {
        val rows = listOf(row(at = "2025-12-31T23:30:00Z"))
        assertEquals(1, report(rows, period.copy(range = ReplayRange.MONTHS), zone = ZoneId.of("Africa/Harare")).events.size)
        assertEquals(0, report(rows, period.copy(range = ReplayRange.MONTHS)).events.size)
    }
    @Test fun `all time intro is first retained track rather than first track of the hidden year`() {
        val result = report(listOf(row(), row(2, "2025-01-01T12:00:00Z")), period.copy(range = ReplayRange.ALL_TIME))
        assertEquals(2L, result.intro!!.id)
    }
    @Test fun `intro is earliest in year even when a later month is selected`() {
        val result = report(listOf(row(2, "2026-02-02T12:00:00Z"), row()), period.copy(range = ReplayRange.MONTHS, month = 2))
        assertEquals(1L, result.intro!!.id); assertEquals(1, result.events.size)
    }
    @Test fun `song identity is track id not duplicate title`() {
        val result = report(listOf(row().copy(title = "Same"), row(2).copy(title = "Same")))
        assertEquals(2, result.rankings[ReplayItemKind.SONG]!!.size)
    }
    @Test fun `ranking is weighted by time then play count and capped at twenty`() {
        val rows = (1L..25L).map { row(it, artist = "Artist $it") } + row(30, millis = 180_000, artist = "Winner")
        val ranks = report(rows).rankings[ReplayItemKind.ARTIST]!!
        assertEquals(20, ranks.size); assertEquals("Winner", ranks.first().title)
    }
    @Test fun `albums require seventy percent known tracks or fifteen plays`() {
        val library = (1L..10L).map { TrackEntity(id = it, title = "Song $it", artist = "Artist", album = "Album", contentUri = "content://$it") }
        assertTrue(report((1L..6L).map { row(it) }, library = library).rankings[ReplayItemKind.ALBUM]!!.isEmpty())
        assertEquals(1, report((1L..7L).map { row(it) }, library = library).rankings[ReplayItemKind.ALBUM]!!.size)
        assertEquals(1, report((1L..15L).map { row(it, track = 1) }).rankings[ReplayItemKind.ALBUM]!!.size)
    }
    @Test fun `playlist provenance is required and five plays is the threshold`() {
        val rows = (1L..5L).map { row(it, playlist = 9) }
        assertTrue(report(rows.take(4)).rankings[ReplayItemKind.PLAYLIST]!!.isEmpty())
        assertEquals(1, report(rows).rankings[ReplayItemKind.PLAYLIST]!!.size)
        assertTrue(report(rows.map { it.copy(playlistId = null) }).rankings[ReplayItemKind.PLAYLIST]!!.isEmpty())
    }
    @Test fun `receipt totals exactly reconcile with ranked item`() {
        val result = report(listOf(row(track = 1), row(2, "2026-02-02T12:00:00Z", 90_000, track = 1), row(3)))
        val item = result.rankings[ReplayItemKind.SONG]!!.first()
        val receipts = result.receipts(item, utc)
        assertEquals(2, receipts.size); assertEquals(item.millis, receipts.sumOf { it.millis })
        assertEquals(item.plays, receipts.sumOf { it.plays })
    }
    @Test fun `release era is sliding five year window and ignores missing metadata`() {
        val result = report(listOf(row(year = 2004), row(2, year = 2008), row(3, millis = 10_000, year = 1990), row(4)))
        assertEquals(2004..2008, result.releaseEra)
        assertNull(report(listOf(row())).releaseEra)
    }
    @Test fun `night persona and place are explainable and deterministic`() {
        val result = report(listOf(row(at = "2026-01-02T01:00:00Z")))
        assertEquals("Night Wanderer", result.soundStatus)
        assertEquals("Rain-slicked midnight balcony", result.listeningPlace)
    }
    @Test fun `time machine compares previous period without dividing by zero`() {
        val result = report(listOf(row(artist = "New"), row(2, "2025-01-02T12:00:00Z", 120_000, artist = "Old")))
        assertEquals(-1L, result.timeMachine!!.minutesDelta)
        assertEquals("Old", result.timeMachine!!.previousTopArtist)
        assertEquals(listOf("New"), result.timeMachine!!.newTopArtists)
        assertNull(report(listOf(row()), period.copy(range = ReplayRange.ALL_TIME)).timeMachine)
    }
    @Test fun `visual tier API boundaries are explicit`() {
        assertEquals(NeoVisualTier.STANDARD, NeoVisualTier.forApi(29))
        assertEquals(NeoVisualTier.STANDARD, NeoVisualTier.forApi(30))
        assertEquals(NeoVisualTier.ENHANCED, NeoVisualTier.forApi(31))
        assertEquals(NeoVisualTier.ENHANCED, NeoVisualTier.forApi(32))
        assertEquals(NeoVisualTier.LIQUID_GLASS, NeoVisualTier.forApi(33))
    }
}
