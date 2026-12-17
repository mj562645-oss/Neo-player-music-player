package com.neoplayer.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException

/** Send the complete transport command before any database suspension. Persist the requested
 * local projection, not a controller snapshot which may still describe the previous timeline.
 * A resume-queue write failure must never prevent audio starting or crash the command owner.
 */
internal suspend fun startPlayback(
    player: Player,
    items: List<MediaItem>,
    startIndex: Int,
    persist: suspend (List<Long>) -> Unit,
    onPersistenceError: (Exception) -> Unit
) {
    player.setMediaItems(items, startIndex, 0L)
    player.prepare()
    player.play()
    val localIds = items.mapNotNull { it.mediaId.toLongOrNull()?.takeIf { id -> id > 0 } }
    try {
        persist(localIds)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        onPersistenceError(error)
    }
}

/** Main-player-thread ownership. Startup restoration may only fill an untouched empty player.
 * Revision also catches a new queue that was subsequently cleared during the async restore.
 */
internal class PlaybackRestoreGuard {
    var revision: Long = 0L
        private set

    fun onPlayerMutation() { revision++ }

    fun mayRestore(expectedRevision: Long, hasItems: Boolean, playWhenReady: Boolean): Boolean =
        revision == expectedRevision && !hasItems && !playWhenReady
}

/** A retry is an idempotent resume, never a play/pause toggle. Prepare the existing timeline
 * only when failed/idle: replacing media items here would lose queue occurrence and seek position.
 */
internal fun retryPlayback(player: Player): Boolean {
    if (player.currentMediaItem == null) return false
    if (player.playerError != null || player.playbackState == Player.STATE_IDLE) player.prepare()
    player.play()
    return true
}
