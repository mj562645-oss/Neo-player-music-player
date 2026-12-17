package com.neoplayer.app.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import android.os.Bundle
import com.neoplayer.app.data.local.TrackEntity
import java.util.UUID

internal const val QUEUE_TOKEN = "neo_queue_occurrence"
internal const val QUEUE_MANUAL = "neo_queue_manual"
internal const val QUEUE_SOURCE = "neo_queue_source"

data class UpcomingQueueEntry(val token: String, val timelineIndex: Int, val track: TrackEntity, val manual: Boolean)
data class QueuePresentation(val current: UpcomingQueueEntry? = null, val manual: List<UpcomingQueueEntry> = emptyList(),
    val context: List<UpcomingQueueEntry> = emptyList(), val source: String = "Restored queue")

internal fun MediaItem.ownedQueueItem(manual: Boolean, source: String): MediaItem {
    val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply {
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
