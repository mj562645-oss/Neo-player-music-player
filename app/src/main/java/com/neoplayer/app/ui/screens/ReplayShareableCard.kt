package com.neoplayer.app.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/** Capture only card content at 1080px width, never controls/system bars or the entire window. */
@Composable
internal fun ReplayShareableCard(label: String, enabled: Boolean, onSharing: (Boolean) -> Unit,
    content: @Composable (Modifier) -> Unit) {
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val currentSharing by rememberUpdatedState(onSharing)
    Column {
        content(Modifier.drawWithContent {
            val factor = 1080f / size.width.coerceAtLeast(1f)
            layer.record(size = IntSize(1080, (size.height * factor).roundToInt().coerceIn(1, 3840))) {
                scale(factor, factor, pivot = Offset.Zero) { this@drawWithContent.drawContent() }
            }
            drawContent()
            if (!ready) ready = true
        })
        TextButton(enabled = enabled && ready && !busy, onClick = share@{
            if (busy) return@share
            busy = true; error = false; currentSharing(true)
            scope.launch {
                try {
                    val bitmap = layer.toImageBitmap().asAndroidBitmap()
                    val uri = withContext(Dispatchers.IO) {
                        val folder = File(context.cacheDir, "replay-posters").apply { mkdirs() }
                        folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
                        val file = File(folder, "neo-replay-${UUID.randomUUID()}.png")
                        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    }
                    val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    intent.clipData = ClipData.newUri(context.contentResolver, label, uri)
                    context.startActivity(Intent.createChooser(intent, label))
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { error = true }
                finally { busy = false; currentSharing(false) }
            }
        }) { Text(if (busy) "Creating image…" else label) }
        if (error) Text("Couldn't share. Please try again.", color = MaterialTheme.colorScheme.error)
    }
}
