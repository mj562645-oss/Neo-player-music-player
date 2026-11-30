package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.media.LrcParser
import com.example.playback.EqPresets
import com.example.playback.SleepTimerOption
import com.example.ui.theme.BackgroundStyle
import com.example.ui.theme.DominantColorExtractor
import com.example.ui.theme.NeoPalettes
import com.example.ui.theme.NeoThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NeoPlayerUnitTest {

    @Test
    fun `lrc parser parses timestamps and finds active line`() {
        val sample = """
            [00:12.50]First line
            [00:25.00]Second line
            [01:02.300]Third line
        """.trimIndent()

        val lines = LrcParser.parse(sample)
        assertEquals(3, lines.size)
        assertEquals(12_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(62_300L, lines[2].timeMs)

        assertEquals(-1, LrcParser.findActiveIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveIndex(lines, 15_000L))
        assertEquals(1, LrcParser.findActiveIndex(lines, 25_000L))
        assertEquals(2, LrcParser.findActiveIndex(lines, 90_000L))
    }

    @Test
    fun `lrc parser formats timestamps accurately`() {
        assertEquals("2:07", LrcParser.formatTimestamp(127_000L))
        assertEquals("-2:07", LrcParser.formatSignedRemaining(4_000L, 131_000L))
    }

    @Test
    fun `presets and palettes resolve cleanly`() {
        assertEquals(5, EqPresets.all.size)
        assertEquals(NeoPalettes.CrimsonGlass, NeoPalettes.resolve("crimson", 0L, 0L))
        val custom = NeoPalettes.resolve("custom", 0xFF0A84FF, 0xFF30D158)
        assertEquals("custom", custom.id)
    }

    @Test
    fun `chameleon fluid glass extractor and theme config resolve art tint`() {
        val swatches = DominantColorExtractor.extractChameleonSync(
            bitmap = null,
            fallbackSeed = "Drip or Drown 2-Gunna"
        )
        assertNotEquals(0, swatches.primaryArgb)
        assertNotEquals(0, swatches.vibrantAccentArgb)

        val chameleonAccent = Color(0xFF32ADE6)
        val configWithArt = NeoThemeConfig(
            palette = NeoPalettes.CrimsonGlass,
            backgroundStyle = BackgroundStyle.NOW_PLAYING_ART,
            nowPlayingArtBackground = true,
            chameleonAccent = chameleonAccent,
            hasActiveTrackArt = true
        )
        assertEquals(chameleonAccent, configWithArt.activeAccent)

        val configWithoutArt = configWithArt.copy(hasActiveTrackArt = false)
        assertEquals(NeoPalettes.CrimsonGlass.accent, configWithoutArt.activeAccent)

        assertEquals("15 min", SleepTimerOption.MIN_15.label)
        assertEquals("End of Track", SleepTimerOption.END_OF_TRACK.label)
    }
}
