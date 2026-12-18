package com.neoplayer.app.playback

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class PlaybackStartTest {
    private fun item(id: Long) = MediaItem.Builder().setMediaId(id.toString())
        .setUri("https://example.invalid/$id.mp3").build()

    /** Only transport commands are available: consulting the controller's optimistic/old timeline
     * would fail this test rather than silently persisting the wrong snapshot.
     */
    private fun player(events: MutableList<String>, failPrepare: Boolean = false): Player =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "setMediaItems" -> {
                    assertEquals(3, args!!.size)
                    assertEquals(1, args[1])
                    assertEquals(0L, args[2])
                    events += "set"
                    null
                }
                "prepare" -> {
                    events += "prepare"
                    if (failPrepare) throw IllegalStateException("transport failed")
                    null
                }
                "play" -> { events += "play"; null }
                else -> error("Unexpected player access: ${method.name}")
            }
        } as Player

    @Test fun `set prepare and play are sent before a blocked queue write`() = runTest {
        val events = mutableListOf<String>()
        val writeGate = CompletableDeferred<Unit>()
        val job = launch {
            startPlayback(player(events), listOf(item(7), item(9)), 1,
                persist = { events += "persist"; writeGate.await() },
                onPersistenceError = { fail(it.message) })
        }
        runCurrent()
        assertEquals(listOf("set", "prepare", "play", "persist"), events)
        assertFalse(job.isCompleted)
        writeGate.complete(Unit)
        job.join()
    }

    @Test fun `persist requested duplicate local occurrences without reading controller timeline`() = runTest {
        var saved: List<Long>? = null
        startPlayback(player(mutableListOf()), listOf(item(-1), item(7), item(7), item(-2), item(9)), 1,
            persist = { saved = it }, onPersistenceError = { fail(it.message) })
        assertEquals(listOf(7L, 7L, 9L), saved)
    }

    @Test fun `stream only replacement clears old durable queue after starting`() = runTest {
        var saved = listOf(7L)
        startPlayback(player(mutableListOf()), listOf(item(-1), item(-2)), 1,
            persist = { saved = it }, onPersistenceError = { fail(it.message) })
        assertTrue(saved.isEmpty())
    }

    @Test fun `queue persistence failure cannot prevent play and is reported`() = runTest {
        val events = mutableListOf<String>()
        var failure: Exception? = null
        startPlayback(player(events), listOf(item(7), item(9)), 1,
            persist = { throw IOException("disk full") }, onPersistenceError = { failure = it })
        assertEquals(listOf("set", "prepare", "play"), events)
        assertEquals("disk full", failure?.message)
    }

    @Test fun `cancellation is not disguised as a queue save failure`() = runTest {
        try {
            startPlayback(player(mutableListOf()), listOf(item(7), item(9)), 1,
                persist = { throw CancellationException("cancelled") },
                onPersistenceError = { fail("Cancellation was swallowed") })
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }

    @Test fun `transport errors propagate without issuing play or persistence`() = runTest {
        val events = mutableListOf<String>()
        try {
            startPlayback(player(events, failPrepare = true), listOf(item(7), item(9)), 1,
                persist = { fail("Must not save failed transport") }, onPersistenceError = { fail(it.message) })
            fail("Expected transport failure")
        } catch (_: IllegalStateException) { }
        assertEquals(listOf("set", "prepare"), events)
    }

    @Test fun `startup restore may fill only an untouched empty paused player`() {
        val guard = PlaybackRestoreGuard()
        val revision = guard.revision
        assertTrue(guard.mayRestore(revision, false, false))
        assertFalse(guard.mayRestore(revision, true, false))
        assertFalse(guard.mayRestore(revision, false, true))
        guard.onPlayerMutation()
        assertFalse(guard.mayRestore(revision, false, false))
    }

    @Test fun `late restore cannot replace a new queue or pause it after suspension`() = runTest {
        val guard = PlaybackRestoreGuard()
        val revision = guard.revision
        val readGate = CompletableDeferred<Unit>()
        var restored = false
        val restore = launch {
            readGate.await()
            if (guard.mayRestore(revision, false, false)) restored = true
        }
        runCurrent()
        // A new queue was installed and even cleared again while startup queried Room.
        guard.onPlayerMutation()
        guard.onPlayerMutation()
        readGate.complete(Unit)
        restore.join()
        assertFalse(restored)
    }
}
