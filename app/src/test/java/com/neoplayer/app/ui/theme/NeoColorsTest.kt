package com.neoplayer.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[36], application=android.app.Application::class)
class NeoColorsTest {
    @Test fun `light roles separate grouped canvas white cards and translucent controls`() {
        val c=neoColors(false)
        assertEquals(Color(0xFFF2F2F7),c.background)
        assertEquals(Color.White,c.surface)
        assertEquals(Color(0xFF1C1C1E),c.textPrimary)
        assertEquals(Color(0xFF6C6C70),c.textSecondary)
        assertTrue(c.glassTint.alpha in .1f.. .5f)
        assertTrue(c.glassHighlight.alpha>.8f)
    }
    @Test fun `palettes change accents not base surfaces and links meet contrast on grouped and white`() {
        for(p in NeoPalettes.presets) for(dark in listOf(true,false)) {
            val c=neoColors(dark,p.accent)
            assertEquals(neoColors(dark).background,c.background)
            assertEquals(neoColors(dark).surface,c.surface)
            for(bg in listOf(c.background,c.surface)) {
                assertTrue("${p.id} link",ColorUtils.calculateContrast(c.accentText.toArgb(),bg.toArgb())>=4.49)
                assertTrue(ColorUtils.calculateContrast(c.textPrimary.toArgb(),bg.toArgb())>=4.5)
                assertTrue(ColorUtils.calculateContrast(c.textSecondary.toArgb(),bg.toArgb())>=4.5)
            }
        }
    }
    @Test fun `high contrast increases text contrast and uses solid glass`() {
        for(dark in listOf(false,true)) {
            val c=neoColors(dark,highContrast=true)
            assertEquals(1f,c.glassTint.alpha,0f)
            assertTrue(ColorUtils.calculateContrast(c.accentText.toArgb(),c.background.toArgb())>=6.99)
        }
    }
    @Test fun `reduce effects requests an opaque readable material without blur`() {
        for(dark in listOf(false,true)) {
            val c=neoColors(dark,reduceEffects=true)
            assertTrue(c.reduceEffects)
            assertEquals(c.surface,c.glassTint)
        }
    }
}
