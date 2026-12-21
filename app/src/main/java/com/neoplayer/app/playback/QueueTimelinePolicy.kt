package com.neoplayer.app.playback

/** Queue UI is Room's local-only projection; Media3 includes streams and duplicate occurrences.
 * Refuse stale projections rather than silently targeting a different occurrence.
 */
internal fun localQueueTimelineIndices(timeline: List<Long?>, visibleLocalIds: List<Long>): List<Int>? {
    val indexes=timeline.indices.filter { (timeline[it] ?: 0)>0 }
    return indexes.takeIf { it.map { index -> timeline[index] } == visibleLocalIds }
}

/** Move only upcoming occurrences. Keeping original occurrence tokens avoids duplicate-ID ambiguity. */
internal fun upcomingMovePlan(count: Int, currentIndex: Int, order: List<Int>): List<Pair<Int,Int>> {
    val start=(currentIndex+1).coerceIn(0,count)
    require(order.sorted()==(start until count).toList())
    val live=(0 until count).toMutableList()
    return order.mapIndexedNotNull { offset,token ->
        val to=start+offset;val from=live.indexOf(token)
        if(from==to) null else { live.add(to,live.removeAt(from));from to to }
    }
}

/** All fields must be rechecked on the player thread after the final asynchronous read. */
internal fun mayAppendRadio(
    expectedSession: String, generatedSession: String?, activeSession: String?, itemSession: String?,
    unchangedQueue: Boolean, playing: Boolean, repeatOne: Boolean, endOfTrackSleep: Boolean
): Boolean = expectedSession==generatedSession && expectedSession==activeSession && expectedSession==itemSession &&
    unchangedQueue && playing && !repeatOne && !endOfTrackSleep

/** Only restore ownership when the durable local queue is an exact generated prefix.
 * A different/stale, reordered, edited or oversized rolling-window queue resumes as normal music.
 */
internal fun radioForRestoredQueue(sessionId: String?, generatedIds: List<Long>, savedIds: List<Long>): String? =
    sessionId?.takeIf { savedIds.isNotEmpty() && generatedIds.take(savedIds.size)==savedIds }


internal fun needsControllerConnection(connected: Boolean, connectionPending: Boolean): Boolean = !connected && !connectionPending

internal fun samePlaybackIdentity(expected: androidx.media3.common.MediaItem?, actual: androidx.media3.common.MediaItem?,
    requestVersion: Long = 0, latestVersion: Long = 0): Boolean =
    requestVersion==latestVersion && expected?.mediaId==actual?.mediaId && expected?.localConfiguration?.uri==actual?.localConfiguration?.uri
