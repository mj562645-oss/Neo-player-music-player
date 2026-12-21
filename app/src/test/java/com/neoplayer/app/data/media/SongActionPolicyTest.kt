package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SongActionPolicyTest {
    private fun row(id: Long, artist: String = "Artist", genre: String = "Jazz") =
        TrackEntity(id=id,title="Song $id",artist=artist,album="Album",genre=genre,contentUri="content://fixture/$id")
    @Test fun `selection deduplicates source and rejects transient ids`() {
        val s=SongSelection().begin(listOf(3,1,3,-1,0),3,7,"playlist")
        assertEquals(listOf(3L,1L),s.sourceIds);assertEquals(7L,s.playlistId);assertEquals("playlist",s.sourceKey)
    }
    @Test fun `selection actions follow collection order not tap order`() {
        val s=SongSelection().begin(listOf(3,1,2),2).toggle(3).toggle(1)
        assertEquals(listOf(3L,1L,2L),s.orderedIds())
    }
    @Test fun `toggling unknown songs cannot expand the action target`() {
        val s=SongSelection().begin(listOf(1,2),1)
        assertEquals(s,s.toggle(99));assertTrue(s.toggle(1).selectedIds.isEmpty())
    }
    @Test fun `select all and deselect all retain active selection mode`() {
        val s=SongSelection().begin(listOf(1,2,2),0).all()
        assertEquals(2,s.selectedIds.size);assertTrue(s.none().active);assertTrue(s.none().selectedIds.isEmpty())
    }
    @Test fun `reconciliation drops missing and excluded targets without reordering`() {
        val s=SongSelection().begin(listOf(3,1,2),1).all().reconcile(setOf(2,3))
        assertEquals(listOf(3L,2L),s.orderedIds());assertEquals(2,s.sourceIds.size)
    }
    @Test fun `empty source does not invent a selection`() {
        assertTrue(SongSelection().begin(emptyList(),1).all().orderedIds().isEmpty())
    }
    @Test fun `eligibility excludes removed missing and online identities`() {
        assertEquals(listOf(1L),eligibleSongs(listOf(row(1),row(1),row(2).copy(isExcluded=true),row(3).copy(availability="MISSING"),row(-1))).map{it.id})
    }
    @Test fun `radio keeps seed first and ranks explicit local relationships`() {
        val seed=row(1);val unrelated=row(4,"Other","Rock").copy(album="Other")
        val radio=localSongRadio(1,listOf(unrelated,row(3,"Other"),row(2),seed))
        assertEquals(listOf(1L,2L,3L),radio.map{it.id})
    }
    @Test fun `radio excludes missing removed and duplicate seed rows`() {
        assertEquals(listOf(1L),localSongRadio(1,listOf(row(1),row(1),row(2).copy(isExcluded=true),row(3).copy(availability="MISSING"))).map{it.id})
    }
    @Test fun `missing radio seed returns no random fallback`() {
        assertTrue(localSongRadio(99,listOf(row(1))).isEmpty())
    }
    @Test fun `radio is deterministic and bounded`() {
        val rows=(1L..100L).map{row(it)}
        assertEquals(50,localSongRadio(1,rows).size)
        assertEquals(localSongRadio(1,rows),localSongRadio(1,rows.reversed()))
    }
    @Test fun `generic unknown tags do not claim a radio relationship`() {
        val seed=row(1,"Unknown Artist","Other").copy(album="Unknown Album")
        assertEquals(listOf(seed),localSongRadio(1,listOf(seed,seed.copy(id=2,contentUri="content://fixture/2"))))
    }
    @Test fun `batch next insertion is after selected occurrence and end insertion appends`() {
        assertEquals(3,queueBatchInsertionIndex(2,5,true));assertEquals(5,queueBatchInsertionIndex(2,5,false))
        assertEquals(0,queueBatchInsertionIndex(-1,0,true));assertEquals(5,queueBatchInsertionIndex(99,5,true))
    }
    @Test fun `batch validation deduplicates input only and retains survivor order`() = runBlocking {
        val calls=mutableListOf<Long>()
        val result=validatedQueueBatch(listOf(row(3),row(1),row(3),row(2))) { calls+=it.id;it.takeIf { row -> row.id!=1L } }
        assertEquals(listOf(3L,1L,2L),calls);assertEquals(listOf(3L,2L),result.map{it.id})
    }
}
