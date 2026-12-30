package com.neoplayer.app.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/** Player application-thread only. Handles duplicate occurrences and controllers with masked URIs. */
fun Player.removeDeletedTrackFromQueue(deletedUri: Uri, deletedMediaId: String?) {
    fun matches(item: MediaItem) = item.localConfiguration?.uri == deletedUri ||
        item.requestMetadata.mediaUri == deletedUri || (!deletedMediaId.isNullOrBlank() && item.mediaId == deletedMediaId)
    val deletedIndices = (0 until mediaItemCount).filter { matches(getMediaItemAt(it)) }.toSet()
    if (deletedIndices.isEmpty()) return
    val wasPlaying = isPlaying
    val removingCurrent = currentMediaItemIndex in deletedIndices
    if (deletedIndices.size == mediaItemCount) { stop(); clearMediaItems(); return }
    if (removingCurrent) {
        val next = nextMediaItemIndex
        val target = next.takeIf { it >= 0 && it !in deletedIndices }
            ?: (currentMediaItemIndex + 1 until mediaItemCount).firstOrNull { it !in deletedIndices }
            ?: (0 until mediaItemCount).first { it !in deletedIndices }
        if (wasPlaying && target == next && hasNextMediaItem()) seekToNextMediaItem()
        else {
            // Indexed seek does not invoke Neo's deliberate Previous/Next-autoplay controller policy.
            if (target < currentMediaItemIndex) pause()
            seekTo(target, 0L)
        }
    }
    for (index in mediaItemCount - 1 downTo 0) if (matches(getMediaItemAt(index))) removeMediaItem(index)
    if (removingCurrent && mediaItemCount > 0) {
        if (wasPlaying) { prepare(); play() } else pause()
    }
}
