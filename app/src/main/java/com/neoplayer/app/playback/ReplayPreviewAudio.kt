package com.neoplayer.app.playback

import android.content.Context
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.*

/** Ephemeral local-only decks. Never writes queue/history or changes the library player's volume. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class ReplayPreviewAudio(context: Context, private val scope: CoroutineScope) : AutoCloseable {
    private val decks = Array(2) { ExoPlayer.Builder(context.applicationContext).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        volume = 0f
    } }
    private var active = 0
    private var master = 1f
    private val gains = floatArrayOf(0f, 0f)
    private var controlledPause = false
    var interrupted = false; private set
    private var transition: Job? = null
    private var closed = false
    private val group = object : ForwardingPlayer(decks[0]) {
        override fun getPlayWhenReady() = decks.any { it.playWhenReady }
        override fun getMediaItemCount() = decks[active].mediaItemCount
        override fun getPlaybackState() = decks[active].playbackState
        override fun getPlayerError() = decks[active].playerError
        override fun play() { if (!interrupted) decks[active].play() }
        override fun pause() { if (!controlledPause) interrupted = true; decks.forEach { it.pause() } }
        override fun getVolume() = master
        override fun setVolume(volume: Float) { master = volume; applyGains() }
    }
    private val focus = CallAwareAudioFocus(context.applicationContext, group, scope, onCallPause = {
        interrupted = true
        transition?.cancel()
        decks.forEach { it.pause() }
    })
    init {
        decks.forEach { deck -> deck.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                interrupted = true
                transition?.cancel()
                decks.forEach { it.pause() }
            }
        }) }
    }
    private var slideRemainingMs = 15_000L
    fun setSlideRemaining(remainingMs: Long) { slideRemainingMs = remainingMs.coerceAtLeast(0) }
    private val clipLengths = LongArray(2) { 15_000L }
    private val envelope = scope.launch {
        while (isActive && !closed) { applyGains(); delay(20) }
    }
    private fun applyGains() { decks.forEachIndexed { index, deck ->
        val remaining = minOf(slideRemainingMs, (clipLengths[index] - deck.currentPosition).coerceAtLeast(0))
        val tail = replayFadeGain(remaining)
        deck.volume = (gains[index] * master * tail).coerceIn(0f, 1f)
    } }


    fun sample(track: TrackEntity?, startMs: Long, fadeMs: Long = 500L) {
        transition?.cancel()
        if (closed || interrupted) return
        if (track == null || !(track.contentUri.startsWith("content://") || track.contentUri.startsWith("file://"))) {
            pause(); return
        }
        val outgoing = active
        active = 1 - active
        val incoming = active
        decks[incoming].stop()
        gains[incoming] = 0f; applyGains()
        val start = startMs.coerceIn(0L, (track.durationMs - 15_000L).coerceAtLeast(0L))
        clipLengths[incoming] = if (track.durationMs > 0) minOf(15_000, track.durationMs - start) else 15_000L
        val item = MediaItem.Builder().setUri(track.contentUri)
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start)
                .setEndPositionMs(if (track.durationMs > 0) minOf(start + 15_000, track.durationMs) else start + 15_000).build()).build()
        decks[incoming].setMediaItem(item); decks[incoming].prepare()
        focus.play()
        if (!decks[incoming].playWhenReady) { interrupted = true; decks.forEach { it.pause() }; return }
        transition = scope.launch {
            // Keep the outgoing deck audible until the incoming decoder is ready; bounded timeout.
            var waits = 0
            while (decks[incoming].playbackState != Player.STATE_READY && waits++ < 100 && !interrupted) delay(20)
            if (interrupted || decks[incoming].playbackState != Player.STATE_READY || !focus.allowsCrossfade) {
                decks.forEach { it.pause() }; return@launch
            }
            val oldGain = gains[outgoing]
            val steps = (fadeMs / 20).toInt().coerceIn(1, 60)
            for (step in 0..steps) {
                val fraction = step / steps.toFloat()
                gains[outgoing] = oldGain * (1f - fraction)
                gains[incoming] = fraction
                applyGains(); delay(20)
            }
            decks[outgoing].pause(); decks[outgoing].clearMediaItems()
        }
    }
    fun pause() {
        transition?.cancel()
        controlledPause = true
        try { focus.pause() } finally { controlledPause = false }
        decks.forEach { it.pause() }
    }
    fun resume() { if (!closed && !interrupted && decks[active].mediaItemCount > 0) {
        gains[1 - active] = 0f
        decks[1 - active].pause(); decks[1 - active].clearMediaItems()
        gains[active] = 1f; applyGains(); focus.play()
        if (!decks[active].playWhenReady) interrupted = true
    } }
    val canRestoreLibrary: Boolean get() {
        focus.refreshCallState()
        return !interrupted && focus.allowsCrossfade
    }
    override fun close() {
        if (closed) return
        closed = true; envelope.cancel(); transition?.cancel(); focus.close(); decks.forEach { it.release() }
    }
}

internal fun replayFadeGain(remainingMs: Long): Float = (remainingMs / 500f).coerceIn(0f, 1f)
