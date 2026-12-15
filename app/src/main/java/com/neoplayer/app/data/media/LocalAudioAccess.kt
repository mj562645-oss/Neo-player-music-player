package com.neoplayer.app.data.media

import android.content.Context
import android.net.Uri
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Never uses an absolute path as a substitute for a revoked content-URI grant. */
object LocalAudioAccess {
    suspend fun availability(context: Context, value: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(value)
        if (uri.scheme == "https" || uri.scheme == "http") return@withContext LibraryAvailability.AVAILABLE
        if (uri.scheme !in setOf("content", "file", "android.resource")) return@withContext LibraryAvailability.UNREADABLE
        try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { LibraryAvailability.AVAILABLE }
                ?: LibraryAvailability.UNREADABLE
        } catch (_: SecurityException) { LibraryAvailability.PERMISSION }
        catch (_: FileNotFoundException) { LibraryAvailability.MISSING }
        catch (_: java.io.IOException) { LibraryAvailability.UNREADABLE }
    }
}
