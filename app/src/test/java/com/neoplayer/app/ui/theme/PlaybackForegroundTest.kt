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
    private val darkest = Color(0xFF180D24)
    @Test fun `dark foreground uses exact sRGB album tint percentages and secondary alphas`() {
        val tokens = PlaybackForeground.resolve(dominant, darkest, true, 0.9)
        assertFalse(tokens.deepInk)
        assertEquals(Color(ColorUtils.blendARGB(Color.White.toArgb(), dominant.toArgb(), 0.08f)), tokens.primary)
        assertEquals(albumMix(Color.White, dominant, 0.15f).copy(alpha = 0.65f), tokens.metadata)
        assertEquals(albumMix(Color.White, dominant, 0.15f).copy(alpha = 0.35f), tokens.inactiveLyric)
        assertEquals(tokens.primary, tokens.played)
        assertEquals(0.22f, tokens.unplayed.alpha, 0.005f)
        assertEquals(Color(0xFF0E0E12), tokens.onPlay)
        assertEquals(BlendMode.Screen, tokens.textBlend)
    }
    @Test fun `pastel light foreground uses darkest extracted tone and multiply`() {
        val tokens = PlaybackForeground.resolve(dominant, darkest, false, 0.8)
        assertTrue(tokens.deepInk)
        assertEquals(albumMix(NeoLightTokens.ink, darkest, 0.18f), tokens.primary)
        assertEquals(tokens.primary.copy(alpha = 0.62f), tokens.metadata)
        assertEquals(tokens.primary.copy(alpha = 0.26f), tokens.inactiveLyric)
        assertEquals(0.18f, tokens.unplayed.alpha, 0.005f)
        assertEquals(tokens.primary, tokens.played)
        assertEquals(Color.White, tokens.onPlay)
        assertEquals(BlendMode.Multiply, tokens.textBlend)
    }
    @Test fun `luminance boundary selects ink at 055 and off white below regardless of cover brightness`() {
        assertTrue(PlaybackForeground.resolve(dominant, darkest, false, 0.55).deepInk)
        assertFalse(PlaybackForeground.resolve(Color.White, darkest, false, 0.54999).deepInk)
        assertFalse(PlaybackForeground.resolve(Color.White, darkest, true, 1.0).deepInk)
    }
    @Test fun `unknown luminance never accidentally selects dark ink`() {
        for (value in listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            assertFalse(PlaybackForeground.resolve(dominant, darkest, false, value).deepInk)
        }
    }
    @Test fun `light rendered wash is 82 percent white even for a black cover`() {
        val colors = ArtworkColors.playback(ChameleonSwatches(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFFFF0000.toInt()), false)
        assertEquals(albumMix(Color.White, Color.Black, 0.18f), colors.canvas)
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
