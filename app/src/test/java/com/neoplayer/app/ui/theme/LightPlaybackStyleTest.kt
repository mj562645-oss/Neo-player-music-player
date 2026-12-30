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
            val hsv=FloatArray(3).also { ColorUtils.colorToHSL(pastel.toArgb(),it) }
            assertTrue(hsv[1] in .21f.. .37f)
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
    @Test fun `light hierarchy uses requested decorative opacity while active text retains contrast`() {
        for (source in listOf(0xFFFF002A, 0xFF11BB55, 0xFF1122FF, 0xFFDDCC00, 0xFF888888)) {
            val fg = LightPlaybackStyle.colors(swatches(source.toInt())).foreground!!
            assertTrue(LightPlaybackStyle.contrast(fg.primary) >= 7)
            assertEquals(.34f,fg.inactiveLyric.alpha,.003f)
            assertEquals(.22f,fg.sungLyric.alpha,.003f)
            assertTrue(fg.inactiveLyric.alpha > fg.sungLyric.alpha)
            for (color in listOf(fg.inactiveLyric, fg.sungLyric, fg.unplayed, fg.remaining)) {
                assertEquals(fg.primary.copy(alpha = 1f), color.copy(alpha = 1f))
            }
            assertEquals(.52f,fg.remaining.alpha,.003f)
            assertEquals(.18f,fg.unplayed.alpha,.003f)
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
        assertEquals(.58f,colors.foreground!!.metadata.alpha,.003f)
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
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun `legacy mesh is bounded opaque and deterministic at 120 pixels`() {
        val palette=listOf(0xFFF6DFE4.toInt(),0xFFDDEAF4.toInt(),0xFFE7E4F5.toInt(),0xFFE3F1E6.toInt())
        val first=pastelMeshBitmap(palette,411f,891f)
        val second=pastelMeshBitmap(palette,411f,891f)
        try {
            assertEquals(120,first.width);assertEquals(120,first.height)
            val pixels=IntArray(120*120);first.getPixels(pixels,0,120,0,0,120,120)
            assertTrue(pixels.all { (it ushr 24)==255 })
            assertEquals(first.getPixel(60,60),second.getPixel(60,60))
            assertTrue(pixels.all { LightPlaybackStyle.contrast(Color(0xFF1C1C1E),Color(it))>=7 })
        } finally {first.recycle();second.recycle()}
    }
    @Test fun `dark lower cover edge selects stronger frost without changing dark playback`() {
        val bitmap=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(android.graphics.Color.WHITE)
            for(y in 36 until 48) for(x in 0 until 48) bitmap.setPixel(x,y,android.graphics.Color.BLACK)
            val swatches=DominantColorExtractor.extractChameleonSync(bitmap)
            assertTrue(swatches.darkBottomEdge)
            assertEquals(.86f,LightPlaybackStyle.colors(swatches).transitionFrost,.003f)
            assertEquals(PlaybackForeground.reference(),ArtworkColors.playback(swatches,true).foreground)
        } finally {bitmap.recycle()}
    }
}
