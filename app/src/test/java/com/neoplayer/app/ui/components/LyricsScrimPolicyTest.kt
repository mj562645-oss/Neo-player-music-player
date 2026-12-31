package com.neoplayer.app.ui.components

import org.junit.Assert.*
import org.junit.Test

class LyricsScrimPolicyTest {
    @Test fun `shown dock masks only lower lyric text instead of adding a dark surface`() {
        val stops = lyricsDockTextMaskStops(1f)
        assertEquals(1f, stops.first().second.alpha, 0f)
        assertEquals(1f, stops[1].second.alpha, 0f)
        assertEquals(.28f, stops[2].second.alpha, .005f)
        assertEquals(0f, stops.last().second.alpha, .005f)
        assertTrue(stops.toList().zipWithNext().all { (a, b) -> a.first < b.first })
    }
    @Test fun `hidden dock leaves all lyrics fully visible over the same artwork`() {
        val stops = lyricsDockTextMaskStops(0f)
        assertTrue(stops.all { it.second.alpha == 1f })
    }
    @Test fun `text fade follows control visibility continuously and clamps endpoints`() {
        assertEquals(lyricsDockTextMaskStops(0f).toList(), lyricsDockTextMaskStops(-1f).toList())
        assertEquals(lyricsDockTextMaskStops(1f).toList(), lyricsDockTextMaskStops(2f).toList())
        assertEquals(.64f, lyricsDockTextMaskStops(.5f)[2].second.alpha, .005f)
        assertEquals(.50f, lyricsDockTextMaskStops(.5f).last().second.alpha, .005f)
    }
}
