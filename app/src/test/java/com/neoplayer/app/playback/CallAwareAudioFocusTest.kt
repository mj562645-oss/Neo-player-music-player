package com.neoplayer.app.playback

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import java.lang.reflect.Proxy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CallAwareAudioFocusTest {
    private class Deck {
        var playing = false
        var plays = 0
        var pauses = 0
        var items = 1
        var managedFocus: Boolean? = null
        val listeners = mutableListOf<Player.Listener>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "addListener" -> { listeners += args!![0] as Player.Listener; null }
                "removeListener" -> { listeners -= args!![0] as Player.Listener; null }
                "play" -> { playing = true; plays++; null }
                "pause" -> { playing = false; pauses++; null }
                "stop" -> { playing = false; null }
                "clearMediaItems" -> { items = 0; playing = false; null }
                "setAudioAttributes" -> { managedFocus = args!![1] as Boolean; null }
                "getPlayWhenReady", "isPlaying" -> playing
                "getMediaItemCount" -> items
                "getPlayerError" -> null
                "getApplicationLooper" -> android.os.Looper.getMainLooper()
                // Reading/writing volume would fail: focus handling must never duck or restore it.
                else -> error("Unexpected player access: ${method.name}")
            }
        } as Player
    }
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun audio(grant: Boolean = true): AudioManager = context.getSystemService(AudioManager::class.java).also {
        shadowOf(it).setNextFocusRequestResponse(if (grant) AudioManager.AUDIOFOCUS_REQUEST_GRANTED else AudioManager.AUDIOFOCUS_REQUEST_FAILED)
    }

    @Test fun `music requests focus without platform ducking and non call focus losses never pause`() = runTest {
        audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            assertEquals(AudioAttributes.USAGE_MEDIA, focus.focusRequest.audioAttributes.usage)
            assertEquals(AudioAttributes.CONTENT_TYPE_MUSIC, focus.focusRequest.audioAttributes.contentType)
            assertTrue(focus.focusRequest.willPauseWhenDucked())
            focus.play()
            for (event in listOf(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_GAIN)) focus.onFocusChanged(event)
            assertTrue(deck.playing); assertEquals(1, deck.plays); assertEquals(0, deck.pauses)
        }
    }
    @Test fun `call pause and resume affect only the owned player and cancel crossfade`() = runTest {
        audio()
        val deck = Deck(); var call = false; var cancelled = 0
        CallAwareAudioFocus(context, deck.player, backgroundScope, { cancelled++ }, { call }, false).use { focus ->
            focus.sessionPlayer.play()
            call = true; focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            assertFalse(deck.playing); assertEquals(1, cancelled)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing)
            call = false; focus.refreshCallState(); focus.refreshCallState()
            assertTrue(deck.playing); assertEquals(2, deck.plays)
        }
    }
    @Test fun `controller pause even while already call paused cancels resume`() = runTest {
        audio()
        val deck = Deck(); var call = false
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
            focus.play(); call = true; focus.refreshCallState()
            focus.sessionPlayer.pause()
            call = false; focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing); assertEquals(1, deck.plays)
        }
    }
    @Test fun `call during paused playback and later focus gain never auto start`() = runTest {
        audio()
        val deck = Deck(); var call = true
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
            focus.refreshCallState(); call = false; focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing); assertEquals(0, deck.plays)
        }
    }
    @Test fun `play requested during a call waits and queue clear prevents resuming stale media`() = runTest {
        audio()
        val deck = Deck(); var call = true
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
            focus.sessionPlayer.playWhenReady = true
            assertFalse(deck.playing)
            focus.sessionPlayer.clearMediaItems()
            call = false; focus.refreshCallState()
            assertFalse(deck.playing); assertEquals(0, deck.plays)
        }
    }
    @Test fun `denied focus does not force playback or turn later focus gain into autoplay`() = runTest {
        audio(false)
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.play(); focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing); assertEquals(0, deck.plays)
        }
    }
    @Test fun `permission free audio modes identify ringing cellular and communication calls`() = runTest {
        val manager = audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, monitor = false).use { focus ->
            for (mode in listOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)) {
                manager.mode = mode
                assertTrue(focus.readCallSignal())
            }
            manager.mode = AudioManager.MODE_NORMAL
            assertFalse(focus.readCallSignal())
        }
    }
    @Test fun `headphone removal while call paused cancels resume and closes observers`() = runTest {
        audio()
        val deck = Deck(); var call = false
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }).use { focus ->
            focus.play(); call = true; focus.refreshCallState()
            context.sendBroadcast(android.content.Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            shadowOf(android.os.Looper.getMainLooper()).idle()
            call = false; focus.refreshCallState()
            assertFalse(deck.playing); assertEquals(1, deck.plays)
        }
        assertTrue(deck.listeners.isEmpty())
    }
    @Test fun `end of stream and explicit stop cancel pending call resume`() = runTest {
        audio()
        for (stop in listOf(false, true)) {
            val deck = Deck(); var call = false
            CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
                focus.play(); call = true; focus.refreshCallState()
                if (stop) focus.sessionPlayer.stop() else deck.listeners.forEach { it.onPlaybackStateChanged(Player.STATE_ENDED) }
                call = false; focus.refreshCallState()
                assertFalse(deck.playing); assertEquals(1, deck.plays)
            }
        }
    }
    @Test fun `session clients cannot reenable media3 automatic focus handling`() = runTest {
        audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.sessionPlayer.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            assertEquals(false, deck.managedFocus)
        }
    }

}
