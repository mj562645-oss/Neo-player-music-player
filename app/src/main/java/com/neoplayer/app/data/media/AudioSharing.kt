package com.neoplayer.app.data.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.neoplayer.app.data.local.TrackEntity
import java.io.File

data class AudioShareResult(val intent: Intent?, val sharedCount: Int)

object AudioSharing {
    const val MAX_ITEMS = 250
    /** Share existing audio, never metadata JSON, raw file:// URLs, write grants or network URLs. */
    fun build(context: Context, rows: List<TrackEntity>, readable: (Uri) -> Boolean = { uri ->
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }): AudioShareResult {
        val uris = eligibleSongs(rows).distinctBy { it.contentUri }.asSequence().mapNotNull { row ->
            try {
                val original = Uri.parse(row.contentUri)
                if (original.scheme !in setOf("content", "file") || !readable(original)) return@mapNotNull null
                if (original.scheme == "file") FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(original.path ?: return@mapNotNull null))
                else original
            } catch (_: Exception) { null }
        }.take(MAX_ITEMS).toList()
        if (uris.isEmpty()) return AudioShareResult(null, 0)
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "audio/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("Neo audio", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        return AudioShareResult(intent, uris.size)
    }
}
