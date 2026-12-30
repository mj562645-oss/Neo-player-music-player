package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ScopedTrackRepairTest {
    private fun track(id: Long) = TrackEntity(id = id, title = "Song $id", artist = "Artist", album = "Album", contentUri = "content://media/$id")
    @Test fun `only snapshotted positive distinct IDs can be loaded or repaired`() = runBlocking {
        val loaded = mutableListOf<Long>(); val repaired = mutableListOf<Long>()
        val result = runScopedTrackRepair(listOf(2, 4, 2, -5, 0), { loaded += it; track(it) }, { repaired += it.id; true }, { _, _ -> })
        assertEquals(listOf(2L, 4L), loaded); assertEquals(loaded, repaired); assertEquals(2, result.fixed)
    }
    @Test fun `empty collection never falls back to library`() = runBlocking {
        val result = runScopedTrackRepair(emptyList(), { error("must not enumerate") }, { error("must not repair") }, { _, _ -> })
        assertEquals(0, result.checked)
    }
    @Test fun `missing excluded unavailable and streaming tracks cannot be modified`() = runBlocking {
        val result = runScopedTrackRepair(listOf(1, 2, 3, 4), { id -> when(id) {
            1L -> null; 2L -> track(id).copy(isExcluded = true); 3L -> track(id).copy(availability = "MISSING"); else -> track(id).copy(contentUri = "https://example.org/music")
        } }, { error("not a writable local target") }, { _, _ -> })
        assertEquals(4, result.unavailable); assertEquals(0, result.fixed)
    }
    @Test fun `failed song does not abort remaining selected songs or overstate success`() = runBlocking {
        val progress = mutableListOf<Int>()
        val result = runScopedTrackRepair(listOf(1, 2, 3), { track(it) }, { if (it.id == 1L) error("corrupt file") else it.id == 3L }, { done, _ -> progress += done })
        assertEquals(1, result.fixed); assertEquals(2, result.failed); assertEquals(3, progress.last())
        assertTrue(result.message.startsWith("Fixed 1 of 3"))
    }
    @Test fun `cancellation is never swallowed as a repaired or failed song`() = runBlocking {
        try { runScopedTrackRepair(listOf(1, 2), { track(it) }, { throw CancellationException("leave screen") }, { _, _ -> }); fail("must cancel") }
        catch (_: CancellationException) { }
    }
    @Test fun `loader cannot substitute an unrelated track identity`() = runBlocking {
        val result = runScopedTrackRepair(listOf(1), { track(999) }, { error("wrong identity") }, { _, _ -> })
        assertEquals(1, result.unavailable)
    }
}
