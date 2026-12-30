package com.neoplayer.app.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.neoplayer.app.ui.stats.ReplaySlide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Main/application-thread only. Owns two ephemeral decks, never the library queue or history. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class CrossfadeStoryAudioController internal constructor(
    parentScope: CoroutineScope,
    private val amplitude: ReplayAmplitude? = null,
    playerFactory: () -> Player
) : AutoCloseable {
    private val scope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    private val decks = List(2) { playerFactory().apply { repeatMode = Player.REPEAT_MODE_ONE; volume = 0f } }
    private var stageEffects: List<com.neoplayer.app.ui.stage.StageAudioEffectController> = emptyList()
    /** Stage is opt-in and only owns these dedicated Replay decks, never the library session. */
    fun setStagePreset(preset: com.neoplayer.app.ui.stage.NeoStagePreset?) {
        if (closed) return
        if (preset == null) {
            stageEffects.forEach { it.close() }; stageEffects = emptyList(); return
        }
        if (stageEffects.isEmpty()) stageEffects = decks.mapNotNull { deck ->
            (deck as? ExoPlayer)?.let { com.neoplayer.app.ui.stage.StageAudioEffectController(it) }
        }
        stageEffects.forEach { it.select(preset) }
    }
    private val gains = floatArrayOf(0f, 0f)
    private var active = 0
    internal val activePlayer: Player get() = decks[active]
    internal val standbyPlayer: Player get() = decks[1 - active]
    var activeTrackId: Long? = null; private set
    private var crossfadeJob: Job? = null
    private var focus: CallAwareAudioFocus? = null
    private var controlledPause = false
    private var focusGain = 1f
    private var muted = false
    private var paused = false
    private var closed = false
    var interrupted = false; private set
    val canRestoreLibrary: Boolean get() {
        focus?.refreshCallState()
        return !interrupted && focus?.allowsCrossfade != false
    }

    fun audioLevel(): Float = if (closed || muted || paused) 0f else decks.indices.sumOf { index ->
        if (decks[index].isPlaying) ((amplitude?.meters?.getOrNull(index)?.level() ?: 0f) * decks[index].volume).toDouble() else 0.0
    }.toFloat().coerceIn(0f, 1f)

    constructor(context: Context, scope: CoroutineScope, meter: ReplayAmplitude = ReplayAmplitude()) :
        this(scope, meter, meter.playerFactory(context)) {
        // A single call-aware focus owner controls both decks and preserves ducking multipliers.
        val group = object : ForwardingPlayer(decks[0]) {
            override fun getPlayWhenReady() = decks.any { it.playWhenReady }
            override fun getMediaItemCount() = activePlayer.mediaItemCount
            override fun getPlaybackState() = activePlayer.playbackState
            override fun getPlayerError() = activePlayer.playerError
            override fun play() { if (mayPlay()) activePlayer.play() }
            override fun pause() { if (!controlledPause) interrupt(); else decks.forEach { it.pause() } }
            override fun getVolume() = focusGain
            override fun setVolume(volume: Float) { focusGain = volume; applyGains() }
        }
        focus = CallAwareAudioFocus(context.applicationContext, group, this.scope, onCallPause = ::interrupt)
    }

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) = interrupt()
    }
    init { decks.forEach { it.addListener(listener) } }

    private fun mayPlay() = !closed && !interrupted && !paused && !muted
    private fun applyGains() {
        if (closed) return
        decks.forEachIndexed { i, player ->
            player.volume = if (muted) 0f else (gains[i] * focusGain).coerceIn(0f, 1f)
        }
    }
    private fun startActive() {
        if (!mayPlay() || activePlayer.mediaItemCount == 0) return
        val owner = focus
        if (owner == null) activePlayer.play() else owner.play()
        if (!activePlayer.playWhenReady) interrupt()
    }
    private fun cancelFade() { crossfadeJob?.cancel(); crossfadeJob = null }
    private fun settle() {
        cancelFade()
        standbyPlayer.pause(); standbyPlayer.clearMediaItems()
        gains[1 - active] = 0f; gains[active] = 1f
        applyGains()
    }
    private fun pauseDecks() {
        controlledPause = true
        try { focus?.pause() } finally { controlledPause = false }
        decks.forEach { it.pause() }
    }
    private fun interrupt() {
        if (closed) return
        interrupted = true; cancelFade()
        decks.forEach { it.pause() }
    }

    fun setMuted(value: Boolean) {
        if (closed || muted == value) return
        muted = value
        settle() // Never seek/reload the active item when toggling mute.
        if (muted) pauseDecks() else startActive()
    }
    fun setPaused(value: Boolean) {
        if (closed || paused == value) return
        paused = value
        if (paused) { settle(); pauseDecks() } else startActive()
    }

    fun onSlideChanged(slide: ReplaySlide?, isMuted: Boolean) {
        if (closed) return
        setMuted(isMuted)
        if (slide == null) {
            cancelFade(); pauseDecks()
            decks.forEach { it.clearMediaItems() }
            activeTrackId = null; gains.fill(0f); applyGains()
            return
        }
        require(slide.mediaUri.scheme in setOf("content", "file")) { "Replay requires a local audio URI" }
        if (slide.trackId == activeTrackId) {
            // Crucially, do not cancel a running fade or touch this item's position/timeline.
            if (!activePlayer.playWhenReady) startActive()
            return
        }
        val initial = activeTrackId == null
        settle() // Cancels stale ramps/clears only the previous outgoing deck, including rapid taps.
        val outgoing = active
        val incoming = if (initial) active else 1 - active
        val start = if (slide.durationMs > 0) slide.hookStartMs.coerceIn(0L, (slide.durationMs - 15_000L).coerceAtLeast(0L))
            else slide.hookStartMs.coerceIn(0L, Long.MAX_VALUE - 15_000L)
        val length = if (slide.durationMs > 0) minOf(15_000L, (slide.durationMs - start).coerceAtLeast(1)) else 15_000L
        val item = MediaItem.Builder().setMediaId(slide.trackId.toString()).setUri(slide.mediaUri)
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start)
                .setEndPositionMs(start + length).build()).build()
        decks[incoming].setMediaItem(item)
        decks[incoming].prepare()
        active = incoming // Controls and focus target the incoming player immediately.
        activeTrackId = slide.trackId
        gains[incoming] = if (initial) 1f else 0f
        applyGains(); startActive()
        if (initial) return
        if (!mayPlay()) { settle(); return }
        crossfadeJob = scope.launch {
            // Fade only once decoded audio is ready, rather than fading into buffering silence.
            var waits = 0
            while (isActive && decks[incoming].playbackState != Player.STATE_READY && waits++ < 100) delay(20)
            if (!mayPlay() || decks[incoming].playbackState != Player.STATE_READY) {
                interrupt(); return@launch
            }
            if (focus?.allowsCrossfade == false) { settle(); return@launch }
            for (step in 0..20) {
                val (inGain, outGain) = equalPowerStoryGains(step / 20f)
                gains[incoming] = inGain; gains[outgoing] = outGain
                applyGains()
                if (step < 20) delay(25)
            }
            gains[outgoing] = 0f
            applyGains()
            decks[outgoing].pause(); decks[outgoing].clearMediaItems()
            crossfadeJob = null
        }
    }

    override fun close() {
        if (closed) return
        closed = true; cancelFade(); scope.cancel()
        focus?.close()
        stageEffects.forEach { it.close() }; stageEffects = emptyList()
        decks.forEach { it.removeListener(listener); it.release() }
    }
}

internal fun equalPowerStoryGains(progress: Float): Pair<Float, Float> {
    val angle = progress.coerceIn(0f, 1f) * PI / 2
    return sin(angle).toFloat() to cos(angle).toFloat()
}

/** Accepts a late MediaController pause result even when the composable was disposed meanwhile. */
internal class ReplaySessionHandoff {
    private var restore: ((Boolean) -> Unit)? = null
    private var closed = false
    private var allowResume = false
    fun attach(callback: (Boolean) -> Unit) {
        check(restore == null) { "Replay pause ownership already acquired" }
        restore = callback
        if (closed) callback(allowResume)
    }
    fun close(safeToResume: Boolean) {
        if (closed) return
        closed = true; allowResume = safeToResume
        restore?.invoke(safeToResume)
    }
}
