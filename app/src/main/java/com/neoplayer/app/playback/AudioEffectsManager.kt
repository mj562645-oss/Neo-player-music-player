package com.neoplayer.app.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log

/**
 * Drives the phone's own audio DSP for the 10-band equaliser.
 *
 * Two facts drive the design:
 *
 *  1. **Android exposes a variable number of bands.** Most devices give 5, some give 10, a few give
 *     none. Neo therefore always works in ten bands internally and samples that curve at the
 *     hardware's own centre frequencies, so what the listener draws is what they hear.
 *  2. **Effects are tied to an audio session.** They must be rebuilt whenever the player hands out
 *     a new session id, and must be released when the service goes away, otherwise they leak and
 *     the next session quietly keeps the old curve.
 *
 * Every hardware call is wrapped in `runCatching`: some vendor DSPs throw on `enabled` (illegal
 * argument when another app owns the effect), and a thrown equaliser must never take playback down.
 */
class AudioEffectsManager {

    /** What the UI needs to draw a truthful screen: what the hardware can actually do. */
    data class HardwareInfo(
        val available: Boolean = false,
        /** Centre frequencies of the device's own bands, Hz. */
        val hardwareCentreHz: List<Float> = emptyList(),
        val minMb: Int = EqBands.MIN_MB,
        val maxMb: Int = EqBands.MAX_MB
    )

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    private var enabled: Boolean = false
    private var bandLevelsMb: List<Int> = EqBands.flat()
    private var bassBoostStrength: Int = 0
    private var normalizationEnabled: Boolean = false
    private var loudnessGainMb: Int = 0

    @Volatile
    var hardware: HardwareInfo = HardwareInfo()
        private set

    /**
     * Attaches to a player audio session. Safe to call repeatedly: a new session rebuilds the
     * effects, the same session is a no-op.
     */
    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId

        hardware = runCatching {
            Equalizer(0, audioSessionId).let { eq ->
                equalizer = eq
                eq.enabled = false // configure silently, then honour the user's switch
                val bands = eq.numberOfBands.toInt()
                val centre = (0 until bands).map { eq.getCenterFreq(it.toShort()) / 1000f }
                val range = eq.bandLevelRange
                // Honest reporting: never promise more headroom than the DSP has.
                val maxMb = range?.get(1)?.toInt()?.takeIf { it > 0 } ?: EqBands.MAX_MB
                val minMb = range?.get(0)?.toInt()?.takeIf { it < 0 } ?: EqBands.MIN_MB
                HardwareInfo(
                    available = true,
                    hardwareCentreHz = centre,
                    minMb = minMb,
                    maxMb = maxMb
                )
            }
        }.getOrElse { t ->
            Log.w(TAG, "Equalizer unavailable on this device", t)
            equalizer = null
            HardwareInfo(available = false)
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = false }
        }

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = false }
        }

        applyAll()
    }

    /** Pushes the current settings to the hardware (and caches them for the next session). */
    @Synchronized
    fun updateSettings(
        eqEnabled: Boolean,
        bandsMb: List<Int>,
        bassBoost: Int = 0,
        normalizeVolume: Boolean,
        loudnessGainMb: Int
    ) {
        this.enabled = eqEnabled
        this.bandLevelsMb = EqBands.normalise(bandsMb)
        this.bassBoostStrength = bassBoost.coerceIn(0, 1000)
        this.normalizationEnabled = normalizeVolume
        this.loudnessGainMb = loudnessGainMb
        applyAll()
    }

    private fun applyAll() {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                val hw = hardware
                if (hw.hardwareCentreHz.isNotEmpty()) {
                    // Sample the 10-band curve at the device's own band centres.
                    val gains = EqBands.hardwareGains(bandLevelsMb, hw.hardwareCentreHz)
                    gains.forEachIndexed { index, gain ->
                        eq.setBandLevel(
                            index.toShort(),
                            gain.coerceIn(hw.minMb, hw.maxMb).toShort()
                        )
                    }
                    // A flat curve but enabled is still "on" — the switch must not lie.
                    eq.enabled = enabled
                } else {
                    eq.enabled = false
                }
            }.onFailure { Log.w(TAG, "Could not apply equalizer", it) }
        }

        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(bassBoostStrength.toShort())
                }
                bb.enabled = enabled && bassBoostStrength > 0
            }
        }.onFailure { Log.w(TAG, "Could not apply bass boost", it) }

        runCatching {
            loudnessEnhancer?.let { le ->
                // Normalisation borrows the same enhancer: it lifts quiet tracks instead of the
                // device volume, which is what "volume normalisation" means to a listener.
                val target = if (normalizationEnabled) maxOf(350, loudnessGainMb) else loudnessGainMb
                le.setTargetGain(target.coerceIn(0, 1200))
                le.enabled = normalizationEnabled || loudnessGainMb > 0
            }
        }.onFailure { Log.w(TAG, "Could not apply loudness enhancer", it) }
    }

    @Synchronized
    fun release() {
        runCatching { equalizer?.enabled = false }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.enabled = false }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.enabled = false }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
        hardware = HardwareInfo()
    }

    private companion object {
        const val TAG = "NeoAudioEffects"
    }
}
