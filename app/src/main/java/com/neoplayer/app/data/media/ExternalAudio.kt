package com.neoplayer.app.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

internal data class ExternalAudioRequest(val uri: Uri, val mimeType: String?, val persistRead: Boolean)
internal data class ExternalAudioStatus(val loading: Boolean = false, val error: String? = null)

/** Exported-activity boundary: no network, intent://, arbitrary app-private files or own providers. */
internal fun externalAudioRequest(context: Context, intent: Intent): ExternalAudioRequest? {
    if (intent.action != Intent.ACTION_VIEW) return null
    val uri = intent.data ?: throw IllegalArgumentException("Missing audio file")
    require(uri.scheme in setOf("content", "file")) { "Only local audio files are supported" }
    val type = intent.type?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    require(type == null || type == "application/octet-stream" || isExternalAudioMime(type)) { "Not an audio file" }
    if (uri.scheme == "content") {
        require(!uri.authority.isNullOrBlank())
        // Never let an untrusted explicit intent turn Neo's own private FileProvider into a reader.
        require(uri.authority?.substringAfterLast('@') != "${context.packageName}.fileprovider")
    } else {
        require(uri.authority.isNullOrEmpty())
        val path = File(requireNotNull(uri.path)).canonicalPath
        val external = Environment.getExternalStorageDirectory().canonicalPath
        require(path.startsWith("$external/") || path.startsWith("/storage/")) { "Not a shared-storage audio file" }
        val privateRoots = listOf(context.filesDir, context.cacheDir, context.noBackupFilesDir, context.dataDir)
        require(privateRoots.none { path == it.canonicalPath || path.startsWith(it.canonicalPath + "/") })
    }
    return ExternalAudioRequest(uri, type,
        intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0 && intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
}

internal fun isExternalAudioMime(value: String): Boolean = value.startsWith("audio/") ||
    value in setOf("application/ogg", "application/x-flac", "application/itunes")

/** Last delivered URI wins; survives Activity rotation through its owning ViewModel. */
internal class ExternalAudioCoordinator(private val scope: CoroutineScope,
    private val resolve: suspend (ExternalAudioRequest) -> TrackEntity, private val play: (TrackEntity) -> Unit) {
    private var revision = 0L
    private var lastDeliveryId: String? = null
    private var job: Job? = null
    private val mutableStatus = MutableStateFlow(ExternalAudioStatus())
    val status = mutableStatus.asStateFlow()
    fun reject() { revision++; job?.cancel(); mutableStatus.value = ExternalAudioStatus(error = "Cannot open this file. Choose an accessible local audio file.") }
    fun clearError() { mutableStatus.value = mutableStatus.value.copy(error = null) }
    fun open(request: ExternalAudioRequest, deliveryId: String? = null) {
        if (deliveryId != null && deliveryId == lastDeliveryId) return
        lastDeliveryId = deliveryId
        val version = ++revision
        job?.cancel()
        mutableStatus.value = ExternalAudioStatus(loading = true)
        job = scope.launch {
            try {
                val track = resolve(request)
                if (version == revision) { play(track); mutableStatus.value = ExternalAudioStatus() }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { if (version == revision) mutableStatus.value = ExternalAudioStatus(error = "Unable to open this audio file. Access may have expired or the format may be unsupported. Reopen it from your file manager.") }
        }
    }
}
