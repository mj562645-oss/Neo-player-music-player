package com.neoplayer.app.playback

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PlaybackRetryTest {
    private fun player(events: MutableList<String>, state: Int, failed: Boolean = false, hasItem: Boolean = true): Player =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getCurrentMediaItem" -> if (hasItem) MediaItem.Builder().setMediaId("duplicate-occurrence").build() else null
                "getPlayerError" -> if (failed) PlaybackException("runtime", IllegalStateException(), PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK) else null
                "getPlaybackState" -> state
                "prepare" -> { events += "prepare"; null }
                "play" -> { events += "play"; null }
                else -> error("Retry must not mutate the timeline, seek, or pause: ${method.name}")
            }
        } as Player

    @Test fun `runtime failure prepares existing item before resuming`() {
        val events = mutableListOf<String>()
        assertTrue(retryPlayback(player(events, Player.STATE_IDLE, failed = true)))
        assertEquals(listOf("prepare", "play"), events)
    }
    @Test fun `idle player without error is prepared before retry`() {
        val events = mutableListOf<String>()
        assertTrue(retryPlayback(player(events, Player.STATE_IDLE)))
        assertEquals(listOf("prepare", "play"), events)
    }
    @Test fun `retry after asynchronous recovery cannot pause or reload healthy player`() {
        val events = mutableListOf<String>()
        val ready = player(events, Player.STATE_READY)
        assertTrue(retryPlayback(ready)); assertTrue(retryPlayback(ready))
        assertEquals(listOf("play", "play"), events)
    }
    @Test fun `empty timeline is not prepared or played`() {
        val events = mutableListOf<String>()
        assertFalse(retryPlayback(player(events, Player.STATE_IDLE, failed = true, hasItem = false)))
        assertTrue(events.isEmpty())
    }
}
