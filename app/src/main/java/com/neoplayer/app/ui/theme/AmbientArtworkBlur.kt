package com.neoplayer.app.ui.theme

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.roundToInt

/** Cached Coil worker-thread fallback for Android 10/11, which have no RenderEffect blur.
 * Bound the work to a tiny image; three separable box passes approximate an atmospheric blur.
 * Never mutates/recycles Coil's source bitmap (the sharp cover may share the same cache entry).
 */
internal class AmbientArtworkBlur : Transformation {
    override val cacheKey: String = "neo-ambient-blur-128-r12-v1"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val scale = 128f / maxOf(input.width, input.height)
        val width = (input.width * scale).roundToInt().coerceAtLeast(1)
        val height = (input.height * scale).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(input, width, height, true)
        var pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        if (small !== input) small.recycle()
        repeat(3) {
            pixels = pass(pixels, width, height, horizontal = true)
            pixels = pass(pixels, width, height, horizontal = false)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun pass(source: IntArray, width: Int, height: Int, horizontal: Boolean): IntArray {
        val output = IntArray(source.size)
        for (y in 0 until height) for (x in 0 until width) {
            var a = 0; var r = 0; var g = 0; var b = 0
            for (offset in -12..12) {
                val sx = if (horizontal) (x + offset).coerceIn(0, width - 1) else x
                val sy = if (horizontal) y else (y + offset).coerceIn(0, height - 1)
                val color = source[sy * width + sx]
                a += color ushr 24; r += (color ushr 16) and 255
                g += (color ushr 8) and 255; b += color and 255
            }
            output[y * width + x] = ((a / 25) shl 24) or ((r / 25) shl 16) or ((g / 25) shl 8) or (b / 25)
        }
        return output
    }
}
