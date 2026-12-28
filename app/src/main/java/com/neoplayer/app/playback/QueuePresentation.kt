package com.neoplayer.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import android.os.Bundle
import com.neoplayer.app.data.local.TrackEntity
import java.util.UUID

internal const val QUEUE_TOKEN = "neo_queue_occurrence"
internal const val QUEUE_MANUAL = "neo_queue_manual"
internal const val QUEUE_PLAYLIST = "neo_queue_playlist_id"
internal const val QUEUE_SOURCE = "neo_queue_source"

data class UpcomingQueueEntry(val token: String, val timelineIndex: Int, val track: TrackEntity, val manual: Boolean)
data class QueuePresentation(val current: UpcomingQueueEntry? = null, val manual: List<UpcomingQueueEntry> = emptyList(),
    val context: List<UpcomingQueueEntry> = emptyList(), val source: String = "Restored queue")

internal fun MediaItem.ownedQueueItem(manual: Boolean, source: String, playlistId: Long? = null): MediaItem {
    val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply {
        remove(QUEUE_PLAYLIST)
        playlistId?.takeIf { it > 0 }?.let { putLong(QUEUE_PLAYLIST, it) }
        putString(QUEUE_TOKEN, UUID.randomUUID().toString()); putBoolean(QUEUE_MANUAL, manual); putString(QUEUE_SOURCE, source)
    }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

/** Traverses the real shuffle order once; repeat never reintroduces already-played occurrences. */
internal fun remainingQueueIndices(player: Player): List<Int> {
    val count = player.mediaItemCount
    val current = player.currentMediaItemIndex
    if (current !in 0 until count) return emptyList()
    val timeline = player.currentTimeline
    if (timeline.isEmpty) return emptyList()
    val order = mutableListOf<Int>()
    var cursor = timeline.getFirstWindowIndex(player.shuffleModeEnabled)
    val seen = mutableSetOf<Int>()
    while (cursor != androidx.media3.common.C.INDEX_UNSET && seen.add(cursor)) {
        order += cursor
        cursor = timeline.getNextWindowIndex(cursor, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
    }
    return order.drop(order.indexOf(current).takeIf { it >= 0 }?.plus(1) ?: order.size)
}

internal fun presentQueue(entries: List<UpcomingQueueEntry>, currentIndex: Int, remaining: List<Int>, source: String): QueuePresentation {
    val byIndex = entries.associateBy { it.timelineIndex }
    val upcoming = remaining.mapNotNull(byIndex::get)
    return QueuePresentation(byIndex[currentIndex], upcoming.filter { it.manual }, upcoming.filterNot { it.manual }, source)
}

/** Keep manual Up Next ahead of source shuffle, without replaying completed occurrences. */
internal fun prioritizedShuffleOrder(order: List<Int>, current: Int, manual: Set<Int>, played: Set<Int>): List<Int> {
    val at = order.indexOf(current)
    if (at < 0) return order
    val history = order.filterIndexed { index, item -> item != current && (item in played || (index < at && item !in manual)) }
    val upcoming = order.filter { it != current && it !in history }
    return history + current + upcoming.filter { it in manual }.sorted() + upcoming.filterNot { it in manual }
}
