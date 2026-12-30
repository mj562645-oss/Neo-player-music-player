package com.neoplayer.app.ui.stats

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.text.NumberFormat

/** Render the final 9:16 recap itself, never a screenshot of controls, status bars or other content. */
internal suspend fun renderReplayPoster(context: Context, report: ReplayReport): Bitmap = withContext(Dispatchers.IO) {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val copies = mutableListOf<Bitmap>()
    try {
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val coral = Color.rgb(250, 45, 72)
        paint.shader = LinearGradient(0f, 0f, 1080f, 1920f, intArrayOf(Color.rgb(69, 28, 61), Color.rgb(10, 10, 12)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, 1920f, paint); paint.shader = null
        fun line(text: String, x: Float, y: Float, size: Float, width: Float = 920f, color: Int = Color.WHITE, bold: Boolean = false) {
            paint.color = color; paint.textSize = size; paint.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText(TextUtils.ellipsize(text, android.text.TextPaint(paint), width, TextUtils.TruncateAt.END).toString(), x, y, paint)
        }
        val artwork = (report.albums.map { it.artwork } + report.songs.map { it.artwork }).filterNotNull().distinct().take(4)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(80f, 120f, 1000f, 550f), 36f, 36f, Path.Direction.CW) })
        repeat(4) { index ->
            val area = RectF(80f + index * 230f, 120f, 310f + index * 230f, 550f)
            paint.color = if (index % 2 == 0) coral else Color.rgb(71, 41, 84)
            canvas.drawRect(area, paint)
            val uri = artwork.getOrNull(index % artwork.size.coerceAtLeast(1))
            if (uri != null) {
                val result = runCatching { context.imageLoader.execute(ImageRequest.Builder(context).data(uri).size(500).allowHardware(false).build()) }.getOrNull()
                if (result is SuccessResult) result.drawable.toBitmap(500, 500).copy(Bitmap.Config.ARGB_8888, false)?.let {
                    copies += it; canvas.drawBitmap(it, null, area, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                }
            }
        }
        canvas.restore()
        line("NEO REPLAY / ${report.period.label.uppercase()}", 80f, 650f, 30f, color = coral, bold = true)
        line(if (report.period.range == ReplayRange.ALL_TIME) "ALL TIME" else "${report.period.year}", 70f, 890f, if (report.period.range == ReplayRange.ALL_TIME) 150f else 236f, bold = true)
        line("YOUR YEAR IN MUSIC", 80f, 970f, 28f, color = Color.LTGRAY)
        val fields = listOf("TOTAL MINUTES" to NumberFormat.getIntegerInstance().format(report.minutes),
            "TOP ARTIST" to (report.artists.firstOrNull()?.title ?: "—"), "TOP SONG" to (report.songs.firstOrNull()?.title ?: "—"), "TOP ALBUM" to (report.albums.firstOrNull()?.title ?: "—"))
        fields.forEachIndexed { index, (label, value) ->
            val x = if (index % 2 == 0) 80f else 565f
            val y = if (index < 2) 1120f else 1460f
            line(label, x, y, 25f, 435f, coral, true)
            // Bounded three-line metadata grid: no album/title can overlap the next cell/footer.
            paint.textSize = 48f; paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            var remaining = value.replace('\n', ' ')
            repeat(3) { row ->
                if (remaining.isNotEmpty()) {
                    val length = paint.breakText(remaining, true, 435f, null).coerceAtLeast(1)
                    val chunk = if (row == 2) remaining else remaining.take(length)
                    line(chunk, x, y + 78f + row * 58f, 48f, 435f, bold = true)
                    remaining = if (row == 2) "" else remaining.drop(length).trimStart()
                }
            }
        }
        line("NEO PLAYER", 80f, 1795f, 36f, color = coral, bold = true)
        line("My music. My Replay. · Made with Neo Player", 80f, 1850f, 25f, color = Color.LTGRAY)
        bitmap
    } catch (error: Throwable) { bitmap.recycle(); throw error }
    finally { copies.forEach { it.recycle() } }
}

internal suspend fun exportReplayPoster(context: Context, report: ReplayReport): Uri = withContext(Dispatchers.IO) {
    val bitmap = renderReplayPoster(context, report)
    try {
        val directory = File(context.cacheDir, "replay-posters").apply { mkdirs() }
        directory.listFiles()?.filter { it.name.startsWith("neo-replay-") && it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
        val file = File(directory, "neo-replay-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } finally { bitmap.recycle() }
}
