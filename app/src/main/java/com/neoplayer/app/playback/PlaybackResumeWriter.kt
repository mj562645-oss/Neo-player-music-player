package com.neoplayer.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal data class PlaybackResumeSnapshot(val trackId: Long, val index: Int, val positionMs: Long)

/** Application-owned serialized writer: service cancellation must not cancel the last checkpoint. */
internal class PlaybackResumeWriter(
    scope: CoroutineScope,
    private val save: suspend (PlaybackResumeSnapshot) -> Unit,
    private val onError: (Exception) -> Unit
) {
    private val pending = Channel<PlaybackResumeSnapshot>(Channel.CONFLATED)
    init {
        scope.launch {
            for (snapshot in pending) {
                try { save(snapshot) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { onError(error) }
            }
        }
    }
    fun offer(snapshot: PlaybackResumeSnapshot) {
        if (snapshot.trackId > 0 && snapshot.index >= 0) pending.trySend(snapshot.copy(positionMs = snapshot.positionMs.coerceAtLeast(0)))
    }
}

/** Prefer the saved occurrence, then its track identity; don't apply old position to a new song. */
internal fun restoredPlaybackAnchor(ids: List<Long>, savedId: Long, savedIndex: Int, positionMs: Long): Pair<Int, Long> {
    if (ids.isEmpty()) return 0 to 0L
    val index = if (savedId > 0) {
        if (ids.getOrNull(savedIndex) == savedId) savedIndex else ids.indexOf(savedId)
    } else savedIndex.takeIf { it in ids.indices } ?: -1
    return if (index >= 0) index to positionMs.coerceAtLeast(0L) else 0 to 0L
}
