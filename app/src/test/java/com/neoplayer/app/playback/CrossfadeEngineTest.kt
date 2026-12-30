package com.neoplayer.app.playback

import org.junit.Assert.*
import org.junit.Test

class CrossfadeEngineTest {
    private class Deck : CrossfadeDeck {
        override var positionMs = 0L
        override var durationMs = 100_000L
        override var ready = true
        override var playing = true
        override var failed = false
        override var volume = 0.8f
        var releases = 0
        var plays = 0
        var startsImmediately = true
        var seeks = mutableListOf<Long>()
        var onSeek: () -> Unit = {}
        override fun play() { playing = startsImmediately; plays++ }
        override fun seek(positionMs: Long) { this.positionMs = positionMs; seeks += positionMs; onSeek() }
        override fun release() { playing = false; releases++ }
    }

    private class Fixture {
        val primary = Deck()
        val preview = Deck().apply { playing = false }
        var prepares = 0
        var preparedIndex = -1
        val engine = CrossfadeEngine(primary) { index ->
            prepares++
            preparedIndex = index
            preview
        }
        fun tick(
            now: Long = 0, seconds: Int = 4, suppressed: Boolean = false,
            index: Int = 0, next: Int = 1, repeatOne: Boolean = false,
            identity: Any = listOf("a", "b"), local: Boolean = true
        ) = engine.tick(now, seconds, suppressed, index, next, repeatOne, identity, local)
        fun start() { primary.positionMs = 96_000; tick() }
        fun halfway() { start(); primary.positionMs = 98_000; preview.positionMs = 2000; tick() }
    }

    @Test fun `asynchronous incoming start keeps primary audible until playing callback`() {
        val f = Fixture(); f.preview.startsImmediately = false
        f.start()
        assertEquals(0, f.preview.releases)
        assertEquals(0.8f, f.primary.volume, 0.001f)
        f.tick(now = 100)
        assertEquals(0, f.preview.releases)
        f.preview.playing = true; f.preview.positionMs = 2000; f.primary.positionMs = 98000
        f.tick(now = 200)
        assertEquals(0.4f, f.primary.volume, 0.001f)
    }

    @Test fun `incoming start timeout restores primary and never retries source`() {
        val f = Fixture(); f.preview.startsImmediately = false; f.start()
        f.tick(now = 1001); f.tick(now = 1100)
        assertEquals(1, f.preview.releases); assertEquals(1, f.prepares)
        assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `changing next queue target cancels wrong incoming track`() {
        val f = Fixture(); f.halfway(); f.tick(next = 2)
        assertEquals(1, f.preview.releases)
        assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `smooth overlap remains monotonic complementary and inside user headroom`() {
        val f = Fixture(); f.start(); var previous = 0f
        for (position in 0L..4000L step 100L) {
            f.preview.positionMs = position; f.primary.positionMs = 96000 + position
            f.tick(now = position)
            assertTrue(f.preview.volume >= previous)
            assertTrue(f.preview.volume in 0f..0.8f)
            assertEquals(0.8f, f.preview.volume + f.primary.volume, 0.001f)
            previous = f.preview.volume
        }
    }

    @Test fun `off does not construct a second player`() {
        val f = Fixture(); f.primary.positionMs = 99_000; f.tick(seconds = 0)
        assertEquals(0, f.prepares); assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `prepares silently ahead then ramps complementary gains`() {
        val f = Fixture(); f.primary.positionMs = 94_000; f.tick()
        assertEquals(1, f.prepares); assertEquals(0, f.preview.plays)
        assertEquals(0f, f.preview.volume, 0f)
        f.start(); assertEquals(1, f.preview.plays)
        f.primary.positionMs = 98_000; f.preview.positionMs = 2000; f.tick()
        assertEquals(0.4f, f.primary.volume, 0.001f)
        assertEquals(0.4f, f.preview.volume, 0.001f)
        assertEquals(0.8f, f.primary.volume + f.preview.volume, 0.001f)
    }

    @Test fun `natural handoff seeks to incoming position and releases only after ready`() {
        val f = Fixture(); f.halfway(); f.preview.positionMs = 4000
        f.primary.ready = false; f.primary.playing = false
        // Model the synchronous discontinuity callback caused by our own seek.
        f.primary.onSeek = { f.engine.onDiscontinuity() }
        f.engine.onAutomaticTransition(1, 4000)
        assertEquals(listOf(4000L), f.primary.seeks)
        f.tick(now = 4050, index = 1, next = -1)
        assertEquals(0, f.preview.releases)
        f.primary.ready = true; f.primary.playing = true
        f.tick(now = 4100, index = 1, next = -1)
        assertEquals(1, f.preview.releases)
        assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `deferred internal seek callback does not cancel handoff but manual seek does`() {
        val f = Fixture(); f.halfway(); f.primary.ready = false
        f.engine.onAutomaticTransition(1, 100)
        f.engine.onDiscontinuity(1, f.preview.positionMs)
        assertEquals(0, f.preview.releases)
        f.engine.onDiscontinuity(1, 50_000)
        assertEquals(1, f.preview.releases)
    }

    @Test fun `handoff timeout cannot leave primary muted or a preview playing`() {
        val f = Fixture(); f.halfway(); f.engine.onAutomaticTransition(1, 100)
        f.primary.ready = false
        f.tick(now = 2201, index = 1)
        assertEquals(1, f.preview.releases); assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `manual seek skip and stop restore volume and release exactly once`() {
        val f = Fixture(); f.halfway(); f.engine.onDiscontinuity(); f.engine.cancel()
        assertEquals(1, f.preview.releases); assertFalse(f.preview.playing)
        assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `pause disables overlap`() {
        val f = Fixture(); f.halfway(); f.primary.playing = false; f.tick()
        assertEquals(1, f.preview.releases); assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `turning off mid fade releases preview`() {
        val f = Fixture(); f.halfway(); f.tick(seconds = 0)
        assertEquals(1, f.preview.releases); assertEquals(0.8f, f.primary.volume, 0.001f)
    }

    @Test fun `end of track sleep suppresses preparation and cancels active overlap`() {
        val f = Fixture(); f.primary.positionMs = 96_000; f.tick(suppressed = true)
        assertEquals(0, f.prepares)
        f.start(); f.tick(suppressed = true)
        assertEquals(1, f.preview.releases)
    }

    @Test fun `repeat one and end of queue do not crossfade`() {
        val f = Fixture(); f.primary.positionMs = 96_000
        f.tick(repeatOne = true); f.tick(next = -1); f.tick(next = 0)
        assertEquals(0, f.prepares)
    }

    @Test fun `uses resolved shuffle or repeat all next index not sequential index`() {
        val f = Fixture(); f.primary.positionMs = 96_000; f.tick(index = 3, next = 0)
        assertEquals(0, f.preparedIndex)
    }

    @Test fun `queue edits cancel while identical metadata-only identity does not`() {
        val f = Fixture(); f.halfway(); f.tick(identity = listOf("a", "b"))
        assertEquals(0, f.preview.releases)
        f.tick(identity = listOf("a", "c")); assertEquals(1, f.preview.releases)
    }

    @Test fun `preview error or buffering falls back without retry storm`() {
        for (error in listOf(true, false)) {
            val f = Fixture(); f.halfway()
            if (error) f.preview.failed = true else f.preview.ready = false
            f.tick(); f.tick()
            assertEquals(1, f.preview.releases); assertEquals(1, f.prepares)
            assertEquals(0.8f, f.primary.volume, 0.001f)
        }
    }

    @Test fun `unknown duration and nonlocal streams are not overlapped`() {
        val f = Fixture(); f.primary.durationMs = -1; f.tick()
        f.primary.durationMs = 100_000; f.primary.positionMs = 96_000; f.tick(local = false)
        assertEquals(0, f.prepares)
    }

    @Test fun `short songs clamp fade to half their duration`() {
        val f = Fixture(); f.primary.durationMs = 4000; f.primary.positionMs = 2000
        f.preview.durationMs = 2000; f.tick(seconds = 12)
        assertEquals(0, f.preview.plays)
        f.primary.positionMs = 3000; f.tick(seconds = 12)
        assertEquals(1, f.preview.plays)
        f.preview.positionMs = 500; f.primary.positionMs = 3500; f.tick(seconds = 12)
        assertEquals(0.4f, f.primary.volume, 0.001f)
    }

    @Test fun `late decoder readiness shortens overlap rather than rewinding`() {
        val f = Fixture(); f.preview.ready = false; f.primary.positionMs = 96_000; f.tick()
        f.primary.positionMs = 99_000; f.preview.ready = true; f.tick()
        f.preview.positionMs = 500; f.primary.positionMs = 99_500; f.tick()
        assertEquals(0.4f, f.primary.volume, 0.001f); assertTrue(f.primary.seeks.isEmpty())
    }

    @Test fun `unexpected automatic transition cancels rather than mixing wrong track`() {
        val f = Fixture(); f.halfway(); f.engine.onAutomaticTransition(2, 100)
        assertEquals(1, f.preview.releases); assertTrue(f.primary.seeks.isEmpty())
    }

    @Test fun `factory failure leaves primary alone and only tries once per source`() {
        val primary = Deck().apply { positionMs = 96_000 }
        var calls = 0
        val engine = CrossfadeEngine(primary) { calls++; error("decoder unavailable") }
        repeat(2) { engine.tick(0, 4, false, 0, 1, false, "queue", true) }
        assertEquals(1, calls); assertEquals(0.8f, primary.volume, 0.001f)
    }
}
