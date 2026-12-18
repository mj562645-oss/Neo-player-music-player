package com.neoplayer.app.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import com.neoplayer.app.ui.theme.AmbientArtworkBlur
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AmbientArtworkBlurTest {
    @Test fun `fallback is bounded preserves aspect and does not recycle shared cover`() = runBlocking {
        val input = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val output = AmbientArtworkBlur().transform(input, Size.ORIGINAL)
        assertEquals(128, output.width); assertEquals(64, output.height)
        assertEquals(Color.RED, output.getPixel(64, 32))
        assertFalse(input.isRecycled); assertEquals(Color.RED, input.getPixel(0, 0))
        assertNotSame(input, output)
    }
    @Test fun `blur softens edge while leaving source pixels untouched`() = runBlocking {
        val input = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        for (y in 0 until 128) for (x in 0 until 128) input.setPixel(x, y, if (x < 64) Color.BLACK else Color.WHITE)
        val output = AmbientArtworkBlur().transform(input, Size.ORIGINAL)
        assertTrue(Color.red(output.getPixel(63, 64)) in 1..254)
        assertEquals(Color.BLACK, input.getPixel(63, 64))
        assertEquals(Color.WHITE, input.getPixel(64, 64))
    }
}
