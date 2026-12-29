package com.neoplayer.app.ui.stage

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlin.math.roundToInt

/**
 * Opt-in owner for a DEDICATED Stage preview ExoPlayer, on its application looper (Main).
 * Never attach this to PlaybackService's player: AudioEffectsManager owns that session.
 * Does not request focus, start playback or change volume. Caller retains preview/focus policy.
 * Close before releasing the player. Unsupported DSPs degrade to dry audio.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class StageAudioEffectController(private val player: ExoPlayer) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var room: PresetReverb? = null
    private var transition: Job? = null
    private var requested: NeoStagePreset = NeoStagePreset.Lounge
    private var current = floatArrayOf(0f, 0f, 0f, 0f)
    private var closed = false
    var stageLocked: Boolean = false
    var available: Boolean = false
        private set
    private val listener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) { attach(audioSessionId) }
    }
    init {
        check(android.os.Looper.myLooper() == player.applicationLooper)
        player.addListener(listener)
        attach(player.audioSessionId)
    }
    fun suggest(genre: String) { if (!stageLocked) select(NeoStagePreset.suggest(genre)) }
    fun select(preset: NeoStagePreset) {
        check(android.os.Looper.myLooper() == player.applicationLooper)
        if (closed) return
        requested = preset
        transition?.cancel()
        val start = current.copyOf()
        val end = floatArrayOf(preset.lowMb.toFloat(), preset.midMb.toFloat(), preset.highMb.toFloat(), preset.bass.toFloat())
        transition = scope.launch {
            // Discrete reverb algorithms cannot be interpolated. Fade wet send out/in around switch.
            val began = android.os.SystemClock.uptimeMillis()
            var swapped = false
            do {
                val t = ((android.os.SystemClock.uptimeMillis() - began) / 600f).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                current = FloatArray(4) { start[it] + (end[it] - start[it]) * eased }
                if (t >= .5f && !swapped) {
                    runCatching { room?.preset = preset.reverb }; swapped = true
                }
                val wet = kotlin.math.abs(t * 2f - 1f)
                applyCurve(wet)
                if (t >= 1f) break
                delay(16)
            } while (isActive)
        }
    }
    private fun attach(session: Int) {
        transition?.cancel(); releaseEffects()
        if (closed || session <= 0) return
        eq = runCatching { Equalizer(0, session) }.getOrNull()
        bass = runCatching { BassBoost(0, session) }.getOrNull()
        room = runCatching { PresetReverb(0, 0) }.getOrNull()
        runCatching { room?.let { player.setAuxEffectInfo(androidx.media3.common.AuxEffectInfo(it.id, 0f)); it.enabled = true } }
        runCatching { eq?.enabled = true }
        runCatching { bass?.enabled = true }
        available = eq != null || bass != null || room != null
        current = floatArrayOf(0f, 0f, 0f, 0f)
        select(requested)
    }
    private fun applyCurve(wet: Float) {
        runCatching { eq?.let { effect ->
            val range = effect.bandLevelRange
            for (i in 0 until effect.numberOfBands.toInt()) {
                val hz = effect.getCenterFreq(i.toShort()) / 1000f
                val value = when { hz < 250 -> current[0]; hz > 4000 -> current[2]; else -> current[1] }
                effect.setBandLevel(i.toShort(), value.roundToInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            }
        } }
        runCatching { bass?.let { if (it.strengthSupported) it.setStrength(current[3].roundToInt().coerceIn(0, 1000).toShort()) } }
        runCatching { room?.let { player.setAuxEffectInfo(androidx.media3.common.AuxEffectInfo(it.id, wet.coerceIn(0f, 1f) * .15f)) } }
    }
    private fun releaseEffects() {
        runCatching { player.setAuxEffectInfo(androidx.media3.common.AuxEffectInfo(0, 0f)) }
        runCatching { eq?.release() }; eq = null
        runCatching { bass?.release() }; bass = null
        runCatching { room?.release() }; room = null
        available = false
    }
    override fun close() {
        check(android.os.Looper.myLooper() == player.applicationLooper)
        if (closed) return
        closed = true; player.removeListener(listener); scope.cancel(); releaseEffects()
    }
}
