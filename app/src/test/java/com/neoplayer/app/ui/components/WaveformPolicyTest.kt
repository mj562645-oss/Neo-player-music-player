package com.neoplayer.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Test

class WaveformPolicyTest {
    @Test fun `procedural peaks are stable bounded and track specific`() {
        val first = proceduralWaveform("one")
        assertEquals(52, first.size); assertEquals(first, proceduralWaveform("one"))
        assertNotEquals(first, proceduralWaveform("two"))
        assertTrue(first.all { it.isFinite() && it in 0f..1f })
        assertEquals(45, proceduralWaveform("one", 1).size); assertEquals(60, proceduralWaveform("one", 100).size)
    }
    @Test fun `seek math clamps invalid fractions unknown durations and endpoints`() {
        assertEquals(0L, waveformTarget(Float.NaN, 100_000))
        assertEquals(0L, waveformTarget(0.5f, 0)); assertEquals(0L, waveformTarget(0.5f, -10))
        assertEquals(0L, waveformTarget(-1f, 100_000)); assertEquals(100_000L, waveformTarget(2f, 100_000))
        assertEquals(50_000L, waveformTarget(0.5f, 100_000))
    }
    @Test fun `waveform stretches between timestamp edges at every density`() {
        assertEquals(2f to 316f, scrubberSpan(320f, 1f, ScrubberStyle.WAVEFORM))
        assertEquals(4f to 632f, scrubberSpan(640f, 2f, ScrubberStyle.WAVEFORM))
        assertEquals(2f to 96f, scrubberSpan(100f, 1f, ScrubberStyle.WAVEFORM))
    }
    @Test fun `classic span excludes thumb radius and stays positive in tiny viewport`() {
        assertEquals(6.5f to 307f, scrubberSpan(320f, 1f, ScrubberStyle.CLASSIC))
        assertTrue(scrubberSpan(0f, 1f, ScrubberStyle.CLASSIC).second > 0f)
    }
    @Test fun `transport press tint is a soft eight percent fill not an outline`() {
        assertEquals(Color.Black.copy(alpha = 0.08f), playbackPressTint(true))
        assertEquals(Color.White.copy(alpha = 0.08f), playbackPressTint(false))
    }
    @Test fun `scroll clearance has 160dp floor but follows taller accessibility dock`() {
        assertEquals(160.dp, dockContentClearance(0.dp)); assertEquals(160.dp, dockContentClearance(120.dp))
        assertEquals(264.dp, dockContentClearance(240.dp))
    }
    @Test fun `fade endpoints use requested light and dark alpha stops`() {
        assertEquals(Color.White.copy(alpha = 0.96f), dockFadeStops(false).last().second)
        assertEquals(Color(0xFF0E0E12).copy(alpha = 0.82f), dockFadeStops(true)[1].second)
        assertEquals(0f, dockFadeStops(true).first().second.alpha)
    }
    @Test fun `static waveform heights retain enlarged envelope in regular and compact layouts`() {
        assertEquals(10f, waveformBarHeight(0f, false), 0f)
        assertEquals(44f, waveformBarHeight(1f, false), 0f)
        assertEquals(8f, waveformBarHeight(0f, true), 0f)
        assertEquals(34f, waveformBarHeight(1f, true), 0f)
    }
    @Test fun `static envelope stays bounded and preserves contracted side insets`() {
        for (compact in listOf(false, true)) {
            val peaks = proceduralWaveform("static")
            val bounds = if (compact) 8f..34f else 10f..44f
            assertTrue(peaks.all { waveformBarHeight(it, compact) in bounds })
            assertEquals(waveformBarHeight(0f, compact), waveformBarHeight(-1f, compact), 0f)
            assertEquals(waveformBarHeight(1f, compact), waveformBarHeight(2f, compact), 0f)
        }
        assertEquals(16.dp, WaveformSideInset)
    }
}
