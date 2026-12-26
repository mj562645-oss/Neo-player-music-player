package com.neoplayer.app.playback

import android.app.Application
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.neoplayer.app.ui.stats.ReplaySlide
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
class CrossfadeStoryAudioControllerTest {
    private fun slide(id: Long, page: Int = 0) = ReplaySlide("page-$page", id,
        Uri.parse("content://media/external/audio/media/$id"), 32_000, 100_000)
    private class Deck {
        val events = mutableListOf<String>()
        var item: MediaItem? = null
        var gain = 0f
        var playing = false
        var ready = Player.STATE_READY
        var repeats = 0
        var released = false
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "setRepeatMode" -> { repeats = args!![0] as Int; null }
                "setVolume" -> { gain = args!![0] as Float; null }
                "getVolume" -> gain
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
        val engine = CrossfadeStoryAudioController(scope) { decks[next++].player }
        override fun close() = engine.close()
    }
    @Test fun `initial slide prepares clipped loop at full volume`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false)
            assertEquals(1L, f.engine.activeTrackId)
            assertEquals(Player.REPEAT_MODE_ONE, f.decks[0].repeats)
            assertEquals(Player.REPEAT_MODE_ONE, f.decks[1].repeats)
            assertEquals(32_000L, f.decks[0].item!!.clippingConfiguration.startPositionMs)
            assertEquals(47_000L, f.decks[0].item!!.clippingConfiguration.endPositionMs)
            assertEquals(1f, f.decks[0].gain, 0f); assertTrue(f.decks[0].playing)
        } finally { f.close() }
    }
    @Test fun `same track across slides sends no player commands`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false)
            f.decks.forEach { it.events.clear() }
            f.engine.onSlideChanged(slide(1, 1).copy(hookStartMs = 60_000), false)
            assertTrue(f.decks.all { it.events.isEmpty() })
            assertEquals(32_000L, f.decks[0].item!!.clippingConfiguration.startPositionMs)
        } finally { f.close() }
    }
    @Test fun `different track swaps controls immediately then uses equal power midpoint`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(slide(2), false)
            assertEquals(2L, f.engine.activeTrackId); assertSame(f.decks[1].player, f.engine.activePlayer)
            runCurrent(); advanceTimeBy(250); runCurrent()
            assertEquals(0.7071f, f.decks[0].gain, 0.001f)
            assertEquals(0.7071f, f.decks[1].gain, 0.001f)
            advanceTimeBy(250); runCurrent()
            assertNull(f.decks[0].item); assertFalse(f.decks[0].playing)
            assertEquals(1f, f.decks[1].gain, 0f)
        } finally { f.close() }
    }
    @Test fun `same track during fade does not cancel or restart ramp`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(slide(2), false)
            runCurrent(); advanceTimeBy(100); runCurrent()
            val gain = f.decks[1].gain
            f.engine.onSlideChanged(slide(2, 3), false)
            assertEquals(gain, f.decks[1].gain, 0f)
            advanceTimeBy(400); runCurrent(); assertNull(f.decks[0].item)
        } finally { f.close() }
    }
    @Test fun `rapid A B C changes cannot clear the newest active item`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(slide(2), false)
            runCurrent(); advanceTimeBy(100)
            f.engine.onSlideChanged(slide(3), false)
            runCurrent(); advanceTimeBy(600); runCurrent()
            assertEquals(3L, f.engine.activeTrackId)
            assertEquals("3", f.decks[0].item!!.mediaId); assertNull(f.decks[1].item)
            assertTrue(f.decks[0].playing)
        } finally { f.close() }
    }
    @Test fun `hold pauses both decks and resumes without reloading`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.setPaused(true)
            assertTrue(f.decks.none { it.playing })
            f.decks[0].events.clear(); f.engine.setPaused(false)
            assertEquals(listOf("play"), f.decks[0].events)
        } finally { f.close() }
    }
    @Test fun `mute cancels fade and cannot be undone by stale ramp`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(slide(2), false)
            runCurrent(); advanceTimeBy(100); f.engine.setMuted(true)
            advanceTimeBy(1000); runCurrent()
            assertTrue(f.decks.none { it.playing }); assertTrue(f.decks.all { it.gain == 0f })
            f.decks[1].events.clear(); f.engine.setMuted(false)
            assertEquals(listOf("play"), f.decks[1].events)
        } finally { f.close() }
    }
    @Test fun `initial muted slide stays prepared but silent until unmute`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), true)
            assertNotNull(f.decks[0].item); assertFalse(f.decks[0].playing)
            f.engine.setMuted(false); assertTrue(f.decks[0].playing)
        } finally { f.close() }
    }
    @Test fun `incoming buffering retains outgoing until ready`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.decks[1].ready = Player.STATE_BUFFERING
            f.engine.onSlideChanged(slide(2), false); runCurrent(); advanceTimeBy(200); runCurrent()
            assertEquals(1f, f.decks[0].gain, 0f); assertEquals(0f, f.decks[1].gain, 0f)
            f.decks[1].ready = Player.STATE_READY; advanceTimeBy(600); runCurrent()
            assertNull(f.decks[0].item)
        } finally { f.close() }
    }
    @Test fun `null audio slide silences previous item and next song can start`() = runTest {
        val f = Fixture(backgroundScope)
        try {
            f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(null, false)
            assertNull(f.engine.activeTrackId); assertTrue(f.decks.all { it.item == null && !it.playing })
            f.engine.onSlideChanged(slide(2), false); assertEquals(2L, f.engine.activeTrackId)
        } finally { f.close() }
    }
    @Test fun `closing releases both decks once and cancels all late writes`() = runTest {
        val f = Fixture(backgroundScope)
        f.engine.onSlideChanged(slide(1), false); f.engine.onSlideChanged(slide(2), false)
        runCurrent(); f.close(); f.close(); advanceTimeBy(1000); runCurrent()
        assertTrue(f.decks.all { it.released && it.events.count { e -> e == "release" } == 1 })
    }
    @Test fun `equal power envelope keeps unit energy throughout ramp`() {
        for (step in 0..20) {
            val (incoming, outgoing) = equalPowerStoryGains(step / 20f)
            assertEquals(1f, incoming * incoming + outgoing * outgoing, 0.00001f)
        }
    }
    @Test fun `main session restoration callback runs at most once`() {
        val calls = mutableListOf<Boolean>(); val handoff = ReplaySessionHandoff()
        handoff.attach { calls += it }; handoff.close(true); handoff.close(false)
        assertEquals(listOf(true), calls)
    }
    @Test fun `late pause acquisition after disposal is restored once`() {
        val calls = mutableListOf<Boolean>(); val handoff = ReplaySessionHandoff()
        handoff.close(true); handoff.attach { calls += it }; handoff.close(true)
        assertEquals(listOf(true), calls)
    }
    @Test fun `unsafe disposal never requests main session resume`() {
        val calls = mutableListOf<Boolean>(); val handoff = ReplaySessionHandoff()
        handoff.close(false); handoff.attach { calls += it }
        assertEquals(listOf(false), calls)
    }
}
