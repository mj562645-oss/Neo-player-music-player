package com.neoplayer.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class ChameleonSwatches(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val deepBackdropArgb: Int,
    val vibrantAccentArgb: Int
)

object DominantColorExtractor {
    private val cache = LruCache<String, Pair<Int, Int>>(128)
    private val chameleonCache = LruCache<String, ChameleonSwatches>(128)

    fun extractSync(bitmap: Bitmap): Pair<Int, Int> {
        val swatches = extractChameleonSync(bitmap)
        return swatches.primaryArgb to swatches.secondaryArgb
    }

    fun extractChameleonSync(bitmap: Bitmap): ChameleonSwatches {
        val palette = Palette.from(bitmap).maximumColorCount(24).generate()
        val dominant = palette.dominantSwatch?.rgb ?: 0xFF222834.toInt()
        val vibrant = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: dominant
        val secondaryRaw = palette.darkVibrantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: palette.lightMutedSwatch?.rgb
            ?: dominant
        val tertiaryRaw = palette.darkMutedSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: dominant

        return normalizeSwatches(
            primaryRaw = vibrant,
            secondaryRaw = secondaryRaw,
            backdropRaw = tertiaryRaw
        )
    }

    private fun normalizeSwatches(
        primaryRaw: Int,
        secondaryRaw: Int,
        backdropRaw: Int
    ): ChameleonSwatches {
        val hslPrimary = FloatArray(3)
        ColorUtils.colorToHSL(primaryRaw, hslPrimary)

        val hslSecondary = FloatArray(3)
        ColorUtils.colorToHSL(secondaryRaw, hslSecondary)

        val hslBackdrop = FloatArray(3)
        ColorUtils.colorToHSL(backdropRaw, hslBackdrop)

        val isAchromatic = hslPrimary[1] < 0.09f && hslSecondary[1] < 0.09f

        // Atmospheric primary cloud (lush mid-dark tone for ambient radial light)
        val tunedPrimary = FloatArray(3).apply {
            this[0] = hslPrimary[0]
            this[1] = if (isAchromatic) hslPrimary[1].coerceIn(0f, 0.08f) else hslPrimary[1].coerceIn(0.24f, 0.78f)
            this[2] = if (isAchromatic) hslPrimary[2].coerceIn(0.24f, 0.42f) else hslPrimary[2].coerceIn(0.22f, 0.44f)
        }.let { ColorUtils.HSLToColor(it) }

        // Atmospheric secondary canopy cloud
        val tunedSecondary = FloatArray(3).apply {
            this[0] = hslSecondary[0]
            this[1] = if (isAchromatic) hslSecondary[1].coerceIn(0f, 0.07f) else hslSecondary[1].coerceIn(0.20f, 0.72f)
            this[2] = if (isAchromatic) hslSecondary[2].coerceIn(0.16f, 0.34f) else hslSecondary[2].coerceIn(0.16f, 0.36f)
        }.let { ColorUtils.HSLToColor(it) }

        // Deep grounded studio backdrop
        val tunedBackdrop = FloatArray(3).apply {
            this[0] = hslBackdrop[0]
            this[1] = if (isAchromatic) 0.03f else hslBackdrop[1].coerceIn(0.14f, 0.48f)
            this[2] = hslBackdrop[2].coerceIn(0.06f, 0.12f)
        }.let { ColorUtils.HSLToColor(it) }

        // Readable Chameleon accent for controls, sliders & active glass highlights
        val tunedAccent = FloatArray(3).apply {
            this[0] = hslPrimary[0]
            this[1] = if (isAchromatic) 0.12f else hslPrimary[1].coerceIn(0.52f, 0.88f)
            this[2] = if (isAchromatic) 0.72f else hslPrimary[2].coerceIn(0.56f, 0.68f)
        }.let { ColorUtils.HSLToColor(it) }

        return ChameleonSwatches(
            primaryArgb = tunedPrimary,
            secondaryArgb = tunedSecondary,
            deepBackdropArgb = tunedBackdrop,
            vibrantAccentArgb = tunedAccent
        )
    }

    suspend fun extractFromUri(context: Context, artworkUri: String?, fallbackSeed: String): Pair<Int, Int> {
        val key = artworkUri ?: "seed:$fallbackSeed"
        cache.get(key)?.let { return it }
        val swatches = extractChameleonFromUri(context, artworkUri, fallbackSeed)
        val pair = swatches.primaryArgb to swatches.secondaryArgb
        cache.put(key, pair)
        return pair
    }

    suspend fun extractChameleonFromUri(
        context: Context,
        artworkUri: String?,
        fallbackSeed: String,
        hintPrimaryArgb: Int? = null,
        hintSecondaryArgb: Int? = null
    ): ChameleonSwatches {
        val key = artworkUri?.takeIf { it.isNotBlank() } ?: "seed:$fallbackSeed:${hintPrimaryArgb ?: 0}"
        chameleonCache.get(key)?.let { return it }

        val extracted = withContext(Dispatchers.IO) {
            if (!artworkUri.isNullOrBlank()) {
                runCatching {
                    val uri = Uri.parse(artworkUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        val bmp = BitmapFactory.decodeStream(stream, null, opts)
                        if (bmp != null) {
                            val colors = extractChameleonSync(bmp)
                            bmp.recycle()
                            colors
                        } else null
                    }
                }.getOrNull()
            } else null
        } ?: run {
            if (hintPrimaryArgb != null && hintPrimaryArgb != 0xFF2B1B24.toInt()) {
                val sec = hintSecondaryArgb ?: hintPrimaryArgb
                normalizeSwatches(hintPrimaryArgb, sec, sec)
            } else {
                val (f1, f2) = fallbackColors(fallbackSeed)
                normalizeSwatches(f1, f2, f2)
            }
        }

        chameleonCache.put(key, extracted)
        return extracted
    }

    fun fallbackChameleonSwatches(
        fallbackSeed: String,
        hintPrimaryArgb: Int? = null,
        hintSecondaryArgb: Int? = null
    ): ChameleonSwatches {
        return if (hintPrimaryArgb != null && hintPrimaryArgb != 0xFF2B1B24.toInt()) {
            val sec = hintSecondaryArgb ?: hintPrimaryArgb
            normalizeSwatches(hintPrimaryArgb, sec, sec)
        } else {
            val (f1, f2) = fallbackColors(fallbackSeed)
            normalizeSwatches(f1, f2, f2)
        }
    }

    fun fallbackColors(seed: String): Pair<Int, Int> {
        val palettes = listOf(
            0xFF284952.toInt() to 0xFF192838.toInt(),
            0xFF473358.toInt() to 0xFF22223B.toInt(),
            0xFF56422D.toInt() to 0xFF27222D.toInt(),
            0xFF26493E.toInt() to 0xFF1A2B33.toInt(),
            0xFF4A2B3B.toInt() to 0xFF1F2338.toInt(),
            0xFF333D54.toInt() to 0xFF1E222E.toInt()
        )
        val idx = abs(seed.hashCode()) % palettes.size
        return palettes[idx]
    }
}
