package com.neoplayer.app.playback

import android.app.Application
import com.neoplayer.app.data.local.TrackEntity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class QueueTimelinePolicyTest {
    @Test fun `mixed queue maps local row indices to real timeline indices`() {
        assertEquals(listOf(1,3,4),localQueueTimelineIndices(listOf(-1,7,-2,9,7),listOf(7,9,7)))
    }
    @Test fun `duplicate occurrences remain distinct and ordered`() {
        val projection=localQueueTimelineIndices(listOf(7,-1,7,7),listOf(7,7,7))!!
        assertEquals(2,projection[1]);assertEquals(3,projection[2])
    }
    @Test fun `stale reordered or missing Room projection cannot target other songs`() {
        assertNull(localQueueTimelineIndices(listOf(-1,7,9),listOf(9,7)))
        assertNull(localQueueTimelineIndices(listOf(-1,7),listOf(7,9)))
        assertNull(localQueueTimelineIndices(listOf(7,7),listOf(7)))
    }
    @Test fun `stream only and invalid ids have no persisted local projection`() {
        assertTrue(localQueueTimelineIndices(listOf(null,-1,0,-2),emptyList())!!.isEmpty())
    }
    @Test fun `upcoming shuffle moves preserve current stream head and every occurrence`() {
        val items=mutableListOf("past","current-stream","local-A","next-stream","local-A")
        val plan=upcomingMovePlan(5,1,listOf(4,2,3))
        plan.forEach { (from,to) -> items.add(to,items.removeAt(from)) }
        assertEquals(listOf("past","current-stream","local-A","local-A","next-stream"),items)
        assertTrue(plan.all { it.first>1 && it.second>1 })
    }
    @Test fun `shuffle rejects missing duplicate and head tokens`() {
        for(order in listOf(listOf(2,2,3),listOf(0,2,3),emptyList())) {
            try { upcomingMovePlan(5,1,order);fail("invalid plan accepted") } catch(_: IllegalArgumentException) { }
        }
    }
    @Test fun `empty and single current queue need no moves`() {
        assertTrue(upcomingMovePlan(0,-1,emptyList()).isEmpty())
        assertTrue(upcomingMovePlan(1,0,emptyList()).isEmpty())
    }
    @Test fun `radio items carry ownership ordinary items do not`() {
        val track=TrackEntity(id=7,title="Song",artist="Artist",album="Album",contentUri="content://fixture/7")
        assertEquals("session",track.toMediaItem("session").radioSessionId)
        assertNull(track.toMediaItem().radioSessionId)
    }
    private fun allowed(expected: String="a", generated: String?="a",active: String?="a",item: String?="a",unchanged: Boolean=true,playing: Boolean=true,repeatOne: Boolean=false,sleep: Boolean=false)=
        mayAppendRadio(expected,generated,active,item,unchanged,playing,repeatOne,sleep)
    @Test fun `radio extension accepts only its installed queue and session`() {
        assertTrue(allowed());assertFalse(allowed(item=null));assertFalse(allowed(item="old"))
        assertFalse(allowed(active="replacement"));assertFalse(allowed(generated="stale"))
    }
    @Test fun `late pause sleep repeat and queue mutation revoke radio extension`() {
        assertFalse(allowed(unchanged=false));assertFalse(allowed(playing=false))
        assertFalse(allowed(repeatOne=true));assertFalse(allowed(sleep=true))
    }
    @Test fun `only exact generated queue prefix restores radio ownership`() {
        assertEquals("a",radioForRestoredQueue("a",listOf(7,9,11),listOf(7,9)))
        assertNull(radioForRestoredQueue("a",listOf(7,9,11),listOf(9,7)))
        assertNull(radioForRestoredQueue("a",listOf(7,9),listOf(7,9,11)))
        assertNull(radioForRestoredQueue("a",listOf(7),emptyList()))
        assertNull(radioForRestoredQueue(null,listOf(7),listOf(7)))
    }

    @Test fun `failed or disconnected connection may retry without duplicating live pending connection`() {
        assertTrue(needsControllerConnection(false,false))
        assertFalse(needsControllerConnection(true,false));assertFalse(needsControllerConnection(false,true))
        assertFalse(needsControllerConnection(true,true))
    }
    @Test fun `stale metadata lookup cannot publish after track or URI replacement`() {
        val t=TrackEntity(id=7,title="Song",artist="Artist",album="Album",contentUri="content://fixture/7")
        val item=t.toMediaItem()
        assertTrue(samePlaybackIdentity(item,t.copy(title="Updated").toMediaItem()))
        assertFalse(samePlaybackIdentity(item,t.copy(id=8).toMediaItem()))
        assertFalse(samePlaybackIdentity(item,t.copy(contentUri="content://fixture/moved").toMediaItem()))
        assertFalse(samePlaybackIdentity(item,null))
        assertFalse(samePlaybackIdentity(item,item,1,2)) // latest tags refresh wins even for the same URI/ID
        assertTrue(samePlaybackIdentity(item,item,2,2))
    }

}
