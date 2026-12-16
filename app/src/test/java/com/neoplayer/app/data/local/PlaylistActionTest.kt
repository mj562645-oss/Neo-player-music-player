package com.neoplayer.app.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class PlaylistActionTest {
    private lateinit var db: NeoPlayerDatabase
    private var pid=0L
    private lateinit var ids: List<Long>
    @Before fun setup() = runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>()
        db=Room.inMemoryDatabaseBuilder(context,NeoPlayerDatabase::class.java).allowMainThreadQueries().build()
        pid=db.playlistDao().insertPlaylist(PlaylistEntity(name="Songs"))
        ids=(1..4).map { db.trackDao().insertTrack(TrackEntity(title="Song $it",artist="Artist",album="Album",contentUri="content://fixture/$it")) }
    }
    @After fun close() { db.close() }
    @Test fun `append preserves selected order and deduplicates IDs`() = runBlocking {
        assertEquals(3,db.playlistDao().appendUnique(pid,listOf(ids[2],ids[0],ids[2],ids[1])))
        assertEquals(listOf(ids[2],ids[0],ids[1]),db.playlistDao().memberIds(pid))
    }
    @Test fun `repeating append is idempotent and never moves existing members`() = runBlocking {
        db.playlistDao().appendUnique(pid,listOf(ids[0],ids[1]))
        assertEquals(1,db.playlistDao().appendUnique(pid,listOf(ids[1],ids[2],ids[0])))
        assertEquals(0,db.playlistDao().appendUnique(pid,ids.take(3).reversed()))
        assertEquals(ids.take(3),db.playlistDao().memberIds(pid))
    }
    @Test fun `excluded unavailable and nonexistent targets cannot be appended`() = runBlocking {
        db.trackDao().setExcluded(listOf(ids[1]),true);db.trackDao().setAvailability(ids[2],"MISSING")
        assertEquals(2,db.playlistDao().appendUnique(pid,ids+999L))
        assertEquals(listOf(ids[0],ids[3]),db.playlistDao().memberIds(pid))
    }
    @Test fun `missing playlist cannot produce orphan memberships`() = runBlocking {
        assertEquals(0,db.playlistDao().appendUnique(999,ids));assertTrue(db.playlistDao().memberIds(999).isEmpty())
    }
    @Test fun `append uses max position after gaps without altering positions`() = runBlocking {
        db.playlistDao().insertCrossRefs(listOf(PlaylistTrackCrossRef(pid,ids[0],4),PlaylistTrackCrossRef(pid,ids[1],9)))
        db.playlistDao().appendUnique(pid,listOf(ids[1],ids[2]))
        assertEquals(10,db.playlistDao().getMaxPosition(pid));assertEquals(ids.take(3),db.playlistDao().memberIds(pid))
    }
    @Test fun `concurrent appends serialize membership checks and position allocation`() = runBlocking {
        coroutineScope {
            val a=async(Dispatchers.IO){ db.playlistDao().appendUnique(pid,ids.take(3)) }
            val b=async(Dispatchers.IO){ db.playlistDao().appendUnique(pid,ids.drop(1)) }
            assertEquals(4,a.await()+b.await())
        }
        assertEquals(4,db.playlistDao().memberIds(pid).distinct().size)
        assertEquals(3,db.playlistDao().getMaxPosition(pid))
    }
    @Test fun `batch playlist removal changes only membership and is idempotent`() = runBlocking {
        db.playlistDao().appendUnique(pid,ids)
        assertEquals(2,db.playlistDao().removeMembers(pid,listOf(ids[1],ids[1],ids[3])))
        assertEquals(0,db.playlistDao().removeMembers(pid,listOf(ids[1],ids[3])))
        assertEquals(listOf(ids[0],ids[2]),db.playlistDao().memberIds(pid))
        assertEquals(4,db.trackDao().getAllTracksOnce().size)
    }
    @Test fun `empty selection performs no writes`() = runBlocking {
        assertEquals(0,db.playlistDao().appendUnique(pid,emptyList()))
        assertTrue(db.playlistDao().memberIds(pid).isEmpty())
    }
    @Test fun `album navigation does not mix different artists with the same album title`() = runBlocking {
        db.trackDao().insertTrack(TrackEntity(title="Other album",artist="Other",album="Album",contentUri="content://fixture/other"))
        assertEquals(ids,db.trackDao().observeTracksByAlbum("Album","Artist").first().map{it.id})
        assertEquals(5,db.trackDao().observeTracksByAlbum("Album").first().size)
    }

    @Test fun `wide member projection preserves order filters unavailable without deleting membership`() = runBlocking {
        db.playlistDao().appendUnique(pid, ids.reversed())
        db.trackDao().setExcluded(listOf(ids[1]), true)
        db.trackDao().setAvailability(ids[2], "MISSING")
        assertEquals(listOf(ids[3], ids[0]), db.playlistDao().observeAvailableMembers().first().map { it.trackId })
        assertEquals(ids.reversed(), db.playlistDao().memberIds(pid))
    }

}
