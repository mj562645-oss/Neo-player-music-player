package com.neoplayer.app.ui.theme

import android.app.Application
import android.graphics.Bitmap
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
class AdaptiveColorSystemTest {
    private fun swatches(color: Int): ChameleonSwatches {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return try { DominantColorExtractor.extractChameleonSync(bitmap) } finally { bitmap.recycle() }
    }
    @Test fun `light uses exact white canvas ink slate coral and grouped tokens`() {
        val scheme = neoLightColorScheme()
        assertEquals(Color.White, scheme.background)
        assertEquals(Color.Black, scheme.onBackground)
        assertEquals(Color(0xFF1C1C1E), scheme.autoInk)
        assertEquals(Color(0xFF8E8E93), scheme.onSurfaceVariant)
        assertEquals(Color(0xFFFA2D48), scheme.primary)
        assertEquals(Color(0xFFF2F2F7), scheme.surface)
    }
    @Test fun `explicit appearances override device and system follows it`() {
        for (deviceDark in listOf(true, false)) {
            assertFalse(resolveDarkTheme(ThemeMode.LIGHT, deviceDark))
            assertTrue(resolveDarkTheme(ThemeMode.DARK, deviceDark))
            assertEquals(deviceDark,resolveDarkTheme(ThemeMode.SYSTEM, deviceDark))
        }
    }
    @Test fun `white cover detected before normalized palette filters white out`() {
        val extracted = swatches(android.graphics.Color.WHITE)
        assertTrue(extracted.brightArtwork)
        val colors = ArtworkColors.from(extracted)
        assertEquals(NeoLightTokens.ink, colors.ink)
        assertTrue(ColorUtils.calculateLuminance(colors.canvas.toArgb()) > 0.8)
    }
    @Test fun `pastel with high hsl saturation still selects charcoal`() {
        val colors = ArtworkColors.from(swatches(0xFFFFF5DA.toInt()))
        assertTrue(colors.bright)
        assertEquals(NeoLightTokens.ink, colors.ink)
        assertEquals(0.35f, colors.muted.alpha, 0.01f)
    }
    @Test fun `rich covers retain white ink and every mesh endpoint passes contrast`() {
        for (source in listOf(0xFFCC1638.toInt(), 0xFFFFFF00.toInt(), 0xFF1466E8.toInt(), android.graphics.Color.BLACK)) {
            val colors = ArtworkColors.from(swatches(source))
            assertFalse(colors.bright)
            assertEquals(Color.White, colors.ink)
            for (background in listOf(colors.primary, colors.secondary, colors.canvas)) {
                assertTrue("source=$source background=$background", ColorUtils.calculateContrast(colors.ink.toArgb(), background.toArgb()) >= 4.5)
            }
        }
    }
    @Test fun `a small white logo does not invert a predominantly dark cover`() {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
            for (y in 0..20) for (x in 0..95) setPixel(x, y, android.graphics.Color.WHITE)
        }
        assertFalse(DominantColorExtractor.extractChameleonSync(bitmap).brightArtwork)
        bitmap.recycle()
    }
    @Test fun `bright cover endpoints keep charcoal readable and dark glass`() {
        val colors = ArtworkColors.from(swatches(0xFFFFFAFD.toInt()))
        for (background in listOf(colors.primary, colors.secondary, colors.canvas)) {
            assertTrue(ColorUtils.calculateContrast(colors.ink.toArgb(), background.toArgb()) >= 4.5)
        }
        assertEquals(Color.Black.copy(alpha = 0.08f), colors.glass)
    }
    @Test fun `explicit selected palette does not drift to cover accent in light mode`() {
        val config = NeoThemeConfig(darkTheme = false, palette = NeoPalettes.CobaltStudio,
            hasActiveTrackArt = true, chameleonAccent = Color.Green)
        assertEquals(contrastAccent(NeoPalettes.CobaltStudio.accent, NeoBases.lightBackground), config.activeAccent)
        assertFalse(config.isDark)
    }
    @Test fun `nested surface dismissal restores underlying contrast not browse contrast`() {
        val bars = SystemBarPolarity()
        val player = Any(); val queue = Any()
        assertNull(bars.lightIconsBackground)
        bars.update(player, false)
        bars.update(queue, true)
        assertEquals(true, bars.lightIconsBackground)
        bars.update(player, true)
        bars.update(player, false)
        assertEquals(true, bars.lightIconsBackground)
        bars.remove(queue)
        assertEquals(false, bars.lightIconsBackground)
        bars.remove(player)
        assertNull(bars.lightIconsBackground)
    }

    @Test fun `chameleon follows active cover only when explicitly selected in either appearance`() {
        for (dark in listOf(true, false)) {
            val auto = NeoThemeConfig(darkTheme = dark, palette = NeoPalettes.Chameleon, hasActiveTrackArt = true, chameleonAccent = Color.Green)
            fun expected(c: Color) = if(dark) c else contrastAccent(c, NeoBases.lightBackground)
            assertEquals(expected(Color.Green), auto.activeAccent)
            assertEquals(expected(NeoPalettes.Chameleon.accent), auto.copy(hasActiveTrackArt = false).activeAccent)
            assertEquals(expected(NeoPalettes.CobaltStudio.accent), auto.copy(palette = NeoPalettes.CobaltStudio).activeAccent)
        }
    }

    @Test fun `playback mode overrides bright cover polarity but not collection detail policy`() {
        val cover = swatches(0xFFFFFAFD.toInt())
        val dark = ArtworkColors.playback(cover, true)
        assertEquals(PlaybackForeground.reference().primary, dark.ink); assertEquals(PlaybackReferenceStyle.canvas, dark.canvas)
        assertEquals(PlaybackReferenceStyle.glassTop, dark.glass)
        assertTrue(ArtworkColors.from(cover).bright)
    }
    @Test fun `light playback keeps source hues and uses contrast bounded tinted ink`() {
        val source = swatches(0xFF56143B.toInt())
        val light = ArtworkColors.playback(source, false)
        assertEquals(Color(0xFF101016), light.canvas)
        assertFalse(light.bright)
        assertFalse(light.foreground!!.deepInk)
        assertEquals(WhiteGlowPlaybackStyle.rich(source.artworkPrimaryArgb), light.primary)
        assertEquals(WhiteGlowPlaybackStyle.rich(source.artworkSecondaryArgb), light.secondary)
        assertEquals(PlaybackReferenceStyle.glassTop, light.glass)
        assertEquals(Color.White,light.ink)
    }

    @Test fun `immersive swatches remain rich bounded and white-readable`() {
        for(source in listOf(0xFF000000,0xFFFFFFFF,0xFFFF0000,0xFF00FF00,0xFF0000FF)) {
            val color=WhiteGlowPlaybackStyle.rich(source.toInt())
            val hsv=FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(),it) }
            assertTrue(hsv[2] in .23f.. .43f)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(Color.White.toArgb(),color.toArgb())>=4.5)
        }
    }
    @Test fun `shared adaptive shade is lighter than dark revision and keeps white contrast`() {
        val previous = listOf(.48f, .54f, .72f, .88f)
        val current = moodyAlbumShadeStops()
        assertEquals(previous.size, current.size)
        current.forEachIndexed { index, (_, shade) ->
            assertTrue(shade.alpha < previous[index])
            for (source in listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFFFFFFFF.toInt())) {
                val input = albumAmbientColor(source)
                val before = ColorUtils.compositeColors(Color(0xFF111010).copy(alpha=previous[index]).toArgb(), input)
                val after = ColorUtils.compositeColors(shade.toArgb(), input)
                assertTrue(ColorUtils.calculateLuminance(after) > ColorUtils.calculateLuminance(before))
                assertTrue(ColorUtils.calculateContrast(android.graphics.Color.WHITE, after) >= 4.5)
            }
        }
    }

    @Test fun `cinematic palette preserves monochrome without artificial complementary hues`() {
        val mono=ChameleonSwatches(0xFF777777.toInt(),0xFF777777.toInt(),0xFF777777.toInt(),0xFF777777.toInt())
        val palette=albumOrbitPalette(mono)
        assertEquals(4,palette.size);assertEquals(1,palette.distinct().size)
        for(c in palette) {
            assertTrue(ColorUtils.calculateLuminance(c) in .015.. .225)
            for((_,shade) in moodyAlbumShadeStops()) {
                val behind=ColorUtils.compositeColors(shade.toArgb(),c)
                assertTrue(ColorUtils.calculateContrast(android.graphics.Color.WHITE,behind)>=4.5)
            }
        }
    }
    @Test fun `moody orbit uses prescribed warm and calm motion ranges`() {
        assertEquals(AlbumOrbitMotion(10_000,1.12f,1.24f,16f,4f),albumOrbitMotion(0xFFFF2200.toInt()))
        assertEquals(AlbumOrbitMotion(18_000,1.10f,1.16f,8f,0f),albumOrbitMotion(0xFF2244FF.toInt()))
        assertEquals(18_000,albumOrbitMotion(0xFF777777.toInt()).periodMs)
    }
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun `ultra diffused artwork is 32 pixels and leaves the sharp source untouched`() = kotlinx.coroutines.runBlocking {
        val original=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        original.eraseColor(android.graphics.Color.RED)
        for(y in 0 until 64) for(x in 32 until 64) original.setPixel(x,y,android.graphics.Color.BLUE)
        val result=albumGlimpseBitmap(original,800f)
        try {
            assertFalse(original.isRecycled);assertEquals(android.graphics.Color.RED,original.getPixel(0,0))
            assertEquals(32,result.width);assertEquals(32,result.height)
            assertTrue(android.graphics.Color.red(result.getPixel(4,16))>android.graphics.Color.blue(result.getPixel(4,16)))
            assertTrue(android.graphics.Color.blue(result.getPixel(27,16))>android.graphics.Color.red(result.getPixel(27,16)))
            for(x in 0 until 32) assertTrue(ColorUtils.calculateLuminance(result.getPixel(x,16)) in .015.. .225)
        } finally {result.recycle();original.recycle()}
    }
}
