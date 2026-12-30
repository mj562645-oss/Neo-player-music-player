package com.neoplayer.app.playback

import org.junit.Assert.*
import org.junit.Test

class ListeningTrackerTest {
    private fun tick(t: ListeningTracker, pos: Long, elapsed: Long = pos, playing: Boolean = true, epoch: Long = 0, id: Long = 1) =
        t.sample(id,100_000,pos,playing,elapsed,1_000_000+elapsed,epoch).lastOrNull()
    @Test fun `selection while paused does not create a play`() {
        assertNull(tick(ListeningTracker(),0,playing=false))
    }
    @Test fun `actual time qualifies only at threshold`() {
        val t=ListeningTracker(); tick(t,0)
        for(i in 1..29) assertFalse(tick(t,i*1000L)!!.qualified)
        val row=tick(t,30_000)!!; assertTrue(row.qualified); assertEquals(30_000L,row.listenedMs)
    }
    @Test fun `pause time does not become listening`() {
        val t=ListeningTracker(); tick(t,0);tick(t,1000,playing=false)
        tick(t,1000,elapsed=61_000,playing=true)
        assertEquals(2_000L,tick(t,2000,elapsed=62_000)!!.listenedMs)
    }
    @Test fun `seek jump is not completion`() {
        val t=ListeningTracker();tick(t,0);tick(t,1000)
        t.sample(1,100_000,99_000,true,1000,1001000,0,discontinuity=true)
        val row=tick(t,100_000,elapsed=2000)!!
        assertEquals(2000L,row.listenedMs);assertFalse(row.completed)
    }
    @Test fun `unannounced position jump is rejected`() {
        val t=ListeningTracker();tick(t,0)
        assertEquals(0L,tick(t,99_000,elapsed=1000)!!.listenedMs)
    }
    @Test fun `repeat listening does not double count coverage`() {
        val t=ListeningTracker();tick(t,0)
        for(i in 1..50) tick(t,i*1000L)
        t.sample(1,100_000,0,true,50_000,1050000,0,discontinuity=true)
        for(i in 1..50) tick(t,i*1000L,elapsed=50_000+i*1000L)
        val row=t.finish("MANUAL",1100000,100000)!!
        assertEquals(100_000L,row.listenedMs);assertEquals(50_000L,row.coveredMs);assertFalse(row.completed)
    }
    @Test fun `completion requires actual covered ninety percent`() {
        val t=ListeningTracker();tick(t,0)
        for(i in 1..90) tick(t,i*1000L)
        assertTrue(t.finish("AUTO",1090000,90000)!!.completed)
    }
    @Test fun `manual early transition creates skip but auto error remove do not`() {
        for(reason in listOf("MANUAL","AUTO","ERROR","REMOVED","SERVICE_STOP")) {
            val t=ListeningTracker();tick(t,0);tick(t,5000)
            assertEquals(reason=="MANUAL",t.finish(reason,1005000,5000)!!.skipped)
        }
    }
    @Test fun `repeat same id creates separate replay session`() {
        val t=ListeningTracker();tick(t,0)
        for(i in 1..30) tick(t,i*1000L)
        val old=t.finish("AUTO",1030000,30000)!!
        tick(t,0,elapsed=30000)
        var row=tick(t,1000,elapsed=31000)!!
        for(i in 2..30) row=tick(t,i*1000L,elapsed=30000+i*1000L)!!
        assertNotEquals(old.token,row.token);assertTrue(row.replay)
    }
    @Test fun `reset changes session epoch without restoring old history`() {
        val t=ListeningTracker();tick(t,0);tick(t,5000)
        val rows=t.sample(1,100_000,6000,true,6000,1006000,1)
        assertEquals("RESET",rows.first().endReason);assertEquals(1L,rows.last().epoch);assertEquals(0L,rows.last().listenedMs)
    }
    @Test fun `speed uses elapsed time and media coverage separately`() {
        val t=ListeningTracker();t.sample(1,100_000,0,true,0,1000000,0,speed=2f)
        val row=t.sample(1,100_000,2000,true,1000,1001000,0,speed=2f).last()
        assertEquals(1000L,row.listenedMs);assertEquals(2000L,row.coveredMs)
    }
    @Test fun `transient streams and unknown duration do not train local recommendations`() {
        val t=ListeningTracker();assertTrue(t.sample(-1,100000,0,true,0,0,0).isEmpty())
        assertTrue(t.sample(1,0,0,true,0,0,0).isEmpty())
    }
}
