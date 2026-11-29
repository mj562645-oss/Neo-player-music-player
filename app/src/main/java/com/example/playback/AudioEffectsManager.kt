package com.example.playback

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import kotlin.math.roundToInt

data class EqPreset(
    val name: String,
    val bandOffsetsMb: List<Int>
)

object EqPresets {
    val Flat = EqPreset("Flat", listOf(0, 0, 0, 0, 0))
    val BassBoost = EqPreset("Bass Boost", listOf(550, 350, 0, -50, 100))
    val Vocal = EqPreset("Vocal", listOf(-150, 150, 450, 350, 100))
    val Treble = EqPreset("Treble", listOf(0, 50, 150, 420, 580))
    val Studio = EqPreset("Studio", listOf(220, 120, -60, 200, 340))

    val all = listOf(Flat, BassBoost, Vocal, Treble, Studio)
}

class AudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    private var enabled: Boolean = false
    private var bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0)
    private var normalizationEnabled: Boolean = false
    private var loudnessGainMb: Int = 0

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId

        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply {
                this.enabled = this@AudioEffectsManager.enabled
            }
            applyBandsInternal()
        }

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                val gain = if (normalizationEnabled) maxOf(350, loudnessGainMb) else loudnessGainMb
                setTargetGain(gain)
                this.enabled = normalizationEnabled || loudnessGainMb > 0
            }
        }
    }

    fun updateSettings(
        eqEnabled: Boolean,
        bandsMb: List<Int>,
        normalizeVolume: Boolean,
        loudnessGainMb: Int
    ) {
        this.enabled = eqEnabled
        this.bandLevelsMb = bandsMb
        this.normalizationEnabled = normalizeVolume
        this.loudnessGainMb = loudnessGainMb

        runCatching {
            equalizer?.enabled = eqEnabled
            applyBandsInternal()
        }
        runCatching {
            val gain = if (normalizeVolume) maxOf(350, loudnessGainMb) else loudnessGainMb
            loudnessEnhancer?.setTargetGain(gain)
            loudnessEnhancer?.enabled = normalizeVolume || loudnessGainMb > 0
        }
    }

    private fun applyBandsInternal() {
        val eq = equalizer ?: return
        val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
        val range = eq.bandLevelRange
        val minLevel = range[0].toInt()
        val maxLevel = range[1].toInt()
        for (i in 0 until numBands) {
            val target = bandLevelsMb.getOrElse(i) { 0 }.coerceIn(minLevel, maxLevel)
            eq.setBandLevel(i.toShort(), target.toShort())
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}
