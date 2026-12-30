package com.neoplayer.app.playback

import com.neoplayer.app.data.local.MeasuredSessionEntity
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.ExperimentalCoroutinesApi

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackCheckpointGateTest {
    @Test fun `restoration follows track identity when preceding songs disappear`() {
        assertEquals(0 to 42000L, restoredPlaybackAnchor(listOf(20L, 30L), 20L, 1, 42000))
        assertEquals(2 to 500L, restoredPlaybackAnchor(listOf(10L, 20L, 10L), 10L, 2, 500))
    }
    @Test fun `missing saved song never seeks into unrelated track`() {
        assertEquals(0 to 0L, restoredPlaybackAnchor(listOf(20L), 10L, 0, 42000))
        assertEquals(0 to 0L, restoredPlaybackAnchor(emptyList(), 10L, 0, 42000))
    }
    @Test fun `resume writer ignores transient and empty checkpoints and survives a write failure`() = runTest {
        val saved = mutableListOf<PlaybackResumeSnapshot>(); var failures = 0
        val writer = PlaybackResumeWriter(backgroundScope, { if (it.trackId == 1L) error("storage") else saved += it }, { failures++ })
        writer.offer(PlaybackResumeSnapshot(-1, -1, 0)); runCurrent()
        writer.offer(PlaybackResumeSnapshot(1, 0, 5)); runCurrent()
        writer.offer(PlaybackResumeSnapshot(2, 1, 6)); runCurrent()
        assertEquals(1, failures); assertEquals(listOf(2L), saved.map { it.trackId })
    }
    @Test fun `rapid checkpoint updates retain final position in application owned writer`() = runTest {
        val saved = mutableListOf<PlaybackResumeSnapshot>()
        val writer = PlaybackResumeWriter(backgroundScope, { saved += it }, { throw it })
        writer.offer(PlaybackResumeSnapshot(1, 0, 100))
        writer.offer(PlaybackResumeSnapshot(1, 0, 9000))
        runCurrent()
        assertEquals(9000L, saved.last().positionMs)
    }
    private fun row(ms: Long, qualified: Boolean=false, finished: Boolean=false)=
        MeasuredSessionEntity("a",1,0,0,ms,ms,ms,qualified,false,false,false,finished,"")
    @Test fun `resume preferences write every five seconds not every sampling tick`() {
        val gate=PlaybackCheckpointGate()
        assertEquals(listOf(0L,5000L,10000L),(0L..10000L step 1000).filter { gate.shouldPersist(it) })
    }
    @Test fun `monotonic restart does not suppress resume persistence`() {
        val gate=PlaybackCheckpointGate();assertTrue(gate.shouldPersist(100000));assertTrue(gate.shouldPersist(10))
    }
    @Test fun `measured batching preserves cumulative time and flushes qualification completion final`() {
        val gate=MeasuredCheckpointGate();assertTrue(gate.shouldPersist(row(0)))
        for(i in 1..4) assertFalse(gate.shouldPersist(row(i*1000L)))
        assertTrue(gate.shouldPersist(row(5000)));assertTrue(gate.shouldPersist(row(6000,true)))
        assertTrue(gate.shouldPersist(row(6500,true).copy(completed=true)))
        assertTrue(gate.shouldPersist(row(6600,true,true).copy(completed=true)))
    }
    @Test fun `pause seek epoch and token boundaries flush without waiting for interval`() {
        val gate=MeasuredCheckpointGate();gate.shouldPersist(row(0))
        assertTrue(gate.shouldPersist(row(1000),force=true))
        assertTrue(gate.shouldPersist(row(1000).copy(token="b")))
        assertTrue(gate.shouldPersist(row(1000).copy(token="b",epoch=1)))
    }
}
