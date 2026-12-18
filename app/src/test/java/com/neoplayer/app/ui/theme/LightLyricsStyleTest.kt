package com.neoplayer.app.ui.theme

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LightLyricsStyleTest {
    private fun swatches(first: Int, second: Int = first) = ChameleonSwatches(first, second, first, first)
    private fun hsl(color: Color) = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }

    @Test fun `all artwork hues retain hue saturation and seven to one active contrast`() {
        for (hue in 0 until 360 step 5) {
            val source = ColorUtils.HSLToColor(floatArrayOf(hue.toFloat(), 0.45f, 0.65f))
            val ink = LightLyricsStyle.colors(swatches(source)).ink
            assertTrue("hue=$hue ink=$ink", LightLyricsStyle.contrast(ink) >= 7.0)
            val difference = kotlin.math.abs(hsl(ink)[0] - hue)
            assertTrue("hue drift=$difference", minOf(difference, 360f - difference) < 2f)
            assertTrue(hsl(ink)[1] >= 0.54f)
            assertNotEquals(Color.Black, ink)
        }
    }
    @Test fun `neutral black white and grey covers use charcoal not synthetic tinted black`() {
        for (value in listOf(0, 32, 128, 240, 255)) {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.rgb(value, value, value))
            }
            val colors = LightLyricsStyle.colors(DominantColorExtractor.extractChameleonSync(bitmap))
            assertEquals(Color(0xFF1C1C1E), colors.ink)
            assertTrue(LightLyricsStyle.contrast(colors.ink) >= 7)
            bitmap.recycle()
        }
    }
    @Test fun `secondary accent is retained and can supply hue when dominant is neutral`() {
        val colors = LightLyricsStyle.colors(swatches(0xFF888888.toInt(), 0xFF245AE5.toInt()))
        assertTrue(hsl(colors.ink)[0] in 220f..230f)
        assertTrue(LightLyricsStyle.contrast(colors.foreground!!.secondary) >= 7)
        val split = LightLyricsStyle.colors(swatches(0xFFE52A40.toInt(), 0xFF245AE5.toInt())).foreground!!
        assertNotEquals(split.primary, split.secondary)
    }
    @Test fun `missing artwork uses neutral charcoal rather than the hashed fallback hue`() {
        val colors = LightLyricsStyle.colors(DominantColorExtractor.fallbackChameleonSwatches("missing"), false)
        assertEquals(Color(0xFF1C1C1E), colors.ink)
    }
    @Test fun `hierarchy maintains AA after compositing not merely before opacity`() {
        for (source in listOf(0xFFFF002A, 0xFF11BB55, 0xFF1122FF, 0xFFDDCC00, 0xFF888888)) {
            val fg = LightLyricsStyle.colors(swatches(source.toInt())).foreground!!
            assertTrue(LightLyricsStyle.contrast(fg.primary) >= 7)
            assertTrue(LightLyricsStyle.contrast(fg.inactiveLyric) >= 4.5)
            assertTrue(LightLyricsStyle.contrast(fg.sungLyric) >= 3)
            assertTrue(fg.inactiveLyric.alpha > fg.sungLyric.alpha)
            for (color in listOf(fg.inactiveLyric, fg.sungLyric, fg.unplayed, fg.remaining)) {
                assertEquals(fg.primary.copy(alpha = 1f), color.copy(alpha = 1f))
            }
            assertTrue(LightLyricsStyle.contrast(fg.remaining) >= 4.5)
            assertTrue(LightLyricsStyle.contrast(fg.unplayed) >= 3)
        }
    }
    @Test fun `requested low opacity alone fails AA and is raised to accessible floor`() {
        val ink = Color(0xFF1C1C1E)
        assertTrue(LightLyricsStyle.contrast(ink.copy(alpha = 0.28f)) < 3)
        val accessible = LightLyricsStyle.readable(ink, 0.28f, 4.5)
        assertTrue(accessible.alpha > 0.28f)
        assertTrue(LightLyricsStyle.contrast(accessible) >= 4.5)
    }
    @Test fun `bounded frost protects contrast over black white and saturated artwork`() {
        val ink = LightLyricsStyle.colors(swatches(0xFFE32971.toInt())).ink
        for (source in listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue)) {
            val background = LightLyricsStyle.frost.copy(alpha = LightLyricsStyle.frostAlpha).compositeOver(source)
            assertTrue(ColorUtils.calculateContrast(ink.toArgb(), background.toArgb()) >= 7)
        }
    }
    @Test fun `light glass cannot reintroduce a dark playback veil over small text`() {
        val colors = LightLyricsStyle.colors(swatches(0xFFE32971.toInt()))
        val glassBackground = colors.glass.compositeOver(LightLyricsStyle.darkestBackground)
        assertTrue(ColorUtils.calculateLuminance(glassBackground.toArgb()) >= ColorUtils.calculateLuminance(LightLyricsStyle.darkestBackground.toArgb()))
        assertTrue(LightLyricsStyle.contrast(colors.foreground!!.metadata, glassBackground) >= 4.5)
    }
    @Test fun `ordinary dark reference remains neutral and untouched`() {
        val dark = ArtworkColors.playback(swatches(0xFFE32971.toInt()), false)
        assertFalse(dark.bright)
        assertFalse(dark.foreground!!.deepInk)
        assertEquals(PlaybackForeground.reference(), dark.foreground)
    }
}
