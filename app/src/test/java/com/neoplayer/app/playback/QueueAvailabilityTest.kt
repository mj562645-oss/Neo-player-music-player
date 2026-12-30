package com.neoplayer.app.playback

import com.neoplayer.app.data.local.TrackEntity
import org.junit.Assert.*
import org.junit.Test

class QueueAvailabilityTest {
    private fun row(id:Long)=TrackEntity(id=id,title="Song",artist="Artist",album="Album",contentUri="content://fixture/$id")
    @Test fun `removing unavailable prefix preserves selected duplicate occurrence`() {
        val a=row(1);val b=row(2);val gone=row(3)
        val (queue,index)=retainAvailableQueue(listOf(gone,a,b,a),3,mapOf(1L to a,2L to b))
        assertEquals(listOf(1L,2L,1L),queue.map{it.id});assertEquals(2,index)
    }
    @Test fun `missing selected track is not silently replaced by another selection`() {
        val a=row(1);val b=row(2)
        val (queue,index)=retainAvailableQueue(listOf(a,b),0,mapOf(2L to b))
        assertEquals(listOf(2L),queue.map{it.id});assertEquals(-1,index)
    }
    @Test fun `transient streams retain their position without requiring a Room row`() {
        val stream=row(-1).copy(contentUri="https://example.invalid/stream")
        val (queue,index)=retainAvailableQueue(listOf(stream),0,emptyMap())
        assertEquals(listOf(stream),queue);assertEquals(0,index)
    }
}
