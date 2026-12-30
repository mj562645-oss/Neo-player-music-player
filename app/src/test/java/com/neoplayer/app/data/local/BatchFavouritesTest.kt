package com.neoplayer.app.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class BatchFavouritesTest {
    @Test fun `bulk favourite updates only selected accessible rows and is idempotent`() = runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(),NeoPlayerDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao=db.trackDao()
            dao.insertTracks(listOf(TrackEntity(1,title="Available",artist="Artist",album="Album",contentUri="content://1"),
                TrackEntity(2,title="Excluded",artist="Artist",album="Album",contentUri="content://2",isExcluded=true),
                TrackEntity(3,title="Missing",artist="Artist",album="Album",contentUri="content://3",availability="MISSING"),
                TrackEntity(4,title="Other",artist="Artist",album="Album",contentUri="content://4")))
            dao.setAvailableFavourites(listOf(1,2,3),true)
            assertTrue(dao.getTrackById(1)!!.isFavourite)
            assertFalse(dao.getTrackById(2)!!.isFavourite);assertFalse(dao.getTrackById(3)!!.isFavourite);assertFalse(dao.getTrackById(4)!!.isFavourite)
            dao.setAvailableFavourites(listOf(1),true);assertTrue(dao.getTrackById(1)!!.isFavourite)
            dao.setAvailableFavourites(listOf(1),false);assertFalse(dao.getTrackById(1)!!.isFavourite)
        } finally { db.close() }
    }
}
