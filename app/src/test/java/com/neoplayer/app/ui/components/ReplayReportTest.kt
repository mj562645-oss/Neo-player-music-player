package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ReplayReportTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-31T23:59:59Z").toEpochMilli()
    private val year = ReplayPeriod(ReplayRange.YEAR, 2026, 1)
    private fun track(id: Long) = TrackEntity(id, title = "Song$id", artist = "Artist$id", album = "Album$id", contentUri = "content://audio/$id", durationMs = 120000)
    private fun row(id: Long, date: String = "2026-01-02T12:00:00Z", millis: Long = 60000) = ListeningHistoryEntity(trackId = id, trackTitle = "Song$id", artistName = "Artist$id", albumName = "Album$id", genre = "Pop", durationListenedMs = millis, playedAt = Instant.parse(date).toEpochMilli())
    @Test fun `saved playlist names distinguish year month and all time`() {
        val report = replayReport(emptyList(), emptyList(), year, now, utc)
        assertEquals("Top Songs of 2026", report.playlistTitle)
        assertEquals("Top Songs of January 2026", report.copy(period = year.copy(range = ReplayRange.MONTHS)).playlistTitle)
        assertEquals("Top Songs of All Time", report.copy(period = year.copy(range = ReplayRange.ALL_TIME)).playlistTitle)
    }
    @Test fun `periods use calendar boundaries and exclude future events`() {
        val history = listOf(row(1), row(2, "2025-12-31T23:59:59Z"), row(3, "2026-02-01T00:00:00Z"), row(4, "2027-01-01T00:00:00Z"))
        assertEquals(2, replayReport(history, emptyList(), year, now, utc).plays)
        assertEquals(1, replayReport(history, emptyList(), year.copy(range = ReplayRange.MONTHS), now, utc).plays)
        assertEquals(3, replayReport(history, emptyList(), year.copy(range = ReplayRange.ALL_TIME), now, utc).plays)
    }
    @Test fun `both fifteen qualifying plays and thirty minutes are required`() {
        val invalid = listOf(row(1, millis = -1), row(1, millis = 10000))
        assertFalse(replayReport(List(14) { row(1, millis = 180000) } + invalid, listOf(track(1)), year, now, utc).unlocked)
        assertFalse(replayReport(List(15) { row(1) }, listOf(track(1)), year, now, utc).unlocked)
        val unlocked = replayReport(List(15) { row(1, millis = 120000) } + invalid, listOf(track(1)), year, now, utc)
        assertTrue(unlocked.unlocked)
        assertEquals(30L, unlocked.minutes)
        assertEquals(1f, unlocked.unlockProgress, 0.0001f)
        assertEquals(0.5f, replayReport(List(15) { row(1) }, emptyList(), year, now, utc).unlockProgress, 0.0001f)
    }
    @Test fun `half of short files qualifies but less than half does not`() {
        val report = replayReport(listOf(row(1, millis = 2500), row(1, millis = 2499)), listOf(track(1).copy(durationMs = 5000)), year, now, utc)
        assertEquals(1, report.plays)
    }
    @Test fun `removed tracks retain historical rankings but never enter playable queue`() {
        val report = replayReport(listOf(row(1), row(2), row(3), row(4)), listOf(track(1), track(2).copy(isExcluded = true), track(3).copy(availability = "MISSING")), year, now, utc)
        assertEquals(4, report.songs.size)
        assertEquals(listOf(1L), report.playlist.map { it.id })
    }
    @Test fun `rankings and genre shares use duration not raw play counts`() {
        val report = replayReport(List(3) { row(1, millis = 30000) } + row(2, millis = 180000).copy(genre = "Jazz"), listOf(track(1), track(2)), year, now, utc)
        assertEquals("Song2", report.songs.first().title)
        assertEquals("Jazz", report.genres.first().name)
        assertEquals(66, report.genres.first().percent)
    }
    @Test fun `daily streak is longest calendar run not just latest run`() {
        val history = listOf(row(1), row(1, "2026-01-03T12:00:00Z"), row(1, "2026-01-04T12:00:00Z"), row(1, "2026-03-01T23:00:00Z"))
        val report = replayReport(history, emptyList(), year, now, utc)
        assertEquals(3, report.streak); assertEquals(12, report.peakHour)
    }
    @Test fun `replay queue deduplicates caps at hundred and empty reports stay empty`() {
        val tracks = (1L..110L).map { track(it) }
        assertEquals(100, replayReport(tracks.map { row(it.id) }, tracks, year, now, utc).playlist.size)
        val empty = replayReport(emptyList(), tracks, year, now, utc)
        assertEquals(0, empty.streak); assertTrue(empty.playlist.isEmpty()); assertNull(empty.peakHour)
    }
    @Test fun `excerpt start never overruns short or unknown media`() {
        assertEquals(0L, replayPreviewStart(-1)); assertEquals(0L, replayPreviewStart(5000))
        assertEquals(0L, replayPreviewStart(20000)); assertEquals(32000L, replayPreviewStart(100000))
    }
    @Test fun `artist random pool excludes top song but includes unplayed library songs`() {
        val top = track(1).copy(artist = "Artist")
        val other = track(2).copy(artist = "Artist", playCount = 0)
        val report = replayReport(listOf(row(1).copy(artistName = "Artist")), listOf(top, other), year, now, utc)
        assertEquals(2L, randomizedReplayTracks(report, listOf(top, other), kotlin.random.Random(7))[3]!!.id)
        assertEquals(1L, report.slideTracks[3]!!.id) // Rankings are not mutated.
    }
    @Test fun `artist selection varies across launch seeds and excludes unavailable catalog entries`() {
        val top = track(1).copy(artist = "Artist")
        val pool = (2L..6L).map { track(it).copy(artist = "Artist", playCount = it.toInt()) }
        val report = replayReport(listOf(row(1).copy(artistName = "Artist")), listOf(top) + pool, year, now, utc)
        val invalid = listOf(track(7).copy(artist = "Artist", isExcluded = true), track(8).copy(artist = "Artist", availability = "MISSING"))
        val selected = (1..40).map { randomizedReplayTracks(report, listOf(top) + pool + invalid, kotlin.random.Random(it))[3]!!.id }.toSet()
        assertTrue(selected.size > 1); assertTrue(selected.all { it in 2L..6L })
    }
    @Test fun `artist with only top song gets silence instead of a duplicate or another artist`() {
        val top = track(1)
        val report = replayReport(listOf(row(1)), listOf(top), year, now, utc)
        assertNull(randomizedReplayTracks(report, listOf(top, track(2)), kotlin.random.Random(3))[3])
    }

}
