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
class LightPlaybackStyleTest {
    private fun swatches(first: Int, second: Int = first) = ChameleonSwatches(first, second, first, first)
    private fun hsl(color: Color) = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }

    @Test fun `all artwork hues retain hue saturation and seven to one active contrast`() {
        for (hue in 0 until 360 step 5) {
            val source = ColorUtils.HSLToColor(floatArrayOf(hue.toFloat(), 0.45f, 0.65f))
            val ink = LightPlaybackStyle.colors(swatches(source)).ink
            assertTrue("hue=$hue ink=$ink", LightPlaybackStyle.contrast(ink) >= 7.0)
            assertEquals(Color(0xFF1C1C1E),ink)
            val pastel=LightPlaybackStyle.pastel(source)
            val hsv=FloatArray(3).also { android.graphics.Color.colorToHSV(pastel.toArgb(),it) }
            assertTrue(hsv[1] in .24f.. .36f)
            assertTrue(hsv[2] in .83f.. .93f)
            assertNotEquals(Color.Black, ink)
        }
    }
    @Test fun `neutral black white and grey covers use charcoal not synthetic tinted black`() {
        for (value in listOf(0, 32, 128, 240, 255)) {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.rgb(value, value, value))
            }
            val colors = LightPlaybackStyle.colors(DominantColorExtractor.extractChameleonSync(bitmap))
            assertEquals(Color(0xFF1C1C1E), colors.ink)
            assertTrue(LightPlaybackStyle.contrast(colors.ink) >= 7)
            bitmap.recycle()
        }
    }
    @Test fun `secondary accent is retained and can supply hue when dominant is neutral`() {
        val colors = LightPlaybackStyle.colors(swatches(0xFF888888.toInt(), 0xFF245AE5.toInt()))
        assertEquals(Color(0xFF1C1C1E),colors.ink)
        assertTrue(LightPlaybackStyle.contrast(colors.foreground!!.secondary) >= 7)
        val split = LightPlaybackStyle.colors(swatches(0xFFE52A40.toInt(), 0xFF245AE5.toInt())).foreground!!
        assertEquals(split.primary, split.secondary)
    }
    @Test fun `missing artwork uses neutral charcoal rather than the hashed fallback hue`() {
        val colors = LightPlaybackStyle.colors(DominantColorExtractor.fallbackChameleonSwatches("missing"), false)
        assertEquals(Color(0xFF1C1C1E), colors.ink)
    }
    @Test fun `hierarchy maintains AA after compositing not merely before opacity`() {
        for (source in listOf(0xFFFF002A, 0xFF11BB55, 0xFF1122FF, 0xFFDDCC00, 0xFF888888)) {
            val fg = LightPlaybackStyle.colors(swatches(source.toInt())).foreground!!
            assertTrue(LightPlaybackStyle.contrast(fg.primary) >= 7)
            assertTrue(LightPlaybackStyle.contrast(fg.inactiveLyric) >= 4.5)
            assertTrue(LightPlaybackStyle.contrast(fg.sungLyric) >= 3)
            assertTrue(fg.inactiveLyric.alpha > fg.sungLyric.alpha)
            for (color in listOf(fg.inactiveLyric, fg.sungLyric, fg.unplayed, fg.remaining)) {
                assertEquals(fg.primary.copy(alpha = 1f), color.copy(alpha = 1f))
            }
            assertTrue(LightPlaybackStyle.contrast(fg.remaining) >= 4.5)
            assertTrue(LightPlaybackStyle.contrast(fg.unplayed) >= 3)
        }
    }
    @Test fun `requested low opacity alone fails AA and is raised to accessible floor`() {
        val ink = Color(0xFF1C1C1E)
        assertTrue(LightPlaybackStyle.contrast(ink.copy(alpha = 0.28f)) < 3)
        val accessible = LightPlaybackStyle.readable(ink, 0.28f, 4.5)
        assertTrue(accessible.alpha > 0.28f)
        assertTrue(LightPlaybackStyle.contrast(accessible) >= 4.5)
    }
    @Test fun `bounded frost protects contrast over black white and saturated artwork`() {
        val ink = LightPlaybackStyle.colors(swatches(0xFFE32971.toInt())).ink
        for (source in listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue)) {
            val background = LightPlaybackStyle.frost.copy(alpha = LightPlaybackStyle.minimumShadeAlpha).compositeOver(source)
            assertTrue(ColorUtils.calculateContrast(ink.toArgb(), background.toArgb()) >= 7)
        }
    }
    @Test fun `light glass cannot reintroduce a dark playback veil over small text`() {
        val colors = LightPlaybackStyle.colors(swatches(0xFFE32971.toInt()))
        val glassBackground = colors.glass.compositeOver(LightPlaybackStyle.darkestBackground)
        assertTrue(ColorUtils.calculateLuminance(glassBackground.toArgb()) >= ColorUtils.calculateLuminance(LightPlaybackStyle.darkestBackground.toArgb()))
        assertTrue(LightPlaybackStyle.contrast(colors.foreground!!.metadata, glassBackground) >= 4.5)
    }
    @Test fun `light shade mirrors every dark anchor including reading mode`() {
        for (reading in listOf(false, true)) {
            val dark = PlaybackReferenceStyle.shadeStops(reading)
            val light = LightPlaybackStyle.shadeStops(reading)
            assertEquals(dark.map { it.first }, light.map { it.first })
            assertEquals(0.72f, light[2].second.alpha, 0.005f)
            assertEquals(if (reading) 0.76f else 0.96f, light.last().second.alpha, 0.005f)
            assertTrue(light.all { it.second.alpha >= LightPlaybackStyle.minimumShadeAlpha - 0.001f })
        }
    }
    @Test fun `every light shade endpoint retains seven to one contrast on any cover`() {
        for (source in listOf(0xFFE32971, 0xFF156ADE, 0xFFEECC11, 0xFF55AA66, 0xFF888888)) {
            val colors = ArtworkColors.playback(swatches(source.toInt()), false)
            for (reading in listOf(false, true)) for ((_, shade) in LightPlaybackStyle.shadeStops(reading)) {
                for (art in listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue)) {
                    assertTrue(LightPlaybackStyle.contrast(colors.ink, shade.compositeOver(art)) >= 7)
                }
            }
        }
    }
    @Test fun `ordinary dark reference remains neutral and untouched`() {
        val dark = ArtworkColors.playback(swatches(0xFFE32971.toInt()), true)
        assertFalse(dark.bright)
        assertFalse(dark.foreground!!.deepInk)
        assertEquals(PlaybackForeground.reference(), dark.foreground)
    }
}
