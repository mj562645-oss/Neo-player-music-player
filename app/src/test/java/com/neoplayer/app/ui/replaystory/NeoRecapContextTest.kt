package com.neoplayer.app.ui.replaystory

import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class NeoRecapContextTest {
    private val zone=ZoneId.of("UTC")
    private val period=ReplayPeriod(ReplayRange.YEAR,2026,1)
    private val first=TrackEntity(1,title="Opening",artist="Artist A",album="Album A",genre="Pop",contentUri="content://media/1",durationMs=200000)
    private val second=TrackEntity(2,title="Night",artist="Artist B",album="Album B",genre="Ambient",contentUri="content://media/2",durationMs=240000)
    private fun rank(track: TrackEntity,plays: Int=5)=ReplayRank(track.title,track.artist,plays,plays*60000L,track.artworkUri,listOf(track))
    private fun report()=ReplayReport(period,15,900000,listOf(rank(second).copy(title=second.artist)),
        listOf(rank(first),rank(second)),listOf(rank(second).copy(title=second.album)),
        listOf(com.neoplayer.app.ui.stats.ReplayGenre("Pop",60),com.neoplayer.app.ui.stats.ReplayGenre("Ambient",40)),2,null,23)
    private fun event(id: Long,track: TrackEntity,date: String)=PlayEventEntity(id,track.id,track.title,track.artist,track.album,track.genre,
        null,null,"LOCAL",Instant.parse(date).toEpochMilli(),60000)
    private fun analytics(events: List<PlayEventEntity>)=neoReplayAnalytics(events,listOf(first,second),period,
        Instant.parse("2026-12-31T23:59:59Z").toEpochMilli(),zone)
    @Test fun `twelve chapters include context matched reveal interludes`() {
        assertEquals(listOf("INTRO","OVERVIEW","FIND_SONG","TOP_SONG","FIND_ARTIST","ARTIST","FIND_ALBUM","ALBUMS","GENRES","RETAINED","PERSONALITY","SUMMARY"),NeoRecapSlide.entries.map { it.name })
    }
    @Test fun `intro and overview automatically share welcome track identity`() {
        val context=neoRecapContext(report(),null,zone)
        assertEquals(first.id,context.soundtrack(NeoRecapSlide.INTRO)?.id)
        assertEquals(context.soundtrack(NeoRecapSlide.INTRO),context.soundtrack(NeoRecapSlide.OVERVIEW))
        assertEquals("1",context.welcome!!.recapCard().trackId)
    }
    @Test fun `artist and album context never borrow an unrelated globally leading song`() {
        val context=neoRecapContext(report(),null,zone)
        assertEquals(second.id,context.soundtrack(NeoRecapSlide.ARTIST)?.id)
        assertEquals(second.id,context.soundtrack(NeoRecapSlide.ALBUMS)?.id)
        assertEquals(second.id,context.albumTracks.single()?.id)
    }
    @Test fun `genre representatives belong to their own genre`() {
        val context=neoRecapContext(report(),null,zone)
        assertEquals(listOf(first.id,second.id),context.genres.map { it.track?.id })
    }
    @Test fun `retained song requires real repeated multi month history`() {
        val rows=listOf(event(1,second,"2026-01-01T23:00:00Z"),event(2,second,"2026-02-01T23:00:00Z"),
            event(3,second,"2026-03-01T23:00:00Z"),event(4,first,"2026-01-01T12:00:00Z"))
        val context=neoRecapContext(report(),analytics(rows),zone)
        assertEquals(second.id,context.retained!!.track.id)
        assertEquals(3,context.retained!!.months)
        assertEquals(3,context.retained!!.plays)
        assertEquals(second.id,context.soundtrack(NeoRecapSlide.RETAINED)?.id)
        assertEquals(second.id,context.signature?.id)
    }
    @Test fun `missing history never creates first listen date or retained song`() {
        val context=neoRecapContext(report(),null,zone)
        assertNull(context.retained);assertNull(context.firstArtistTitle)
        assertEquals("Midnight Melody Hunter",context.personality?.title)
    }
    @Test fun `unavailable and remote tracks never become local soundtrack`() {
        val unavailable=first.copy(isExcluded=true)
        val remote=second.copy(contentUri="https://example.invalid/music")
        val r=report().copy(songs=listOf(rank(unavailable),rank(remote)),artists=emptyList(),albums=emptyList())
        val context=neoRecapContext(r,null,zone)
        assertNull(context.welcome)
        assertTrue(NeoRecapSlide.entries.all { context.soundtrack(it)==null })
    }
    @Test fun `long and short hook cards obey clipping bounds`() {
        assertEquals(64000L,first.recapCard().startOffsetMs)
        assertEquals(75000L,first.copy(durationMs=900000).recapCard().startOffsetMs)
        assertEquals(0L,first.copy(durationMs=44000).recapCard().startOffsetMs)
        val edge=first.copy(durationMs=45000).recapCard()
        assertEquals(25000L,edge.startOffsetMs);assertEquals(20000L,edge.previewDurationMs)
    }
    @Test fun `cached positive hooks win but zero and stale offsets use bounded fallback`() {
        assertEquals(52000L,recapHookOffset(200000,52000))
        assertEquals(64000L,recapHookOffset(200000,0))
        assertEquals(64000L,recapHookOffset(200000,199000))
        assertEquals(0L,recapHookOffset(44000,12000))
    }
    @Test fun `artist history can span earlier years without changing selected period soundtrack`() {
        val earlier=event(1,second,"2025-01-02T12:00:00Z")
        val context=neoRecapContext(report(),null,zone,artistHistory=listOf(earlier))
        assertEquals(second.title,context.firstArtistTitle)
        assertEquals(second.id,context.artistTrack?.id)
        assertEquals(2026,context.report.period.year)
    }

}
