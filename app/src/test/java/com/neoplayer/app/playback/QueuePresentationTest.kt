package com.neoplayer.app.playback

import android.app.Application
import androidx.media3.common.MediaItem
import com.neoplayer.app.data.local.TrackEntity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class QueuePresentationTest {
    private fun entry(index: Int, manual: Boolean = false, id: Long = index.toLong()) = UpcomingQueueEntry("token:$index", index,
        TrackEntity(id = id, title = "Song", artist = "A", album = "B", contentUri = "content://test/$id"), manual)
    @Test fun `current is pinned once and played context is omitted`() {
        val p = presentQueue((0..5).map { entry(it) }, 2, listOf(3, 4, 5), "Album · B")
        assertEquals(2, p.current?.timelineIndex)
        assertTrue(p.manual.isEmpty())
        assertEquals(listOf(3, 4, 5), p.context.map { it.timelineIndex })
        assertEquals("Album · B", p.source)
    }
    @Test fun `manual ownership is independent of duplicate track identity`() {
        val p = presentQueue(listOf(entry(0, id = 9), entry(1, true, 9), entry(2, id = 9)), 0, listOf(1, 2), "Playlist")
        assertEquals("token:0", p.current?.token)
        assertEquals(listOf("token:1"), p.manual.map { it.token })
        assertEquals(listOf("token:2"), p.context.map { it.token })
    }
    @Test fun `shuffle traversal order is preserved within sections`() {
        val p = presentQueue((0..4).map { entry(it) }, 0, listOf(4, 2, 1, 3), "Shuffle")
        assertEquals(listOf(4, 2, 1, 3), p.context.map { it.timelineIndex })
    }
    @Test fun `empty and exhausted queue never dumps a library`() {
        assertEquals(QueuePresentation(source = "Empty"), presentQueue(emptyList(), -1, emptyList(), "Empty"))
        val p = presentQueue(listOf(entry(0)), 0, emptyList(), "Single")
        assertTrue(p.context.isEmpty()); assertTrue(p.manual.isEmpty()); assertNotNull(p.current)
    }
    @Test fun `streams and their real indices survive projection`() {
        val p = presentQueue(listOf(entry(0), entry(1, id = -22)), 0, listOf(1), "Streaming")
        assertEquals(-22L, p.context.single().track.id)
        assertEquals(1, p.context.single().timelineIndex)
    }
    @Test fun `queue ownership adds unique occurrence tokens without losing radio metadata`() {
        val original = MediaItem.Builder().setMediaId("3").setUri("content://test/3")
            .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setExtras(android.os.Bundle().apply { putString(RADIO_SESSION_EXTRA, "session") }).build()).build()
        val a = original.ownedQueueItem(true, "Album")
        val b = original.ownedQueueItem(true, "Album")
        assertNotEquals(a.mediaMetadata.extras?.getString(QUEUE_TOKEN), b.mediaMetadata.extras?.getString(QUEUE_TOKEN))
        assertTrue(a.mediaMetadata.extras!!.getBoolean(QUEUE_MANUAL))
        assertEquals("session", a.radioSessionId)
        assertEquals("Album", a.mediaMetadata.extras!!.getString(QUEUE_SOURCE))
    }
}
