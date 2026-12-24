package com.neoplayer.app.ui.stats

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.text.TextUtils
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Fresh 1080×1920 artwork-only export, never a screenshot of controls or other app/user content. */
internal suspend fun exportReplayPoster(context: Context, report: ReplayReport): Uri = withContext(Dispatchers.IO) {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    var cover: Bitmap? = null
    try {
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 1080f, 1920f, intArrayOf(Color.rgb(58, 24, 47), Color.rgb(10, 10, 12)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, 1920f, paint); paint.shader = null
        fun line(text: String, y: Float, size: Float, color: Int = Color.WHITE, bold: Boolean = false, width: Float = 920f) {
            paint.color = color; paint.textSize = size; paint.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            val shown = TextUtils.ellipsize(text, android.text.TextPaint(paint), width, TextUtils.TruncateAt.END).toString()
            canvas.drawText(shown, 80f, y, paint)
        }
        val coral = Color.rgb(250, 45, 72)
        line("NEO PLAYER  /  REPLAY", 110f, 28f, coral, true)
        line(report.period.label, 245f, 86f, bold = true)
        line("${report.minutes}", 425f, 144f, coral, true)
        line("MINUTES LISTENED", 485f, 30f)
        val topArtist = report.artists.firstOrNull()
        val artwork = topArtist?.artwork ?: report.albums.firstOrNull()?.artwork
        if (artwork != null) {
            val result = runCatching { context.imageLoader.execute(ImageRequest.Builder(context).data(artwork).size(500).allowHardware(false).build()) }.getOrNull()
            if (result is SuccessResult) cover = result.drawable.toBitmap(500, 500).copy(Bitmap.Config.ARGB_8888, false)
        }
        cover?.let {
            val area = RectF(80f, 550f, 500f, 970f)
            canvas.save(); canvas.clipPath(Path().apply { addRoundRect(area, 32f, 32f, Path.Direction.CW) })
            canvas.drawBitmap(it, null, area, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)); canvas.restore()
        }
        line("TOP ARTIST", 1040f, 26f, coral, true)
        line(topArtist?.title ?: "Your music", 1110f, 54f, bold = true)
        line("YOUR TOP SONGS", 1195f, 26f, coral, true)
        report.songs.take(5).forEachIndexed { index, song -> line("${index + 1}   ${song.title}", 1255f + index * 68f, 36f, bold = true) }
        line("TOP ALBUM", 1630f, 26f, coral, true)
        line(report.albums.firstOrNull()?.title ?: "—", 1690f, 44f, bold = true)
        line("${report.artists.size} artists • ${report.songs.size} songs • ${report.plays} plays", 1780f, 28f)
        line("Made with Neo Player · My music. My Replay.", 1850f, 24f, Color.LTGRAY)
        val directory = File(context.cacheDir, "replay-posters").apply { mkdirs() }
        directory.listFiles()?.filter { it.name.startsWith("neo-replay-") && it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
        val file = File(directory, "neo-replay-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } finally { bitmap.recycle(); cover?.recycle() }
}
