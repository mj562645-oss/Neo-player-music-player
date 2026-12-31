package com.neoplayer.app.playback

import android.app.Application
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.neoplayer.app.ui.replaystory.ReplayCard
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReplayAudioControllerTest {
    private fun card(id: String) = ReplayCard(id, "content://media/external/audio/media/$id", 32_000L)
    private class Deck {
        val events = mutableListOf<String>()
        var item: MediaItem? = null
        var gain = 0f
        var playing = false
        var ready = Player.STATE_READY
        var position = 0L
        var duration = 25_000L
        var repeats = 0
        var released = false
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "setRepeatMode" -> { repeats = args!![0] as Int; null }
                "setVolume" -> { gain = args!![0] as Float; null }
                "getVolume" -> gain
                "getCurrentPosition" -> position
                "getDuration" -> duration
                "seekTo" -> { position = args!![0] as Long; events += "seek:$position"; null }
                "addListener", "removeListener" -> null
                "setMediaItem" -> { item = args!![0] as MediaItem; events += "load:${item!!.mediaId}"; null }
                "prepare" -> { events += "prepare"; null }
                "play" -> { playing = true; events += "play"; null }
                "pause" -> { playing = false; events += "pause"; null }
                "clearMediaItems" -> { item = null; events += "clear"; null }
                "getPlayWhenReady", "isPlaying" -> playing
                "getMediaItemCount" -> if (item == null) 0 else 1
                "getPlaybackState" -> ready
                "release" -> { released = true; events += "release"; null }
                else -> error("Unexpected player access ${method.name}")
            }
        } as Player
    }
    private class Fixture(scope: CoroutineScope) : AutoCloseable {
        val decks = List(2) { Deck() }
        private var next = 0
        val engine = ReplayAudioController(scope) { decks[next++].player }
        override fun close() = engine.close()
    }

    @Test fun `same track across cards is a strict no-op`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a"))
            f.decks.forEach { it.events.clear() }
            f.engine.onCardChanged(card("a").copy(startOffsetMs=60_000L))
            assertTrue(f.decks.all { it.events.isEmpty() })
            assertEquals(32_000L, f.decks[0].item!!.clippingConfiguration.startPositionMs)
            assertEquals(57_000L, f.decks[0].item!!.clippingConfiguration.endPositionMs)
        } finally { f.close() }
    }
    @Test fun `different track completes equal power crossfade in 400ms`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.engine.onCardChanged(card("b"))
            runCurrent(); advanceTimeBy(200); runCurrent()
            assertEquals(.7071f, f.decks[0].gain, .001f); assertEquals(.7071f, f.decks[1].gain, .001f)
            advanceTimeBy(200); runCurrent()
            assertNull(f.decks[0].item); assertFalse(f.decks[0].playing)
            assertEquals(1f, f.decks[1].gain, 0f)
        } finally { f.close() }
    }
    @Test fun `same track during crossfade does not cancel the ramp`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.engine.onCardChanged(card("b"))
            runCurrent(); advanceTimeBy(75); runCurrent()
            f.decks.forEach { it.events.clear() }; f.engine.onCardChanged(card("b"))
            assertTrue(f.decks.all { it.events.isEmpty() })
            advanceTimeBy(400); runCurrent(); assertNull(f.decks[0].item)
        } finally { f.close() }
    }
    @Test fun `rapid changes keep newest item and clear every outgoing deck`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.engine.onCardChanged(card("b"))
            runCurrent(); advanceTimeBy(25); runCurrent(); f.engine.onCardChanged(card("c"))
            runCurrent(); advanceTimeBy(500); runCurrent()
            assertEquals("c", f.engine.currentlyPlayingTrackId)
            assertEquals(1, f.decks.count { it.item != null }); assertEquals(1, f.decks.count { it.playing })
            assertEquals("c", f.decks.single { it.item != null }.item!!.mediaId)
        } finally { f.close() }
    }
    @Test fun `pause resume and mute retain prepared timeline and position`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.decks[0].position=9000
            f.engine.setPaused(true); assertTrue(f.decks.none { it.playing })
            f.decks.forEach { it.events.clear() }; f.engine.setPaused(false)
            assertEquals(9000L, f.decks[0].position); assertEquals(listOf("play"), f.decks[0].events)
            f.engine.toggleMute(); advanceTimeBy(200); runCurrent(); assertTrue(f.engine.isMuted.value); assertTrue(f.decks[0].playing); assertEquals(0f,f.decks[0].gain,0f)
            f.decks.forEach { it.events.clear() }; f.engine.toggleMute()
            assertEquals(9000L, f.decks[0].position); assertTrue(f.decks[0].events.isEmpty())
        } finally { f.close() }
    }
    @Test fun `preview fades then loops to relative zero without reloading`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); runCurrent()
            f.decks[0].position=24_950; f.decks[0].events.clear()
            advanceTimeBy(200); runCurrent()
            assertEquals(0L, f.decks[0].position); assertTrue("seek:0" in f.decks[0].events)
            assertFalse(f.decks[0].events.any { it.startsWith("load:") })
            assertFalse("Looping must not re-request playback focus", "play" in f.decks[0].events)
            assertEquals(1f, f.decks[0].gain, 0f)
        } finally { f.close() }
    }
    @Test fun `mute during loop cancels gain writes until unmuted`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); runCurrent()
            f.decks[0].position=24_950; advanceTimeBy(40); runCurrent(); f.engine.setMuted(true)
            advanceTimeBy(500); runCurrent()
            assertTrue(f.decks.all { it.gain==0f })
        } finally { f.close() }
    }
    @Test fun `buffering keeps outgoing audible until ready`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.decks[1].ready=Player.STATE_BUFFERING
            f.engine.onCardChanged(card("b")); runCurrent(); advanceTimeBy(200); runCurrent()
            assertEquals(1f, f.decks[0].gain, 0f); assertEquals(0f, f.decks[1].gain, 0f)
            f.decks[1].ready=Player.STATE_READY; advanceTimeBy(500); runCurrent()
            assertNull(f.decks[0].item)
        } finally { f.close() }
    }
    @Test fun `standby hook is prepared silently and reused on transition`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false); f.engine.onCardChanged(card("a"))
            f.engine.prebuffer(card("b"))
            assertEquals("b",f.decks[1].item!!.mediaId)
            assertEquals(32_000L,f.decks[1].item!!.clippingConfiguration.startPositionMs)
            assertFalse(f.decks[1].playing);assertEquals(0f,f.decks[1].gain,0f)
            f.decks[1].events.clear();f.engine.onCardChanged(card("b"))
            assertFalse(f.decks[1].events.any { it.startsWith("load:") || it=="prepare" })
            advanceTimeBy(420);runCurrent();assertTrue(f.decks[1].playing)
        } finally { f.close() }
    }
    @Test fun `muted transitions retain timelines without restoring audible gain`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.setPaused(false);f.engine.onCardChanged(card("a"));f.engine.setMuted(true)
            advanceTimeBy(200);runCurrent();f.engine.onCardChanged(card("b"))
            advanceTimeBy(500);runCurrent()
            assertEquals("b",f.engine.currentlyPlayingTrackId)
            assertTrue(f.decks[1].playing);assertTrue(f.decks.all { it.gain==0f })
        } finally { f.close() }
    }
    @Test fun `null and invalid audio clear both decks and close is idempotent`() = runTest {
        val f = Fixture(backgroundScope)
        f.engine.setPaused(false); f.engine.onCardChanged(card("a")); f.engine.onCardChanged(null)
        assertNull(f.engine.currentlyPlayingTrackId); assertTrue(f.decks.all { it.item==null && !it.playing })
        f.engine.onCardChanged(ReplayCard("bad","http://example.invalid/audio"))
        assertNull(f.engine.currentlyPlayingTrackId)
        f.engine.onCardChanged(card("b")); f.close(); f.close(); advanceTimeBy(1000); runCurrent()
        assertTrue(f.decks.all { it.released && it.events.count { e -> e=="release" }==1 })
    }
}
