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
        var volume = 0.75f
        var previous = 0
        var playing = false
        var plays = 0
        var pauses = 0
        var items = 1
        var managedFocus: Boolean? = null
        var next = true
        var nexts = 0
        var state = Player.STATE_READY
        var prepares = 0
        var failPause = false
        var failPlay = false
        var failRead = false
        val listeners = mutableListOf<Player.Listener>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "addListener" -> { listeners += args!![0] as Player.Listener; null }
                "removeListener" -> { listeners -= args!![0] as Player.Listener; null }
                "play" -> { if (failPlay) throw IllegalStateException("released deck"); playing = true; plays++; null }
                "pause" -> { if (failPause) throw IllegalStateException("released deck"); playing = false; pauses++; null }
                "stop" -> { playing = false; null }
                "clearMediaItems" -> { items = 0; playing = false; null }
                "setAudioAttributes" -> { managedFocus = args!![1] as Boolean; null }
                "getPlayWhenReady", "isPlaying" -> { if (failRead) throw IllegalStateException("released deck"); playing }
                "getMediaItemCount" -> items
                "getVolume" -> volume
                "setVolume" -> { volume = args!![0] as Float; null }
                "hasPreviousMediaItem" -> true
                "seekToPreviousMediaItem", "seekToPrevious" -> { previous++; null }
                "hasNextMediaItem" -> next
                "seekToNextMediaItem" -> { nexts++; null }
                "getPlaybackState" -> state
                "prepare" -> { prepares++; state = Player.STATE_READY; null }
                "getPlayerError" -> null
                "getApplicationLooper" -> android.os.Looper.getMainLooper()
                // Fail unexpected accesses so focus and queue commands remain explicit.
                else -> error("Unexpected player access: ${method.name}")
            }
        } as Player
    }
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun audio(grant: Boolean = true): AudioManager = context.getSystemService(AudioManager::class.java).also {
        shadowOf(it).setNextFocusRequestResponse(if (grant) AudioManager.AUDIOFOCUS_REQUEST_GRANTED else AudioManager.AUDIOFOCUS_REQUEST_FAILED)
    }

    @Test fun `microphone capture pauses and waits for focus return before resuming`() = runTest {
        audio(); val deck = Deck(); var recording = false
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false,
            recordingSignal = { recording }).use { focus ->
            focus.play()
            recording = true; focus.refreshCallState()
            assertFalse(deck.playing); assertFalse(focus.allowsCrossfade)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            recording = false; focus.refreshCallState()
            assertFalse(deck.playing)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertTrue(deck.playing)
        }
    }

    @Test fun `manual pause during microphone capture cancels automatic resume`() = runTest {
        audio(); val deck = Deck(); var recording = false
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false,
            recordingSignal = { recording }).use { focus ->
            focus.play(); recording = true; focus.refreshCallState()
            focus.sessionPlayer.pause()
            recording = false; focus.refreshCallState()
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing)
        }
    }

    @Test fun `voice note ducks once restores volume and manual pause cancels resume`() = runTest {
        audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.play()
            repeat(2) { focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) }
            assertTrue(deck.playing)
            assertEquals(0.15f, deck.volume, 0.001f)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertEquals(0.75f, deck.volume, 0.001f)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
            focus.pause()
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing)
            assertEquals(0.75f, deck.volume, 0.001f)
        }
    }

    @Test fun `previous selects track and starts paused player`() = runTest {
        audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.sessionPlayer.seekToPreviousMediaItem()
            assertEquals(1, deck.previous)
            assertTrue(deck.playing)
        }
    }

    @Test fun `other audio pauses on every focus loss and resumes only once on gain`() = runTest {
        audio()
        val deck = Deck(); var cancelled = 0
        CallAwareAudioFocus(context, deck.player, backgroundScope, { cancelled++ }, { false }, false).use { focus ->
            assertEquals(AudioAttributes.USAGE_MEDIA, focus.focusRequest.audioAttributes.usage)
            assertEquals(AudioAttributes.CONTENT_TYPE_MUSIC, focus.focusRequest.audioAttributes.contentType)
            assertTrue(focus.focusRequest.willPauseWhenDucked())
            for (event in listOf(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS)) {
                focus.play()
                val before = deck.plays
                focus.onFocusChanged(event); focus.onFocusChanged(event)
                assertFalse(deck.playing)
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN); focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
                assertTrue(deck.playing); assertEquals(before + 1, deck.plays)
            }
            assertEquals(2, cancelled)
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

    @Test fun `manual pause during other audio cancels resume and paused music never autostarts`() = runTest {
        audio()
        for (initiallyPlaying in listOf(false, true)) {
            val deck = Deck()
            CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
                if (initiallyPlaying) focus.play()
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
                focus.sessionPlayer.pause()
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
                assertFalse(deck.playing)
                assertEquals(if (initiallyPlaying) 1 else 0, deck.plays)
            }
        }
    }
    @Test fun `call ending while another app holds focus waits until focus gain`() = runTest {
        audio()
        val deck = Deck(); var call = false
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
            focus.play(); call = true; focus.refreshCallState()
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            call = false; focus.refreshCallState()
            assertFalse(deck.playing)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertTrue(deck.playing); assertEquals(2, deck.plays)
        }
    }
    @Test fun `next while paused advances prepares idle player and plays through session focus boundary`() = runTest {
        audio()
        val deck = Deck().apply { state = Player.STATE_IDLE }
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.sessionPlayer.seekToNextMediaItem()
            assertEquals(1, deck.nexts); assertEquals(1, deck.prepares)
            assertTrue(deck.playing); assertEquals(1, deck.plays)
        }
    }
    @Test fun `next at queue end is a no op while next during a call waits for call end`() = runTest {
        audio()
        val deck = Deck().apply { next = false }; var call = true
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { call }, monitor = false).use { focus ->
            focus.sessionPlayer.seekToNext()
            assertEquals(0, deck.nexts); assertEquals(0, deck.plays)
            deck.next = true
            focus.sessionPlayer.seekToNext()
            assertEquals(1, deck.nexts); assertFalse(deck.playing)
            call = false; focus.refreshCallState()
            assertTrue(deck.playing); assertEquals(1, deck.plays)
        }
    }
    @Test fun `player runtime failure on interruption or resume does not escape focus callback`() = runTest {
        audio()
        for (pauseFails in listOf(true, false)) {
            val deck = Deck()
            CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
                focus.play(); deck.failPause = pauseFails
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
                deck.failPause = false; deck.failPlay = true
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
                focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
                assertEquals(1, deck.plays)
            }
        }
    }

    @Test fun `focus callback tolerates released player state and does not resume stale intent`() = runTest {
        audio()
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.play(); deck.failRead = true
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            deck.failRead = false; deck.playing = false
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertEquals(1, deck.plays); assertFalse(deck.playing)
        }
    }
    @Test fun `next cannot bypass denied audio focus or turn a later gain into autoplay`() = runTest {
        audio(false)
        val deck = Deck()
        CallAwareAudioFocus(context, deck.player, backgroundScope, callSignal = { false }, monitor = false).use { focus ->
            focus.sessionPlayer.seekToNextMediaItem()
            assertEquals(1, deck.nexts); assertFalse(deck.playing)
            focus.onFocusChanged(AudioManager.AUDIOFOCUS_GAIN)
            assertFalse(deck.playing); assertEquals(0, deck.plays)
        }
    }

}
