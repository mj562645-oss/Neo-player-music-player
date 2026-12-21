package com.neoplayer.app.playback

import android.os.Bundle
import androidx.media3.common.PlaybackException

private const val FAILURE_CODE = "neo.playback.failure.code"
private const val FAILURE_ITEM = "neo.playback.failure.item"
private const val FAILURE_DETAIL = "neo.playback.failure.detail"

/** Capture before MediaSession serializes the error: message-less assertions otherwise become
 * only ERROR_CODE_FAILED_RUNTIME_CHECK at the controller, with the renderer stack lost.
 * Keep this bounded and omit media URLs/paths. Nothing is uploaded or written to disk.
 */
internal fun playbackFailureDetail(error: PlaybackException): String {
    var root: Throwable = error
    val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    while (visited.add(root) && root.cause != null && root.cause !in visited) root = root.cause!!
    val type = root.javaClass.simpleName.ifBlank { root.javaClass.name }
    val message = root.message?.replace(Regex("(?:https?|content|file)://\\S+"), "<uri>")
        ?.replace(Regex("(?<![A-Za-z0-9])/(?:[^\\s/]+/)*[^\\s]*"), "<path>")
        ?.take(200)?.takeIf { it.isNotBlank() }
    val frames = root.stackTrace.filterNot {
        it.className == "androidx.media3.common.util.Assertions" ||
            it.className.startsWith("java.lang.reflect.") || it.className.startsWith("kotlin.jvm.internal.")
    }.take(2).joinToString(" ← ") {
        "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
    }
    return listOfNotNull(type, "API ${android.os.Build.VERSION.SDK_INT}", message, frames.takeIf { it.isNotBlank() }).joinToString(" · ").take(700)
}

internal fun playbackFailureExtras(existing: Bundle, error: PlaybackException?, mediaId: String?): Bundle =
    Bundle(existing).apply {
        remove(FAILURE_CODE); remove(FAILURE_ITEM); remove(FAILURE_DETAIL)
        if (error != null) {
            putInt(FAILURE_CODE, error.errorCode)
            putString(FAILURE_ITEM, mediaId)
            putString(FAILURE_DETAIL, playbackFailureDetail(error))
        }
    }

internal fun playbackFailureMessage(error: PlaybackException, extras: Bundle, mediaId: String?): String {
    val serviceDetail = extras.getString(FAILURE_DETAIL)?.takeIf {
        extras.getInt(FAILURE_CODE, -1) == error.errorCode && extras.getString(FAILURE_ITEM) == mediaId
    }
    val detail = serviceDetail ?: error.cause?.let { playbackFailureDetail(error) }
    return "Playback failed: ${error.errorCodeName}" + (detail?.let { "\n$it" } ?: "")
}
