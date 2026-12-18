package com.neoplayer.app.playback

import com.neoplayer.app.data.local.MeasuredSessionEntity
import org.junit.Assert.*
import org.junit.Test

class PlaybackCheckpointGateTest {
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
