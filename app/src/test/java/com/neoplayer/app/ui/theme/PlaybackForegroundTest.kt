package com.neoplayer.app.ui.theme

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PlaybackForegroundTest {
    private val dominant = Color(0xFFB52F51)
    private val vibrant = Color(0xFFB52F51)
    @Test fun `dark foreground uses exact sRGB album tint percentages and secondary alphas`() {
        val tokens = PlaybackForeground.resolve(dominant, vibrant, true, 0.9)
        assertFalse(tokens.deepInk)
        assertEquals(Color(ColorUtils.blendARGB(Color.White.toArgb(), dominant.toArgb(), 0.08f)), tokens.primary)
        assertEquals(albumMix(Color.White, dominant, 0.15f).copy(alpha = 0.65f), tokens.metadata)
        assertEquals(albumMix(Color.White, dominant, 0.15f).copy(alpha = 0.35f), tokens.inactiveLyric)
        assertEquals(tokens.primary, tokens.played)
        assertEquals(0.22f, tokens.unplayed.alpha, 0.005f)
        assertEquals(Color(0xFF0E0E12), tokens.onPlay)
        assertEquals(BlendMode.Screen, tokens.textBlend)
    }
    @Test fun `pastel light foreground uses darkened vibrant hue and multiply`() {
        val tokens = PlaybackForeground.resolve(dominant, vibrant, false, 0.8)
        assertTrue(tokens.deepInk)
        assertEquals(darkAlbumInk(vibrant), tokens.primary)
        assertEquals(tokens.primary.copy(alpha = 0.68f), tokens.metadata)
        assertEquals(tokens.primary.copy(alpha = 0.26f), tokens.inactiveLyric)
        assertEquals(Color.Black.copy(alpha = 0.15f), tokens.unplayed)
        assertEquals(Color.Black.copy(alpha = 0.18f), tokens.inactiveIcon)
        assertEquals(tokens.primary, tokens.played)
        assertEquals(Color.White, tokens.onPlay)
        assertEquals(BlendMode.Multiply, tokens.textBlend)
    }
    @Test fun `luminance boundary selects ink at 055 and off white below regardless of cover brightness`() {
        assertTrue(PlaybackForeground.resolve(dominant, vibrant, false, 0.55).deepInk)
        assertFalse(PlaybackForeground.resolve(Color.White, vibrant, false, 0.54999).deepInk)
        assertFalse(PlaybackForeground.resolve(Color.White, vibrant, true, 1.0).deepInk)
    }
    @Test fun `unknown luminance never accidentally selects dark ink`() {
        for (value in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            assertFalse(PlaybackForeground.resolve(dominant, vibrant, false, value).deepInk)
        }
    }
    @Test fun `light rendered wash is 82 percent white even for a black cover`() {
        val colors = ArtworkColors.playback(ChameleonSwatches(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFFFF0000.toInt()), false)
        assertEquals(lightPlaybackWash(0xFF000000.toInt()), colors.canvas)
        assertTrue(colors.bright)
        for (endpoint in listOf(colors.canvas, colors.primary, colors.secondary)) {
            assertTrue(ColorUtils.calculateLuminance(endpoint.toArgb()) >= 0.55)
            assertTrue(ColorUtils.calculateContrast(colors.ink.toArgb(), endpoint.toArgb()) >= 4.5)
        }
    }
    @Test fun `dark mesh endpoints preserve contrast with tinted white across saturated colors`() {
        for (argb in listOf(0xFF000000, 0xFFFFFFFF, 0xFFFFFF00, 0xFF1F4FAA, 0xFFFF0044)) {
            val source = argb.toInt()
            val colors = ArtworkColors.playback(ChameleonSwatches(source, source, source, source), true)
            for (endpoint in listOf(colors.primary, colors.secondary, colors.canvas)) {
                assertTrue(ColorUtils.calculateContrast(colors.ink.toArgb(), endpoint.toArgb()) >= 4.5)
            }
        }
    }
    @Test fun `vibrant album hues retain hue with 15 to 20 percent lightness and safe contrast`() {
        for (source in listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta)) {
            val hsl = FloatArray(3); val sourceHsl = FloatArray(3)
            ColorUtils.colorToHSL(darkAlbumInk(source).toArgb(), hsl)
            ColorUtils.colorToHSL(source.toArgb(), sourceHsl)
            assertEquals(sourceHsl[0], hsl[0], 2f)
            assertTrue(hsl[2] in 0.15f..0.20f)
            assertTrue(ColorUtils.calculateContrast(darkAlbumInk(source).toArgb(), lightPlaybackWash(source.toArgb()).toArgb()) >= 4.5)
        }
    }
    @Test fun `white and pastel covers stay in bounded cool neutral range`() {
        for (source in listOf(0xFFFFFFFF, 0xFFFFFAF0, 0xFFF3F6FF)) {
            val color = lightPlaybackWash(source.toInt()).toArgb()
            assertTrue(android.graphics.Color.red(color) in 242..248)
            assertTrue(android.graphics.Color.green(color) in 242..248)
            assertTrue(android.graphics.Color.blue(color) in 247..250)
        }
        assertEquals(NeoLightTokens.ink, darkAlbumInk(Color.White))
        assertEquals(NeoLightTokens.ink, darkAlbumInk(Color.Black))
    }
    @Test fun `black and saturated covers lift in light mode without switching appearance`() {
        for (source in listOf(0xFF000000, 0xFF10000A, 0xFF0000FF, 0xFF00FF00)) {
            val argb = source.toInt()
            val colors = ArtworkColors.playback(ChameleonSwatches(argb, argb, argb, argb), false)
            assertTrue(colors.bright)
            assertTrue(colors.foreground!!.deepInk)
            assertTrue(ColorUtils.calculateLuminance(colors.canvas.toArgb()) >= 0.55)
            assertTrue(ColorUtils.calculateContrast(colors.ink.toArgb(), colors.canvas.toArgb()) >= 4.5)
            assertEquals(0.65f, colors.glass.alpha, 0.005f)
        }
    }
    @Test fun `darkest source extraction ignores transparent pixels and never recycles shared image`() {
        val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFFFEECC.toInt())
            setPixel(1, 1, 0xFF102030.toInt()); setPixel(2, 2, 0x00000000)
        }
        assertEquals(0xFF102030.toInt(), DominantColorExtractor.extractChameleonSync(bitmap).artworkDarkestArgb)
        assertFalse(bitmap.isRecycled)
        bitmap.recycle()
    }
}
