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
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest

data class ChameleonSwatches(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val deepBackdropArgb: Int,
    val vibrantAccentArgb: Int,
    val artworkPrimaryArgb: Int = primaryArgb,
    val artworkSecondaryArgb: Int = secondaryArgb,
    val artworkBackdropArgb: Int = deepBackdropArgb,
    val brightArtwork: Boolean = false,
    val artworkDarkestArgb: Int = artworkBackdropArgb,
    val lyricsPrimaryArgb: Int = artworkPrimaryArgb,
    val lyricsSecondaryArgb: Int = artworkSecondaryArgb,
    val darkBottomEdge: Boolean = false,
    val playbackDominantArgb: Int = artworkBackdropArgb,
    val playbackMeshArgb: List<Int> = listOf(artworkPrimaryArgb,artworkSecondaryArgb,vibrantAccentArgb,artworkBackdropArgb)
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

        // Palette excludes white: inspect source pixels before the dark HSL normalization.
        val sample = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        var darkest = dominant; var darkestLuminance = Double.POSITIVE_INFINITY
        var luminance = 0.0; var bright = 0; var saturation = 0f; var count = 0
        var red = 0L; var green = 0L; var blue = 0L
        var bottomLuminance=0.0;var bottomCount=0
        val hsl = FloatArray(3)
        for (y in 0 until sample.height) for (x in 0 until sample.width) {
            val pixel = sample.getPixel(x, y)
            if (android.graphics.Color.alpha(pixel) < 128) continue
            val l = ColorUtils.calculateLuminance(pixel)
            if(y>=sample.height*3/4) {bottomLuminance+=l;bottomCount++}
            if (l < darkestLuminance) { darkestLuminance = l; darkest = pixel or (0xFF shl 24) }
            luminance += l; if (l >= 0.70) bright++
            val channels = listOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
            saturation += (channels.max() - channels.min()) / 255f; count++
            red += android.graphics.Color.red(pixel); green += android.graphics.Color.green(pixel); blue += android.graphics.Color.blue(pixel)
        }
        if (sample !== bitmap) sample.recycle()
        val highLuminance = count > 0 && luminance / count >= 0.72 && bright.toDouble() / count >= 0.65 && saturation / count < 0.38f
        val average = if (count > 0) android.graphics.Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt()) else dominant
        return normalizeSwatches(vibrant, secondaryRaw, tertiaryRaw).copy(
            artworkPrimaryArgb = if (highLuminance) average else vibrant, artworkSecondaryArgb = if (highLuminance) average else secondaryRaw,
            artworkBackdropArgb = if (highLuminance) average else dominant, brightArtwork = highLuminance, artworkDarkestArgb = darkest,
            darkBottomEdge=bottomCount>0 && bottomLuminance/bottomCount<.08,
            playbackDominantArgb=dominant,
            playbackMeshArgb=listOf(vibrant,palette.darkVibrantSwatch?.rgb ?: secondaryRaw,palette.mutedSwatch?.rgb ?: tertiaryRaw,dominant),
            lyricsPrimaryArgb = if (count > 0 && saturation / count < 0.02f) average else vibrant,
            lyricsSecondaryArgb = if (count > 0 && saturation / count < 0.02f) average else secondaryRaw)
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
        val key = artworkUri?.takeIf { it.isNotBlank() } ?: "seed:$fallbackSeed:${hintPrimaryArgb ?: 0}:${hintSecondaryArgb ?: 0}"
        chameleonCache.get(key)?.let { return it }

        val extracted = withContext(Dispatchers.IO) {
            if (!artworkUri.isNullOrBlank()) {
                runCatching {
                    val image = context.imageLoader.execute(ImageRequest.Builder(context).data(artworkUri)
                        .size(144).allowHardware(false).build()).drawable?.toBitmap()
                    image?.let { bitmap -> extractChameleonSync(bitmap) }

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
