package com.neoplayer.app.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import com.neoplayer.app.ui.theme.PlaybackReferenceStyle
import org.junit.Test

class LyricsScrimPolicyTest {
    @Test fun `shown shadow has transparent top rich control shadow and deep volume and pill region`() {
        val stops = lyricsControlShadeStops(1f)
        assertEquals(0f, stops.first().second.alpha, 0f)
        assertEquals(Color(0xFF0A0A0E).copy(alpha = 0.78f), stops[1].second)
        assertEquals(Color(0xFF0A0A0E).copy(alpha = 0.94f), stops[2].second)
        assertEquals(0.94f, stops.last().second.alpha, 0.005f)
        assertTrue(stops.toList().zipWithNext().all { (a, b) -> a.first < b.first })
    }
    @Test fun `reading mode removes deep shadow leaving only a minimal bottom edge fade`() {
        val stops = lyricsControlShadeStops(0f)
        assertEquals(0.60f, PlaybackReferenceStyle.shadeStops(reading = true).last().second.alpha, 0.005f)
        assertTrue(stops.dropLast(1).all { it.second.alpha == 0f })
        assertEquals(0.16f, stops.last().second.alpha, 0.005f)
    }
    @Test fun `shadow follows shared control opacity continuously and clamps endpoints`() {
        assertEquals(lyricsControlShadeStops(0f).toList(), lyricsControlShadeStops(-1f).toList())
        assertEquals(lyricsControlShadeStops(1f).toList(), lyricsControlShadeStops(2f).toList())
        assertEquals(0.39f, lyricsControlShadeStops(0.5f)[1].second.alpha, 0.005f)
        assertEquals(0.55f, lyricsControlShadeStops(0.5f).last().second.alpha, 0.005f)
    }
}
