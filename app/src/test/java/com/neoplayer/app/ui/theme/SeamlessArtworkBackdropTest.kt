package com.neoplayer.app.ui.theme

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// CI pins the SDK36 offline runtime; exercise the SDK-independent legacy worker directly.
@Config(sdk = [36], application = Application::class)
class SeamlessArtworkBackdropTest {
    @Test fun `dissolve stays opaque above feather and fades continuously without a boundary`() {
        for (i in 0..58) assertEquals(1f, artworkDissolveAlpha(i / 100f), .00001f)
        var previous = 1f
        for (i in 58..100) {
            val alpha = artworkDissolveAlpha(i / 100f)
            assertTrue(alpha <= previous)
            assertTrue(alpha in 0f..1f)
            previous = alpha
        }
        assertEquals(0f, artworkDissolveAlpha(1f), 0f)
    }
    @Test fun `scrim is black translucent with the requested control-zone anchors`() {
        val stops = adaptiveArtworkScrim()
        assertEquals(listOf(0f, .18f, .55f, 1f), stops.map { it.first })
        val alphas = listOf(.30f, .08f, .32f, .48f)
        stops.forEachIndexed { i, (_, color) ->
            assertEquals(alphas[i], color.alpha, .003f)
            assertEquals(0, color.toArgb() and 0xFFFFFF)
            assertTrue(color.alpha < .5f)
        }
    }
    @Test fun `missing artwork gradient is deterministic dark and seed adaptive`() {
        val first = missingArtworkColors("album-a")
        assertEquals(first, missingArtworkColors("album-a"))
        assertNotEquals(first, missingArtworkColors("different album"))
        assertEquals(3, first.size)
        first.forEach { assertTrue(androidx.core.graphics.ColorUtils.calculateLuminance(it.toArgb()) < .05) }
    }
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun `api29 fallback really diffuses detail and preserves original source`() = kotlinx.coroutines.runBlocking {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.RED)
        for (y in 0..63) for (x in 32..63) source.setPixel(x, y, android.graphics.Color.BLUE)
        val result = adaptiveArtworkBlur(source, 400f, 800f)
        try {
            assertEquals(32, result.width); assertEquals(32, result.height)
            assertEquals(android.graphics.Color.RED, source.getPixel(0, 0))
            assertFalse(source.isRecycled)
            val middle = result.getPixel(15, 16)
            assertTrue(android.graphics.Color.red(middle) > 0)
            assertTrue(android.graphics.Color.blue(middle) > 0)
            assertTrue(android.graphics.Color.red(result.getPixel(2, 16)) > android.graphics.Color.blue(result.getPixel(2, 16)))
        } finally { result.recycle(); source.recycle() }
    }
}
