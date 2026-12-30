package com.neoplayer.app.playback

import com.neoplayer.app.data.local.MeasuredSessionEntity
import java.util.UUID
import kotlin.math.min

/** Monotonic elapsed playback + unique covered intervals; seeks/pauses never become listening. */
class ListeningTracker {
    private data class Active(
        val token: String, val id: Long, val epoch: Long, val startedAt: Long, val duration: Long,
        var position: Long, var elapsed: Long, var playing: Boolean, var speed: Float,
        val playlistId: Long?, val originKey: String?,
        var listened: Long = 0, val ranges: MutableList<LongRange> = mutableListOf(), val replay: Boolean
    )
    private var active: Active? = null
    private val recent = linkedMapOf<Long, Long>()

    fun sample(id: Long?, duration: Long, position: Long, playing: Boolean, elapsed: Long,
               wallTime: Long, epoch: Long, speed: Float = 1f, discontinuity: Boolean = false, playlistId: Long? = null, originKey: String? = null): List<MeasuredSessionEntity> {
        val output = mutableListOf<MeasuredSessionEntity>()
        var a = active
        if (a != null && (a.id != id || a.epoch != epoch || (originKey != null && a.originKey != originKey))) {
            finish(if (a.epoch != epoch) "RESET" else "MANUAL", wallTime, elapsed)?.let(output::add)
            a = null
        }
        if (a == null) {
            if (id == null || id <= 0 || duration <= 0 || !playing) return output
            a = Active(UUID.randomUUID().toString(), id, epoch, wallTime, duration,
                position.coerceIn(0,duration), elapsed, playing, speed, playlistId, originKey,
                replay = recent[id]?.let { elapsed - it in 0..1_800_000L } == true)
            active = a
        } else {
            val dt = (elapsed - a.elapsed).coerceIn(0, 10_000)
            val pos = position.coerceIn(0,a.duration)
            val delta = pos - a.position
            val rate = a.speed.coerceIn(0.25f,4f)
            // Large jumps without a discontinuity callback are still not credited as listening.
            if (!discontinuity && a.playing && delta > 0 && delta <= (dt * rate + 500).toLong()) {
                val heard = min(dt, (delta / rate).toLong())
                a.listened += heard
                val end = min(pos, a.position + (heard * rate).toLong())
                if (end > a.position) addRange(a.ranges, a.position until end)
            }
            a.position = pos; a.elapsed = elapsed; a.playing = playing; a.speed = speed
        }
        output += checkpoint(a, wallTime, false, "")
        return output
    }

    fun finish(reason: String, wallTime: Long, elapsed: Long): MeasuredSessionEntity? {
        val a = active ?: return null
        active = null
        val row = checkpoint(a,wallTime,true,reason)
        if (row.qualified) {
            recent[a.id] = elapsed
            while (recent.size > 100) recent.remove(recent.keys.first())
        }
        return row
    }

    private fun checkpoint(a: Active, now: Long, finished: Boolean, reason: String): MeasuredSessionEntity {
        val covered = a.ranges.sumOf { it.last - it.first + 1 }.coerceAtMost(a.duration)
        val qualified = com.neoplayer.app.data.local.qualifiesReplayPlay(a.listened, a.duration)
        val completed = covered.toDouble() / a.duration >= 0.9
        val skipped = finished && reason == "MANUAL" && a.listened >= 1_000 && !completed && covered.toDouble()/a.duration < 0.8
        return MeasuredSessionEntity(a.token,a.id,a.epoch,a.startedAt,now,a.listened,covered,
            qualified,completed,skipped,a.replay && qualified,finished,reason, playlistId = a.playlistId)
    }

    private fun addRange(ranges: MutableList<LongRange>, incoming: LongRange) {
        var start = incoming.first; var end = incoming.last
        val iterator = ranges.iterator()
        while (iterator.hasNext()) {
            val row = iterator.next()
            if (row.last + 1 >= start && row.first <= end + 1) {
                start = minOf(start,row.first); end = maxOf(end,row.last); iterator.remove()
            }
        }
        ranges += start..end
    }
}
