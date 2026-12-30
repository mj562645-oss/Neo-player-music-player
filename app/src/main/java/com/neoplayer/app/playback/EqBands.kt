package com.neoplayer.app.playback

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The 10 band centres Neo shows, in Hz. These are the classic graphic-equaliser frequencies, so the
 * UI reads like every other music player even when the phone's own DSP exposes a different, smaller
 * set of bands (most devices expose 5).
 */
object EqBands {
    const val COUNT = 10

    /** +12 dB / -12 dB, expressed in millibels because that is what Android's audiofx uses. */
    const val MAX_MB = 1200
    const val MIN_MB = -1200

    val CENTRE_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val LABELS = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

    fun flat(): List<Int> = List(COUNT) { 0 }

    /** One-decimal dB text, always signed, e.g. "+3.0 dB" / "-1.5 dB" / "0.0 dB". */
    fun formatDb(mb: Int): String {
        val db = mb / 100f
        // Locale.US on purpose: a comma decimal separator would read as a thousands group here.
        val text = if (abs(db) < 0.05f) "0.0" else String.format(Locale.US, "%.1f", db)
        return if (db > 0.05f) "+$text dB" else "$text dB"
    }

    /** Short chip label: "+3.0", "-1.5", "0.0". */
    fun shortDb(mb: Int): String {
        val db = mb / 100f
        return if (abs(db) < 0.05f) "0.0" else String.format(Locale.US, "%+.1f", db)
    }

    /**
     * Resamples any stored band list to exactly [COUNT] entries.
     *
     * This is what keeps the setting honest across upgrades: the first releases stored five bands,
     * so those are stretched onto the ten-band grid instead of being thrown away (or, worse,
     * crashing a `require(size == 10)`).
     */
    fun normalise(stored: List<Int>): List<Int> {
        if (stored.isEmpty()) return flat()
        if (stored.size == COUNT) return stored.map { it.coerceIn(MIN_MB, MAX_MB) }
        if (stored.size == 1) return List(COUNT) { stored[0].coerceIn(MIN_MB, MAX_MB) }
        return List(COUNT) { i ->
            // Map the ten UI bands onto the stored grid and interpolate linearly.
            val t = i.toFloat() / (COUNT - 1)
            val pos = t * (stored.size - 1)
            val lo = pos.toInt().coerceIn(0, stored.lastIndex)
            val hi = (lo + 1).coerceAtMost(stored.lastIndex)
            val frac = pos - lo
            val value = stored[lo] * (1 - frac) + stored[hi] * frac
            value.roundToInt().coerceIn(MIN_MB, MAX_MB)
        }
    }

    /**
     * Gain, in millibels, for an arbitrary frequency — linear interpolation between neighbouring
     * UI bands in *log* frequency space, because that is how human hearing is spaced. Clamped to the
     * end bands outside the 31 Hz..16 kHz range.
     */
    fun valueAt(levelsMb: List<Int>, frequencyHz: Float): Int {
        val levels = normalise(levelsMb)
        if (frequencyHz <= CENTRE_HZ.first()) return levels.first()
        if (frequencyHz >= CENTRE_HZ.last()) return levels.last()
        val f = ln(frequencyHz.toDouble())
        for (i in 0 until CENTRE_HZ.lastIndex) {
            val lo = ln(CENTRE_HZ[i].toDouble())
            val hi = ln(CENTRE_HZ[i + 1].toDouble())
            if (f in lo..hi) {
                val frac = ((f - lo) / (hi - lo)).toFloat()
                val value = levels[i] * (1 - frac) + levels[i + 1] * frac
                return value.roundToInt().coerceIn(MIN_MB, MAX_MB)
            }
        }
        return 0
    }

    /**
     * Turns the ten-band curve into a gain for each *hardware* band of the device.
     *
     * The phone DSP usually exposes 5 bands at its own frequencies; asking it for band 7 of 10 is
     * meaningless. Sampling the curve at each hardware centre keeps the audible shape correct.
     */
    fun hardwareGains(levelsMb: List<Int>, hardwareCentreHz: List<Float>): List<Int> =
        hardwareCentreHz.map { valueAt(levelsMb, it) }

    /** 0..1 position of a band value, for drawing the response curve. */
    fun normalised(mb: Int): Float = (mb.toFloat() / MAX_MB).coerceIn(-1f, 1f)

    /** Linear gain multiplier for a millibel value — used by the response curve preview. */
    fun linearGain(mb: Int): Float = 10f.pow(mb / 2000f)
}
