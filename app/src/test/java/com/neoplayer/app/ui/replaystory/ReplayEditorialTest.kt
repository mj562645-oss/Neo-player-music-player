package com.neoplayer.app.ui.replaystory

import com.neoplayer.app.ui.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class ReplayEditorialTest {
    private val period = ReplayPeriod(ReplayRange.YEAR, 2026, 1)
    private val report = ReplayReport(period, 20, 1800000L, emptyList(), emptyList(), emptyList(), emptyList(), 0, null, null)
    @Test fun `display cleaning removes controls markup and download URLs but preserves musical qualifiers`() {
        assertEquals("Song (Live) & Artist", replayLabel("<b>Song (Live)</b> &amp; Artist\u0000 https://spam.invalid/a"))
        assertEquals("Album", replayLabel(" Album.flac  "))
        assertEquals("Unknown", replayLabel("<unknown>"))
        assertEquals("AC/DC — 1999", replayLabel("AC/DC — 1999"))
    }
    @Test fun `quick counts and story counts use the same unique totals not truncated ranks`() {
        val analytics = NeoReplayAnalytics(emptyList(),emptyMap(),124,42,20,0,null,null,null,null,null,null,null,null)
        val counts = replayCounts(report, analytics)
        val story = replayStoryData(report, analytics)
        assertEquals(124, counts.songs); assertEquals(42, counts.artists)
        assertEquals(counts.minutes, story.totalMinutes)
        assertEquals(counts.songs, story.totalSongs); assertEquals(counts.artists, story.totalArtists)
    }
    @Test fun `rhythm uses local measured period data and includes empty calendar buckets`() {
        val rows = listOf(Instant.parse("2026-01-02T12:00:00Z").toEpochMilli() to 120000L,
            Instant.parse("2025-01-02T12:00:00Z").toEpochMilli() to 60000L)
        val now = Instant.parse("2026-12-31T23:59:59Z").toEpochMilli()
        val year = replayRhythmPoints(period, rows, now, ZoneOffset.UTC)
        assertEquals(12, year.size); assertEquals(2L, year[0].minutes); assertEquals(0L, year[1].minutes)
        val all = replayRhythmPoints(period.copy(range=ReplayRange.ALL_TIME), rows, now, ZoneOffset.UTC)
        assertEquals(3L, all[0].minutes)
        val month = replayRhythmPoints(period.copy(range=ReplayRange.MONTHS), rows, now, ZoneOffset.UTC)
        assertEquals(31, month.size); assertEquals(2L, month[1].minutes)
    }
}
