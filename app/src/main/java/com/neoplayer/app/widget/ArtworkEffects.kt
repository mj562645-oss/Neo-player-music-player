package com.neoplayer.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.neoplayer.app.ui.theme.DominantColorExtractor
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min

object ArtworkEffects {
    fun loadBitmapFromUri(context: Context, uriString: String?, targetSize: Int = 256): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            if (uriString.startsWith("http://", ignoreCase = true) ||
                uriString.startsWith("https://", ignoreCase = true)
            ) {
                val bytes = (URL(uriString).openConnection() as HttpURLConnection).run {
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "NeoPlayer/2.0")
                    inputStream.use { it.readBytes() }
                }
                if (bytes.isEmpty()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                val maxDim = max(bounds.outWidth, bounds.outHeight)
                while (maxDim / sample > targetSize * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                return@runCatching BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            while (maxDim / sample > targetSize * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    fun roundedBitmap(source: Bitmap, cornerRadiusPx: Float, targetSize: Int = 144): Bitmap {
        val cropped = centerCropSquare(source)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        if (cropped != source && cropped != scaled) cropped.recycle()

        val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, targetSize, targetSize)
        val rectF = RectF(rect)
        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        if (scaled != source) scaled.recycle()
        return output
    }

    fun circularVinylBitmap(source: Bitmap, targetSize: Int = 180): Bitmap {
        val cropped = centerCropSquare(source)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        if (cropped != source && cropped != scaled) cropped.recycle()

        val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val center = targetSize / 2f
        val radius = center - 2f

        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawCircle(center, center, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled != source) scaled.recycle()

        // Specular rim + subtle vinyl groove rings + spindle hole
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x55FFFFFF
            strokeWidth = 2.5f
        }
        canvas.drawCircle(center, center, radius - 1f, ringPaint)

        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x26000000
            strokeWidth = 1.5f
        }
        canvas.drawCircle(center, center, radius * 0.78f, groovePaint)
        canvas.drawCircle(center, center, radius * 0.56f, groovePaint)

        val labelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x66FFFFFF
            strokeWidth = 2f
        }
        canvas.drawCircle(center, center, radius * 0.23f, labelRimPaint)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xF00D0E14.toInt()
        }
        canvas.drawCircle(center, center, radius * 0.14f, holePaint)
        return output
    }

    private fun centerCropSquare(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w == h) return source
        val size = min(w, h)
        val x = (w - size) / 2
        val y = (h - size) / 2
        return Bitmap.createBitmap(source, x, y, size, size)
    }

    fun frostedBackdropBitmap(
        source: Bitmap,
        width: Int = 360,
        height: Int = 100,
        cornerRadiusPx: Float = 24f,
        blurRadius: Int = 14
    ): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        val blurred = stackBlur(scaled, blurRadius)
        if (scaled != source) scaled.recycle()

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rectF = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(blurred, 0f, 0f, paint)
        blurred.recycle()
        return output
    }

    /**
     * Resolves a guaranteed non-null Album Art Bitmap for MediaSession & Live Notifications:
     * 1. Opens `artworkUri` via ContentResolver (MediaStore album art or cached file URI),
     * 2. Falls back to embedded ID3 picture from `contentUri` via MediaMetadataRetriever,
     * 3. Falls back to a vivid Chameleon studio cover art canvas when the file has no art.
     */
    fun resolveTrackAlbumArtBitmap(
        context: Context,
        artworkUri: String?,
        contentUri: String?,
        seed: String,
        primaryArgb: Int = 0,
        secondaryArgb: Int = 0,
        targetSize: Int = 512
    ): Bitmap {
        loadBitmapFromUri(context, artworkUri, targetSize)?.let { return it }

        if (!contentUri.isNullOrBlank()) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(contentUri))
                val pic = retriever.embeddedPicture
                if (pic != null && pic.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(pic, 0, pic.size)?.let { return it }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        val swatches = DominantColorExtractor.fallbackChameleonSwatches(
            fallbackSeed = seed,
            hintPrimaryArgb = primaryArgb,
            hintSecondaryArgb = secondaryArgb
        )
        val bmp = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val diagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, targetSize.toFloat(), targetSize.toFloat(),
                intArrayOf(swatches.primaryArgb, swatches.deepBackdropArgb, swatches.secondaryArgb),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, targetSize.toFloat(), targetSize.toFloat(), diagPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                targetSize * 0.72f,
                targetSize * 0.28f,
                targetSize * 0.65f,
                swatches.vibrantAccentArgb,
                0x00000000,
                Shader.TileMode.CLAMP
            )
            alpha = 150
        }
        canvas.drawRect(0f, 0f, targetSize.toFloat(), targetSize.toFloat(), glowPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x38FFFFFF
            strokeWidth = targetSize * 0.01f
        }
        canvas.drawCircle(targetSize / 2f, targetSize / 2f, targetSize * 0.30f, ringPaint)
        canvas.drawCircle(targetSize / 2f, targetSize / 2f, targetSize * 0.18f, ringPaint)
        return bmp
    }

    /**
     * Builds a wide, vivid Album-Art background image for the Live Music Notification card:
     * center-crops the song's cover art across the full notification width with only a delicate
     * 3px micro-soften so the album art is clearly recognizable as the background image, paired
     * with a sleek glass legibility gradient for crisp white text and controls.
     */
    fun liveNotificationBackgroundBitmap(
        source: Bitmap,
        width: Int = 720,
        height: Int = 240,
        cornerRadiusPx: Float = 36f
    ): Bitmap {
        val srcRatio = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val dstRatio = width.toFloat() / height.toFloat()
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (source.height * dstRatio).toInt().coerceAtLeast(1)
            val left = (source.width - cropW) / 2
            Rect(left, 0, left + cropW, source.height)
        } else {
            val cropH = (source.width / dstRatio).toInt().coerceAtLeast(1)
            val top = (source.height - cropH) / 2
            Rect(0, top, source.width, top + cropH)
        }

        val croppedScaled = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(croppedScaled).drawBitmap(
            source,
            srcRect,
            Rect(0, 0, width, height),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        val softened = stackBlur(croppedScaled, 1)
        croppedScaled.recycle()

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rectF = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(softened, 0f, 0f, maskPaint)
        softened.recycle()

        // Light translucent glass gradient so the playing song's album art shines vividly
        // across the entire notification card while keeping white text & buttons crisp!
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                intArrayOf(0xAD080A11.toInt(), 0x6E080A11, 0x2B080A11),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, scrimPaint)

        // Crisp silver-glass rim stroke around the notification card
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x52FFFFFF
        }
        canvas.drawRoundRect(
            RectF(1f, 1f, width - 1f, height - 1f),
            cornerRadiusPx,
            cornerRadiusPx,
            rimPaint
        )
        return output
    }

    fun encodeBitmapJpegBytes(bitmap: Bitmap, quality: Int = 86): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun stackBlur(sentBitmap: Bitmap, radius: Int): Bitmap {
        val bitmap = sentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (radius < 1) return bitmap

        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) dv[i] = i / divsum

        var yw = 0
        var yi = 0
        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

        for (y in 0 until h) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            for (i in -radius..radius) {
                val p = pix[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - kotlin.math.abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) vmin[x] = min(x + radius + 1, wm)
                val p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer % div]
                routsum += sirNext[0]
                goutsum += sirNext[1]
                boutsum += sirNext[2]
                rinsum -= sirNext[0]
                ginsum -= sirNext[1]
                binsum -= sirNext[2]
                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                yi = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                val rbs = r1 - kotlin.math.abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) yp += w
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (-0x1000000 and pix[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (x == 0) vmin[y] = min(y + r1, hm) * w
                val p = x + vmin[y]
                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]
                goutsum += sirNext[1]
                boutsum += sirNext[2]
                rinsum -= sirNext[0]
                ginsum -= sirNext[1]
                binsum -= sirNext[2]
                yi += w
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }
}
