package com.neoplayer.app.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.neoplayer.app.ui.replaystory.ReplayCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Main-thread only. Two private decks, one focus owner; never mutates the library MediaSession. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class NeoRecapAudioEngine internal constructor(parentScope: CoroutineScope, playerFactory: () -> Player) : AutoCloseable {
    private val scope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    private val players = List(2) { playerFactory().apply { volume = 0f; repeatMode = Player.REPEAT_MODE_OFF } }
    private val gains = floatArrayOf(0f, 0f)
    private var active = 0
    private val activeDeck get() = players[active]
    private var crossfadeJob: Job? = null
    private var loopJob: Job? = null
    private var muteJob: Job? = null
    private var muteGain = 1f
    private var preparedCard: ReplayCard? = null
    private var pendingCard: ReplayCard? = null
    private var focus: CallAwareAudioFocus? = null
    private var focusGain = 1f
    private var paused = true
    private var closed = false
    private var interrupted = false
    private var windowMs = 25_000L
    private val playing = MutableStateFlow(false)
    val isPlaying = playing.asStateFlow()
    private val muted = MutableStateFlow(false)
    val isMuted = muted.asStateFlow()
    var currentlyPlayingTrackId: String? = null; private set
    val canRestoreLibrary: Boolean get() {
        focus?.refreshCallState()
        return !interrupted && focus?.allowsCrossfade != false
    }

    constructor(context: Context, scope: CoroutineScope) : this(scope, {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        }
    }) {
        val group = object : ForwardingPlayer(players[0]) {
            override fun getPlayWhenReady() = players.any { it.playWhenReady }
            override fun getMediaItemCount() = activeDeck.mediaItemCount
            override fun getPlaybackState() = activeDeck.playbackState
            override fun getPlayerError() = activeDeck.playerError
            override fun play() { if (mayPlay()) { activeDeck.play(); if (loopJob?.isActive != true && crossfadeJob?.isActive != true) startLoop() } }
            override fun pause() { settle(); players.forEach { it.pause() } }
            override fun getVolume() = focusGain
            override fun setVolume(volume: Float) { focusGain = volume; applyGains() }
        }
        focus = CallAwareAudioFocus(context.applicationContext, group, this.scope, onCallPause = {
            interrupted = true
            // Cancel overlap, but leave the active deck to the focus owner's duck/pause policy.
            settle()
            startLoop() // Ducking keeps the active deck running; a following focus pause cancels this.
        })
    }

    private val listeners = players.mapIndexed { index, _ -> object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { if(!closed) playing.value=activeDeck.isPlaying }
        override fun onPlayerError(error: PlaybackException) {
            if (!closed && index == active) clear()
        }
    } }
    init { players.forEachIndexed { i, deck -> deck.addListener(listeners[i]) } }

    private fun mayPlay() = !closed && !paused
    private fun applyGains() {
        if (!closed) players.forEachIndexed { i, deck ->
            deck.volume = (gains[i] * focusGain * muteGain).coerceIn(0f, 1f)
        }
    }
    private fun cancelJobs() {
        crossfadeJob?.cancel(); crossfadeJob = null
        loopJob?.cancel(); loopJob = null
    }
    private fun settle() {
        cancelJobs()
        if (closed) return
        preparedCard = null
        players[1 - active].pause(); players[1 - active].clearMediaItems()
        gains[active] = 1f; gains[1 - active] = 0f; applyGains()
    }
    private fun start() {
        if (!mayPlay() || activeDeck.mediaItemCount == 0) return
        val owner = focus
        if (owner == null) activeDeck.play() else owner.play()
        startLoop()
    }
    fun setPaused(value: Boolean) {
        if (closed || value == paused) return
        paused = value
        if (value) { settle(); focus?.pause(); players.forEach { it.pause() } } else start()
    }
    fun setMuted(value: Boolean) {
        if (closed || muted.value == value) return
        muted.value = value
        muteJob?.cancel()
        val from = muteGain
        muteJob = scope.launch {
            for (step in 1..8) {
                muteGain = from + ((if (value) 0f else 1f) - from) * step / 8f
                applyGains(); delay(20)
            }
        }
    }

    fun toggleMute() = setMuted(!muted.value)

    /** Prepare the next clipped hook without taking focus or starting playback. */
    fun prebuffer(card: ReplayCard?) {
        if (closed || card == null || card.trackId == currentlyPlayingTrackId) return
        if (crossfadeJob?.isActive == true) { pendingCard=card; return }
        val uri = card.trackUri ?: return
        if (android.net.Uri.parse(uri).scheme !in setOf("content", "file", "https")) return
        if (preparedCard == card) return
        val deck = players[1 - active]
        deck.pause(); gains[1 - active] = 0f; applyGains()
        load(deck, card); preparedCard = card
    }
    private fun load(deck: Player, card: ReplayCard) {
        val length = card.previewDurationMs.coerceIn(1L, 120_000L)
        val offset = card.startOffsetMs.coerceIn(0L, Long.MAX_VALUE - length)
        deck.setMediaItem(MediaItem.Builder().setMediaId(card.trackId ?: card.trackUri.orEmpty()).setUri(card.trackUri!!)
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(offset).setEndPositionMs(offset + length).build()).build())
        deck.prepare()
        deck.seekTo(0L) // Relative zero is the clipped hook, not the start of the file.
    }

    /** Same identity is a strict no-op, even during a ramp and even if another card has a new offset. */
    fun onCardChanged(card: ReplayCard?) {
        if (closed) return
        val selection = card ?: run { clear(); return }
        val uri = selection.trackUri?.takeIf { android.net.Uri.parse(it).scheme in setOf("content", "file", "https") }
        val id = selection.trackId?.takeIf { it.isNotBlank() } ?: uri
        if (uri == null || id == null) { clear(); return }
        if (id == currentlyPlayingTrackId) return
        val initial = currentlyPlayingTrackId == null
        cancelJobs()
        // During rapid swipes keep the louder audible deck, not an incoming decoder still at zero.
        if (!initial && gains[1 - active] > gains[active]) active = 1 - active
        val outgoing = active
        val outgoingGain = gains[outgoing]
        val incoming = if (initial) active else 1 - active
        val reuse = !initial && preparedCard == selection
        if (!reuse) { players[incoming].pause(); players[incoming].clearMediaItems(); load(players[incoming], selection) }
        preparedCard = null
        gains[incoming] = 0f
        windowMs = selection.previewDurationMs.coerceIn(1L, 120_000L)
        active = incoming; currentlyPlayingTrackId = id
        playing.value = activeDeck.isPlaying
        gains[incoming] = if (initial) 1f else 0f
        applyGains(); start()
        if (initial || !mayPlay()) { settle(); if (mayPlay()) startLoop(); return }
        // start() may start a loop monitor, but only the crossfade may write gains during this ramp.
        loopJob?.cancel(); loopJob = null
        crossfadeJob = scope.launch {
            var waits = 0
            while (isActive && players[incoming].playbackState != Player.STATE_READY && waits++ < 100) delay(20)
            if (!mayPlay() || players[incoming].playbackState != Player.STATE_READY) {
                settle(); players.forEach { it.pause() }; return@launch
            }
            if (focus?.allowsCrossfade == false) { settle(); startLoop(); return@launch }
            for (step in 0..20) {
                val (inGain, outGain) = equalPowerStoryGains(step / 20f)
                gains[incoming] = inGain; gains[outgoing] = outGain * outgoingGain; applyGains()
                if (step < 20) delay(20) // 400ms after the incoming decoder is ready.
            }
            players[outgoing].pause(); players[outgoing].clearMediaItems()
            gains[outgoing] = 0f; gains[incoming] = 1f; applyGains()
            crossfadeJob = null; startLoop()
            pendingCard?.let { pendingCard=null; prebuffer(it) }
        }
    }

    /** ExoPlayer's clipped timeline is relative to the configured start, so seekTo(0) means hook start. */
    private fun startLoop() {
        loopJob?.cancel()
        if (!mayPlay() || currentlyPlayingTrackId == null) return
        loopJob = scope.launch {
            while (isActive) {
                delay(20)
                if (!mayPlay() || !activeDeck.playWhenReady || crossfadeJob?.isActive == true) continue
                val duration = activeDeck.duration.takeIf { it > 0 && it != C.TIME_UNSET }?.coerceAtMost(windowMs) ?: windowMs
                val ramp = minOf(80L, duration / 4).coerceAtLeast(1L)
                if (activeDeck.playbackState != Player.STATE_ENDED && (!activeDeck.isPlaying || activeDeck.currentPosition < duration - ramp)) continue
                for (step in 1..4) { gains[active] = 1f - step / 4f; applyGains(); delay(ramp / 4 + 1) }
                activeDeck.seekTo(0L)
                // playWhenReady is retained across the seek, including ENDED. Do not request
                // focus again here: a loop must not steal it back from a ducking voice message.
                for (step in 1..4) { gains[active] = step / 4f; applyGains(); delay(ramp / 4 + 1) }
            }
        }
    }
    fun clear() {
        if (closed) return
        cancelJobs(); playing.value=false; preparedCard = null; pendingCard = null; focus?.pause(); players.forEach { it.pause(); it.clearMediaItems() }
        currentlyPlayingTrackId = null; gains.fill(0f); applyGains()
    }
    override fun close() {
        if (closed) return
        clear(); muteJob?.cancel(); closed = true; scope.cancel(); focus?.close()
        players.forEachIndexed { i, deck -> deck.removeListener(listeners[i]); deck.release() }
    }
}
