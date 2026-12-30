package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.deduplicateReplayTracks
import org.junit.Assert.*
import org.junit.Test

class ReplayStoryboardTest {
    private fun track(id: Long, artist: String = "Artist", album: String = "Album", genre: String = "Pop") =
        TrackEntity(id = id, title = "Track$id", artist = artist, album = album, genre = genre,
            contentUri = "content://media/external/audio/media/$id")
    @Test fun `two consecutive same track slides are retained`() {
        val a = track(1)
        assertEquals(listOf(a, a), deduplicateReplayTracks(listOf(a, a), listOf(track(2))))
    }
    @Test fun `third repeated slide uses next ranked artist track`() {
        val a = track(1); val b = track(2)
        assertEquals(listOf(a, a, b, a, a, b), deduplicateReplayTracks(List(6) { a }, listOf(a, b)))
    }
    @Test fun `same artist is preferred over unrelated higher ranked alternative`() {
        val a = track(1); val b = track(2)
        assertEquals(b, deduplicateReplayTracks(List(3) { a }, listOf(track(3, "Other"), b)).last())
    }
    @Test fun `missing excluded and same uri tracks never become alternatives`() {
        val a = track(1); val b = track(2)
        val invalid = listOf(a.copy(id = 5), track(6).copy(availability = "MISSING"), track(7).copy(isExcluded = true))
        assertEquals(b, deduplicateReplayTracks(List(3) { a }, invalid + b).last())
    }
    @Test fun `single track library inserts silence instead of third repetition`() {
        val a = track(1)
        assertEquals(listOf(a, a, null, a, a, null), deduplicateReplayTracks(List(6) { a }, listOf(a)))
    }
    @Test fun `silent slot resets consecutive run and empty input remains empty`() {
        val a = track(1)
        assertEquals(listOf(a, null, a), deduplicateReplayTracks(listOf(a, null, a), listOf(a)))
        assertTrue(deduplicateReplayTracks(emptyList(), emptyList()).isEmpty())
    }
    @Test fun `position specific exclusions are preserved by deduplication`() {
        val a = track(1); val b = track(2); val c = track(3)
        assertEquals(c, deduplicateReplayTracks(List(3) { a }, listOf(b, c)) { index, t -> index == 2 && t.id == b.id }.last())
    }
}
