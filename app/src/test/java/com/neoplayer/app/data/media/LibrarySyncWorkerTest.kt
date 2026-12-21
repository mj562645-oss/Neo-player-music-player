package com.neoplayer.app.data.media

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.ListenableWorker
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.neoplayer.app.NeoPlayerApplication
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=NeoPlayerApplication::class)
class LibrarySyncWorkerTest {
    private lateinit var context:Context
    @Before fun setup(){
        context=ApplicationProvider.getApplicationContext()
        shadowOf(context.applicationContext as Application).denyPermissions(Manifest.permission.READ_MEDIA_AUDIO)
        WorkManagerTestInitHelper.initializeTestWorkManager(context,Configuration.Builder()
            .setExecutor(SynchronousExecutor()).setTaskExecutor(SynchronousExecutor()).build())
    }
    @After fun close(){
        WorkManager.getInstance(context).cancelAllWork().result.get()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }
    @Test fun `background permission denial finishes safely instead of retry storm`()=runBlocking{
        val worker=TestListenableWorkerBuilder<LibrarySyncWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(),worker.doWork())
    }
    @Test fun `background worker preserves unavailable track identity`()=runBlocking{
        val db=(context.applicationContext as NeoPlayerApplication).database
        val id=db.trackDao().insertTrack(TrackEntity(title="Keep",artist="Artist",album="Album",
            contentUri="content://media/external_primary/audio/media/900000",mediaVolume="external_primary",isFavourite=true))
        val worker=TestListenableWorkerBuilder<LibrarySyncWorker>(context).build();worker.doWork()
        val retained=db.trackDao().getTrackById(id)!!
        assertTrue(retained.isFavourite);assertEquals(LibraryAvailability.PERMISSION,retained.availability)
    }
    @Test fun `scheduling is unique for repeated installation and observation`() {
        LibrarySyncScheduler.install(context);LibrarySyncScheduler.install(context)
        val manager=WorkManager.getInstance(context)
        assertEquals(1,manager.getWorkInfosForUniqueWork(LibrarySyncScheduler.PERIODIC).get().size)
        // Completed one-time work can have successors, but at most one remains unfinished.
        LibrarySyncScheduler.enqueue(context);LibrarySyncScheduler.enqueue(context)
        assertTrue(manager.getWorkInfosForUniqueWork(LibrarySyncScheduler.IMMEDIATE).get().count{!it.state.isFinished}<=1)
    }
    @Test fun `incomplete provider snapshots request retry but permission and storage wait for later triggers`() {
        val worker=TestListenableWorkerBuilder<LibrarySyncWorker>(context).build()
        assertEquals(ListenableWorker.Result.retry(),worker.resultForStatus("INCOMPLETE"))
        for(status in listOf("COMPLETE","PERMISSION_REQUIRED","STORAGE_UNAVAILABLE"))
            assertEquals(ListenableWorker.Result.success(),worker.resultForStatus(status))
    }

}
