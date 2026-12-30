package com.neoplayer.app.ui.theme

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.BlendMode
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
class PlaybackForegroundTest {
    private fun swatches(source: Int) = ChameleonSwatches(source, source, source, source)
    @Test fun `reference foreground is neutral bright ink with a pale primary disc and dark glyph`() {
        val tokens = PlaybackForeground.reference()
        assertEquals(Color(0xFFFFFAFD), tokens.primary)
        assertEquals(Color(0xFF16131A), tokens.onPlay)
        assertFalse(tokens.deepInk)
        assertTrue(ColorUtils.calculateContrast(tokens.onPlay.toArgb(), tokens.primary.toArgb()) > 15)
    }
    @Test fun `secondary lyrics are legible instead of the rejected faint 26 percent ink`() {
        val tokens = PlaybackForeground.reference()
        assertEquals(Color.White.copy(alpha = 0.64f), tokens.inactiveLyric)
        assertEquals(Color.White.copy(alpha = 0.72f), tokens.metadata)
        assertEquals(Color.White.copy(alpha = 0.72f), tokens.inactiveIcon)
    }
    @Test fun `progress and volume use white tracks and neutral translucent remainder`() {
        val tokens = PlaybackForeground.reference()
        assertEquals(Color.White, tokens.played)
        assertEquals(Color.White.copy(alpha = 0.32f), tokens.unplayed)
    }
    @Test fun `text uses ordinary source over not screen or multiply layers`() {
        assertEquals(BlendMode.SrcOver, PlaybackForeground.reference().textBlend)
    }
    @Test fun `playback follows appearance with shared artwork and opposite ink polarity`() {
        for (source in listOf(0xFF000000, 0xFFFFFFFF, 0xFFED3355, 0xFF183ABD)) {
            val dark = ArtworkColors.playback(swatches(source.toInt()), true)
            val light = ArtworkColors.playback(swatches(source.toInt()), false)
            assertFalse(dark.bright)
            assertEquals(PlaybackReferenceStyle.canvas, dark.canvas)
            assertEquals(PlaybackForeground.reference(), dark.foreground)
            assertTrue(light.bright)
            assertTrue(light.foreground!!.deepInk)
            assertTrue(LightPlaybackStyle.contrast(light.ink) >= 7)
        }
    }
    @Test fun `white cover worst case retains normal text contrast at every shade stop`() {
        for ((_, shade) in PlaybackReferenceStyle.shadeStops()) {
            val rendered = ColorUtils.compositeColors(shade.toArgb(), Color.White.toArgb())
            assertTrue(ColorUtils.calculateContrast(PlaybackForeground.reference().primary.toArgb(), rendered) >= 4.5)
        }
    }
    @Test fun `reference keeps a recognisable middle artwork and near black lower controls`() {
        val stops = PlaybackReferenceStyle.shadeStops()
        assertEquals(0f, stops.first().first, 0f); assertEquals(1f, stops.last().first, 0f)
        assertTrue(stops.toList().zipWithNext().all { (a, b) -> a.first < b.first })
        assertEquals(0.56f, stops[2].second.alpha, 0.005f)
        assertEquals(0.96f, stops.last().second.alpha, 0.005f)
        assertEquals(1f, PlaybackReferenceStyle.artworkSaturation, 0f)
        assertTrue(PlaybackReferenceStyle.artworkScale <= 1.03f)
    }
    @Test fun `glass fill is translucent with a warm brighter top rim not a white capsule`() {
        assertTrue(PlaybackReferenceStyle.glassTop.alpha < 0.20f)
        assertTrue(PlaybackReferenceStyle.glassBottom.alpha < 0.30f)
        assertTrue(PlaybackReferenceStyle.rimTop.alpha > PlaybackReferenceStyle.rimBottom.alpha)
        assertEquals(18f, PlaybackReferenceStyle.glassBlurPx, 0f)
    }
    @Test fun `artworkless fallback remains readable in either browse appearance`() {
        for (dark in listOf(true, false)) for (source in listOf(0xFF000000, 0xFFFFFFFF, 0xFFFFFF00, 0xFF1F4FAA, 0xFFFF0044)) {
            val colors = ArtworkColors.playback(swatches(source.toInt()), dark)
            for (endpoint in listOf(colors.primary, colors.secondary, colors.canvas)) {
                val background = if (dark) endpoint else LightPlaybackStyle.frost.copy(alpha = LightPlaybackStyle.minimumShadeAlpha).compositeOver(endpoint)
                assertTrue(ColorUtils.calculateContrast(colors.ink.toArgb(), background.toArgb()) >= 4.5)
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
