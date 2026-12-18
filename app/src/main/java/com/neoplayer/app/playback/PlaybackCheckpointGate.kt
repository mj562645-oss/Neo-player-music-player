package com.neoplayer.app.playback

/** Keep sampling every second, but avoid rewriting durable resume preferences every tick. */
class PlaybackCheckpointGate(private val intervalMs: Long = 5_000) {
    private var last: Long? = null
    fun shouldPersist(elapsedMs: Long): Boolean {
        val previous = last
        if(previous == null || elapsedMs < previous || elapsedMs - previous >= intervalMs) {
            last = elapsedMs
            return true
        }
        return false
    }
}

/** Cumulative snapshots make five-second batching lossless while the owner remains alive.
 * Qualifications/completions/final outcomes are flushed immediately, as are pause/seek boundaries.
 */
class MeasuredCheckpointGate {
    private var previous: com.neoplayer.app.data.local.MeasuredSessionEntity? = null
    fun shouldPersist(row: com.neoplayer.app.data.local.MeasuredSessionEntity, force: Boolean = false): Boolean {
        val old=previous
        val save=force || old==null || old.token!=row.token || old.epoch!=row.epoch || row.finished ||
            old.qualified!=row.qualified || old.completed!=row.completed || row.listenedMs-old.listenedMs>=5_000
        if(save) previous=row
        return save
    }
}
