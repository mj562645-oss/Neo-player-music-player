package com.neoplayer.app.playback

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class TrackLoudnessTest {
    private fun tone(
        meter: TrackLoudness, rate: Int = 48000, seconds: Double = 4.0,
        amplitude: Double = 0.1, stereo: Boolean = false, frequency: Double = 1000.0
    ) {
        repeat((rate * seconds).toInt()) { frame ->
            val sample = amplitude * sin(2 * PI * frequency * frame / rate)
            meter.addFrame(sample, if (stereo) sample else 0.0)
        }
    }

    @Test fun `1 kHz minus 20 dBFS mono calibration is about minus 23 LUFS`() {
        for (rate in listOf(44100, 48000, 96000)) {
            val meter = TrackLoudness(rate, 1)
            tone(meter, rate)
            assertEquals("rate=$rate", -23.0, meter.integratedLufs!!, 0.15)
        }
    }

    @Test fun `stereo channels sum energy rather than average it`() {
        val mono = TrackLoudness(48000, 1); tone(mono)
        val stereo = TrackLoudness(48000, 2); tone(stereo, stereo = true)
        assertEquals(10 * log10(2.0), stereo.integratedLufs!! - mono.integratedLufs!!, 0.001)
        assertEquals(-20.0, stereo.integratedLufs!!, 0.15)
    }

    @Test fun `loud track requests attenuation and quiet track requests bounded boost`() {
        val loud = TrackLoudness(48000, 2); tone(loud, amplitude = 0.8, stereo = true)
        assertTrue(loud.desiredGainDb() < -10.0)
        val quiet = TrackLoudness(48000, 2); tone(quiet, amplitude = 0.01, stereo = true)
        assertEquals(6.0, quiet.desiredGainDb(), 0.0)
    }

    @Test fun `positive gain waits for three seconds but cuts can start at 400 ms`() {
        val quiet = TrackLoudness(48000, 1); tone(quiet, seconds = 2.9, amplitude = 0.01)
        assertEquals(0.0, quiet.desiredGainDb(), 0.0)
        tone(quiet, seconds = 0.2, amplitude = 0.01)
        assertEquals(6.0, quiet.desiredGainDb(), 0.0)
        val loud = TrackLoudness(48000, 2); tone(loud, seconds = 0.3, amplitude = 0.8, stereo = true)
        assertNull(loud.integratedLufs)
        tone(loud, seconds = 0.2, amplitude = 0.8, stereo = true)
        assertTrue(loud.desiredGainDb() < 0)
    }

    @Test fun `silence and below gate noise never request a lift`() {
        val silence = TrackLoudness(48000, 2)
        repeat(200_000) { silence.addFrame(0.0, 0.0) }
        assertNull(silence.integratedLufs); assertEquals(0.0, silence.desiredGainDb(), 0.0)
        val noise = TrackLoudness(48000, 1); tone(noise, amplitude = 0.00001)
        assertNull(noise.integratedLufs); assertEquals(0.0, noise.desiredGainDb(), 0.0)
    }

    @Test fun `absolute gate excludes a long silent tail`() {
        val meter = TrackLoudness(48000, 1); tone(meter)
        val before = meter.integratedLufs!!
        repeat(48000 * 5) { meter.addFrame(0.0) }
        // Only the three windows straddling the boundary contribute, not five seconds of silence.
        assertEquals(before, meter.integratedLufs!!, 0.25)
    }

    @Test fun `relative gate rejects much quieter passages above absolute gate`() {
        val meter = TrackLoudness(48000, 1); tone(meter)
        val before = meter.integratedLufs!!
        tone(meter, seconds = 8.0, amplitude = 0.001)
        assertEquals(before, meter.integratedLufs!!, 0.25)
    }

    @Test fun `K weighting rejects low frequency energy rather than using plain RMS`() {
        val bass = TrackLoudness(48000, 1); tone(bass, frequency = 30.0)
        val mid = TrackLoudness(48000, 1); tone(mid)
        assertTrue(bass.integratedLufs!! < mid.integratedLufs!! - 6)
    }

    @Test fun `gain converges loud and quiet tracks toward target without touching player volume`() {
        for (amplitude in listOf(0.12, 0.6)) {
            val state = TrackNormalizer(48000, 2)
            val outputMeter = TrackLoudness(48000, 2)
            repeat(48000 * 14) { frame ->
                val x = amplitude * sin(2 * PI * 1000 * frame / 48000)
                val gain = state.gainForFrame(x, x)
                if (frame >= 48000 * 10) outputMeter.addFrame(x * gain, x * gain)
            }
            assertEquals("amplitude=$amplitude", TrackLoudness.TARGET_LUFS,
                outputMeter.integratedLufs!!, 0.25)
        }
    }

    @Test fun `sudden full scale transient is capped on the very first sample`() {
        val state = TrackNormalizer(48000, 2)
        repeat(48000 * 6) { frame ->
            val x = 0.01 * sin(2 * PI * 1000 * frame / 48000)
            state.gainForFrame(x, x)
        }
        val gain = state.gainForFrame(-1.0, 0.9)
        assertTrue(gain <= TrackLoudness.PEAK_CEILING)
        assertTrue(abs(-1.0 * gain) <= TrackLoudness.PEAK_CEILING)
        assertTrue(state.gainForFrame(0.2, 0.1) <= TrackLoudness.PEAK_CEILING)
    }

    @Test fun `invalid channel layouts rates and nonfinite samples are rejected`() {
        for (make in listOf<() -> Unit>(
            { TrackLoudness(0, 2) }, { TrackLoudness(48000, 6) },
            { TrackLoudness(48000, 1).addFrame(Double.NaN) }
        )) {
            try { make(); fail("expected invalid input to be rejected") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun `fresh track state cannot inherit previous track gain or peak`() {
        val previous = TrackNormalizer(48000, 1)
        repeat(48000) { previous.gainForFrame(1.0) }
        val next = TrackNormalizer(48000, 1)
        assertEquals(1.0, next.gainForFrame(0.01), 0.0)
        assertEquals(1L, next.meter.frames)
        assertEquals(0.01, next.meter.samplePeak, 0.0)
    }
}
