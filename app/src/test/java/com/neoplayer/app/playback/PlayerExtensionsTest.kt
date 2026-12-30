package com.neoplayer.app.playback

import android.app.Application
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PlayerExtensionsTest {
    private val deleted = Uri.parse("content://media/external/audio/media/1")
    private fun item(id: String, uri: Uri = Uri.parse("content://media/external/audio/media/$id")) =
        MediaItem.Builder().setMediaId(id).setUri(uri).build()
    private class Queue(val items: MutableList<MediaItem>, var index: Int = 0, var playing: Boolean = true, val next: Int? = null) {
        val events = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getMediaItemCount" -> items.size
                "getMediaItemAt" -> items[args!![0] as Int]
                "getCurrentMediaItemIndex" -> index
                "isPlaying" -> playing
                "getNextMediaItemIndex" -> next ?: if (index < items.lastIndex) index + 1 else -1
                "hasNextMediaItem" -> (next ?: if (index < items.lastIndex) index + 1 else -1) >= 0
                "seekToNextMediaItem" -> { events += "next"; index = next ?: (index + 1); null }
                "seekTo" -> { events += "seek"; index = args!![0] as Int; assertEquals(0L, args[1]); null }
                "removeMediaItem" -> { val at = args!![0] as Int; events += "remove:$at"; items.removeAt(at); if (at < index) index--; null }
                "stop", "pause" -> { events += method.name; playing = false; null }
                "clearMediaItems" -> { events += "clear"; items.clear(); null }
                "prepare" -> { events += "prepare"; null }
                "play" -> { events += "play"; playing = true; null }
                else -> error("Unexpected ${method.name}")
            }
        } as Player
        fun delete() = player.removeDeletedTrackFromQueue(Uri.parse("content://media/external/audio/media/1"), "1")
    }
    @Test fun `only item stops and clears`() {
        val q = Queue(mutableListOf(item("1"))); q.delete()
        assertEquals(listOf("stop", "clear"), q.events); assertTrue(q.items.isEmpty())
    }
    @Test fun `current advances before reverse duplicate removal`() {
        val q = Queue(mutableListOf(item("1"), item("2"), item("1"))); q.delete()
        assertEquals(listOf("next", "remove:2", "remove:0", "prepare", "play"), q.events)
        assertEquals("2", q.items[q.index].mediaId)
    }
    @Test fun `last playing item resets first and resumes`() {
        val q = Queue(mutableListOf(item("2"), item("1")), index = 1); q.delete()
        assertEquals(listOf("pause", "seek", "remove:1", "prepare", "play"), q.events)
        assertEquals(0, q.index)
    }
    @Test fun `paused current stays paused`() {
        val q = Queue(mutableListOf(item("1"), item("2")), playing = false); q.delete()
        assertFalse(q.playing); assertFalse(q.events.contains("play")); assertEquals("2", q.items[q.index].mediaId)
    }
    @Test fun `noncurrent deletion does not restart playback`() {
        val q = Queue(mutableListOf(item("2"), item("1"))); q.delete()
        assertEquals(listOf("remove:1"), q.events)
    }
    @Test fun `uri and id independently match`() {
        val q = Queue(mutableListOf(item("other", deleted), item("1", Uri.parse("content://masked/1")), item("2")))
        q.delete(); assertEquals(listOf("2"), q.items.map { it.mediaId })
    }
    @Test fun `repeat one cannot retain deleted current`() {
        val q = Queue(mutableListOf(item("1"), item("2")), next = 0); q.delete()
        assertEquals("2", q.items[q.index].mediaId); assertFalse(q.events.contains("next"))
    }
    @Test fun `shuffle next is respected`() {
        val q = Queue(mutableListOf(item("1"), item("2"), item("3")), next = 2); q.delete()
        assertEquals("3", q.items[q.index].mediaId); assertEquals("next", q.events.first())
    }
    @Test fun `all duplicates clear without invalid seeks`() {
        val q = Queue(mutableListOf(item("1"), item("1"))); q.delete()
        assertEquals(listOf("stop", "clear"), q.events)
    }
    @Test fun `absent track does not touch transport`() {
        val q = Queue(mutableListOf(item("2"))); q.delete(); assertTrue(q.events.isEmpty())
    }
}
