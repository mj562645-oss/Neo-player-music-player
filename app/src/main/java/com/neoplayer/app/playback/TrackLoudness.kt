package com.neoplayer.app.playback

import kotlin.math.*

/**
 * Streaming K-weighted mono/stereo loudness meter: 400 ms blocks, 100 ms hops, -70 LUFS
 * absolute and -10 LU relative gates (BS.1770/EBU R128). This is a running track estimate,
 * not an offline whole-file scan or a certified true-peak meter. A bounded 0.1 LU histogram
 * approximates the relative gate without retaining an unbounded list for long streams.
 * Filter design constants follow the BS.1770 pre-filter/RLB bilinear design.
 */
internal class TrackLoudness(private val sampleRate: Int, private val channels: Int) {
    init {
        require(sampleRate in 8000..192000)
        require(channels in 1..2)
    }

    private class Biquad(
        val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double
    ) {
        private var z1 = 0.0
        private var z2 = 0.0
        fun filter(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private fun shelf(): Biquad {
        val k = tan(PI * 1681.974450955533 / sampleRate)
        val vh = 10.0.pow(3.999843853973347 / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a0 = 1 + k / 0.7071752369554196 + k * k
        return Biquad(
            (vh + vb * k / 0.7071752369554196 + k * k) / a0,
            2 * (k * k - vh) / a0,
            (vh - vb * k / 0.7071752369554196 + k * k) / a0,
            2 * (k * k - 1) / a0,
            (1 - k / 0.7071752369554196 + k * k) / a0
        )
    }

    private fun highPass(): Biquad {
        val k = tan(PI * 38.13547087602444 / sampleRate)
        val a0 = 1 + k / 0.5003270373238773 + k * k
        return Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0,
            (1 - k / 0.5003270373238773 + k * k) / a0)
    }

    private val shelves = Array(channels) { shelf() }
    private val highPasses = Array(channels) { highPass() }
    private val hopFrames = (sampleRate / 10.0).roundToInt()
    private val hops = DoubleArray(4)
    private var hopIndex = 0
    private var hopsFilled = 0
    private var hopSamples = 0
    private var hopEnergy = 0.0
    private val energySums = DoubleArray(901)
    private val counts = LongArray(901)
    private var totalEnergy = 0.0
    private var totalBlocks = 0L
    var frames: Long = 0
        private set
    var samplePeak: Double = 0.0
        private set
    var integratedLufs: Double? = null
        private set

    fun addFrame(left: Double, right: Double = 0.0) {
        require(left.isFinite() && right.isFinite())
        var energy = 0.0
        for (ch in 0 until channels) {
            val x = if (ch == 0) left else right
            samplePeak = max(samplePeak, abs(x))
            val y = highPasses[ch].filter(shelves[ch].filter(x))
            energy += y * y
        }
        hopEnergy += energy
        frames++
        if (++hopSamples < hopFrames) return
        hops[hopIndex] = hopEnergy / hopFrames
        hopIndex = (hopIndex + 1) % 4
        hopsFilled = min(4, hopsFilled + 1)
        hopSamples = 0
        hopEnergy = 0.0
        if (hopsFilled < 4) return
        val blockEnergy = hops.sum() / 4
        val loudness = lufs(blockEnergy)
        if (loudness >= -70.0) {
            val bin = ((loudness + 70) * 10).toInt().coerceIn(0, 900)
            energySums[bin] += blockEnergy
            counts[bin]++
            totalEnergy += blockEnergy
            totalBlocks++
        }
        if (totalBlocks == 0L) return
        val relativeGateEnergy = totalEnergy / totalBlocks / 10.0
        var gatedEnergy = 0.0
        var gatedCount = 0L
        for (bin in counts.indices) {
            if (counts[bin] > 0 && energySums[bin] / counts[bin] >= relativeGateEnergy) {
                gatedEnergy += energySums[bin]
                gatedCount += counts[bin]
            }
        }
        integratedLufs = if (gatedCount > 0) lufs(gatedEnergy / gatedCount) else null
    }

    fun desiredGainDb(): Double {
        val measured = integratedLufs ?: return 0.0
        // Do not raise noise or boost based on just an intro transient. Attenuation may begin
        // after the first complete 400 ms block; positive gain needs three seconds of evidence.
        val maxBoost = if (frames >= sampleRate * 3L) 6.0 else 0.0
        return (TARGET_LUFS - measured).coerceIn(-24.0, maxBoost)
    }

    companion object {
        const val TARGET_LUFS = -14.0
        val PEAK_CEILING = 10.0.pow(-1.0 / 20.0)
        private fun lufs(energy: Double) = if (energy > 0) -0.691 + 10 * log10(energy) else Double.NEGATIVE_INFINITY
    }
}

/** Gain lives in PCM, not Player.volume: crossfade and system volume remain independent. */
internal class TrackNormalizer(sampleRate: Int, channels: Int) {
    val meter = TrackLoudness(sampleRate, channels)
    private val cutStep = 1 - exp(-1.0 / (sampleRate * 0.05))
    private val liftStep = 1 - exp(-1.0 / (sampleRate * 2.0))
    private var gain = 1.0
    // desiredGainDb changes only each 100 ms; avoid exponentiation for every audio frame.
    private var desiredDb = 0.0
    private var desiredGain = 1.0

    fun gainForFrame(left: Double, right: Double = 0.0): Double {
        meter.addFrame(left, right)
        val db = meter.desiredGainDb()
        if (db != desiredDb) { desiredDb = db; desiredGain = 10.0.pow(db / 20.0) }
        gain += (desiredGain - gain) * (if (desiredGain < gain) cutStep else liftStep)
        val peakLimit = if (meter.samplePeak > 0) TrackLoudness.PEAK_CEILING / meter.samplePeak else 1.0
        // Immediate sample-peak cap; the stored maximum prevents pumping on subsequent samples.
        gain = min(gain, peakLimit)
        return gain
    }
}
