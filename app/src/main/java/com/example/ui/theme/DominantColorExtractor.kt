package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

object DominantColorExtractor {
    private val cache = LruCache<String, Pair<Int, Int>>(128)

    fun extractSync(bitmap: Bitmap): Pair<Int, Int> {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val primary = palette.vibrantSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: 0xFF2B1B24.toInt()
        val secondary = palette.mutedSwatch?.rgb
            ?: palette.darkMutedSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: 0xFF1A1E2E.toInt()
        return primary to secondary
    }

    suspend fun extractFromUri(context: Context, artworkUri: String?, fallbackSeed: String): Pair<Int, Int> {
        val key = artworkUri ?: "seed:$fallbackSeed"
        cache.get(key)?.let { return it }

        val extracted = withContext(Dispatchers.IO) {
            if (!artworkUri.isNullOrBlank()) {
                runCatching {
                    val uri = Uri.parse(artworkUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        val bmp = BitmapFactory.decodeStream(stream, null, opts)
                        if (bmp != null) {
                            val colors = extractSync(bmp)
                            bmp.recycle()
                            colors
                        } else null
                    }
                }.getOrNull()
            } else null
        } ?: fallbackColors(fallbackSeed)

        cache.put(key, extracted)
        return extracted
    }

    fun fallbackColors(seed: String): Pair<Int, Int> {
        val palettes = listOf(
            0xFF4A2535.toInt() to 0xFF1F233A.toInt(),
            0xFF223C4A.toInt() to 0xFF1B2436.toInt(),
            0xFF3E294D.toInt() to 0xFF21243E.toInt(),
            0xFF4B3723.toInt() to 0xFF25212E.toInt(),
            0xFF224234.toInt() to 0xFF1B2A32.toInt(),
            0xFF3B2C2E.toInt() to 0xFF20222C.toInt()
        )
        val idx = abs(seed.hashCode()) % palettes.size
        return palettes[idx]
    }
}
