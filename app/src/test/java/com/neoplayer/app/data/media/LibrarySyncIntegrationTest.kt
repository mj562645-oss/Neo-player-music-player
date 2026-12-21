package com.neoplayer.app.data.media

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.*
import com.neoplayer.app.playback.LocalPlaybackValidator
import java.io.File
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
@Config(sdk = [36], application = Application::class)
class LibrarySyncIntegrationTest {
    private lateinit var context: Context
    private lateinit var db: NeoPlayerDatabase
    private lateinit var scanner: MediaStoreScanner
    private var inventory = LibrarySnapshot(listOf(VolumeSnapshot("external_primary", "v1", 1)), setOf("external_primary"))
    private var read: suspend () -> LibrarySnapshot = { inventory }
    private fun row(id: Long = 0, mediaId: Long = 10, hash: String = "hash-a") = TrackEntity(
        id=id, mediaStoreId=mediaId, title="Song",artist="Artist",album="Album",
        contentUri="content://media/external_primary/audio/media/$mediaId",mediaVolume="external_primary",mediaVersion="v1",
        audioFingerprint=hash, currentFileName="song.mp3",sizeBytes=500000,durationMs=100000,
        playCount=7,isFavourite=true,artworkUri="file:///nonexistent-fixture-art.jpg")
    private fun setRows(vararg rows: TrackEntity) {
        inventory = LibrarySnapshot(listOf(VolumeSnapshot("external_primary","v1",2,rows.toList())), setOf("external_primary"))
    }
    @Before fun setup() {
        context=ApplicationProvider.getApplicationContext()
        db=Room.inMemoryDatabaseBuilder(context,NeoPlayerDatabase::class.java).allowMainThreadQueries().build()
        scanner=MediaStoreScanner(context,db.trackDao(),db.albumDao(),db.artistDao(),db.lyricsDao(),db.playlistDao(),db,
            LibrarySnapshotSource { _,_,_ -> read() })
    }
    @After fun close() { scanner.stopWatchingDirectories(); db.close() }

    @Test fun `add then external delete hides track while preserving playlist history and lyrics`() = runBlocking {
        setRows(row()); scanner.scanDeviceMediaStore()
        val track=db.trackDao().getAllTracksOnce().single()
        val pid=db.playlistDao().insertPlaylist(PlaylistEntity(name="Keep"))
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(pid,track.id,3))
        db.lyricsDao().upsertLyrics(LyricsEntity(track.id,plainLyrics="Keep lyrics"))
        db.listeningHistoryDao().insertEvent(ListeningHistoryEntity(trackId=track.id,trackTitle="Song",artistName="Artist",albumName="Album",genre="Other",durationListenedMs=1000))
        setRows(); scanner.scanDeviceMediaStore()
        assertTrue(db.trackDao().getAllTracksOnce().isEmpty())
        assertEquals(LibraryAvailability.MISSING,db.trackDao().getTrackById(track.id)!!.availability)
        assertEquals(1,db.listeningHistoryDao().getAllHistoryOnce().size)
        assertEquals("Keep lyrics",db.lyricsDao().getLyricsForTrack(track.id)!!.plainLyrics)
        assertEquals(0,db.playlistDao().observePlaylistTrackCount(pid).first())
        setRows(row(mediaId=90)); scanner.scanDeviceMediaStore()
        assertEquals(track.id,db.playlistDao().observeTracksForPlaylist(pid).first().single().id)
        assertEquals(7,db.trackDao().getTrackById(track.id)!!.playCount)
    }
    @Test fun `failed volume read does not save a checkpoint or remove existing songs`() = runBlocking {
        val id=db.trackDao().insertTrack(row())
        inventory=inventory.copy(volumes=listOf(VolumeSnapshot("external_primary",complete=false)))
        assertEquals("INCOMPLETE",scanner.scanDeviceMediaStore().status)
        assertEquals("AVAILABLE",db.trackDao().getTrackById(id)!!.availability)
        assertTrue(db.librarySyncDao().checkpoints().isEmpty())
    }
    @Test fun `permission refusal retains historical rows and excludes playable queue`() = runBlocking {
        val id=db.trackDao().insertTrack(row()); db.queueDao().replaceQueue(listOf(id))
        inventory=LibrarySnapshot(emptyList(),emptySet(),permissionGranted=false)
        assertEquals("PERMISSION_REQUIRED",scanner.scanDeviceMediaStore().status)
        assertNotNull(db.trackDao().getTrackById(id)); assertTrue(db.queueDao().getQueueTracksOnce().isEmpty())
        assertTrue(db.trackDao().observeFavouriteTracks().first().isEmpty())
    }
    @Test fun `unmount remount retains followed artist profile and restores playable library`() = runBlocking {
        db.artistDao().insertArtists(listOf(ArtistEntity(name="Artist",trackCount=1,isFollowed=true,bio="Biography")))
        val id=db.trackDao().insertTrack(row())
        inventory=LibrarySnapshot(emptyList(),emptySet()); scanner.scanDeviceMediaStore()
        assertTrue(db.artistDao().observeAllArtists().first().isEmpty())
        assertEquals("Biography",db.artistDao().getArtistByName("Artist")!!.bio)
        setRows(row());scanner.scanDeviceMediaStore()
        assertEquals(id,db.trackDao().getAllTracksOnce().single().id)
        assertTrue(db.artistDao().observeAllArtists().first().single().isFollowed)
    }
    @Test fun `queue invalidation preserves survivor order including intentional repeats`() = runBlocking {
        val a=db.trackDao().insertTrack(row());val b=db.trackDao().insertTrack(row(mediaId=20,hash="hash-b"))
        db.queueDao().replaceQueue(listOf(b,a,b,a))
        setRows(row(mediaId=20,hash="hash-b"));scanner.scanDeviceMediaStore()
        assertEquals(listOf(b,b),db.queueDao().getQueueTracksOnce().map{it.id})
        assertEquals(listOf(0,1),db.queueDao().observeQueue().first().map{it.position})
    }
    @Test fun `URI swaps after provider reset do not replace or lose favourite rows`() = runBlocking {
        val a=db.trackDao().insertTrack(row());val b=db.trackDao().insertTrack(row(mediaId=20,hash="hash-b"))
        setRows(row(mediaId=20).copy(mediaVersion="v2"),row(mediaId=10,hash="hash-b").copy(mediaVersion="v2"))
        scanner.scanDeviceMediaStore()
        assertEquals(20L,db.trackDao().getTrackById(a)!!.mediaStoreId)
        assertEquals(10L,db.trackDao().getTrackById(b)!!.mediaStoreId)
        assertTrue(db.trackDao().getTrackedTracksOnce().all{it.isFavourite})
    }
    @Test fun `concurrent reconciliations serialize their provider read and commit`() = runBlocking {
        var active=0;var peak=0
        read={ active++;peak=maxOf(peak,active);delay(75);active--;inventory }
        coroutineScope { List(3) { async(Dispatchers.Default) { scanner.scanDeviceMediaStore() } }.awaitAll() }
        assertEquals(1,peak)
    }
    @Test fun `cancelled read never changes library or checkpoints`() = runBlocking {
        val id=db.trackDao().insertTrack(row())
        val entered=CompletableDeferred<Unit>()
        read={ entered.complete(Unit);awaitCancellation() }
        val job=launch {scanner.scanDeviceMediaStore()};entered.await();job.cancelAndJoin()
        assertEquals("AVAILABLE",db.trackDao().getTrackById(id)!!.availability)
        assertTrue(db.librarySyncDao().checkpoints().isEmpty())
    }
    @Test fun `playback preflight detects deleted file without deleting historical data`() = runBlocking {
        val file=File.createTempFile("neo-audio-", ".mp3",context.cacheDir).apply{writeText("fixture")}
        val track=row().copy(mediaVolume="",contentUri=android.net.Uri.fromFile(file).toString())
        val id=db.trackDao().insertTrack(track)
        val validator=LocalPlaybackValidator(context,db.trackDao())
        assertNotNull(validator.validate(track.copy(id=id)))
        assertTrue(file.delete())
        assertNull(validator.validate(track.copy(id=id)))
        assertNotNull(db.trackDao().getTrackById(id));assertTrue(db.trackDao().getAllTracksOnce().isEmpty())
    }
    @Test fun `duplicate pruning never deletes physical copies`() = runBlocking {
        val files=List(2){File.createTempFile("neo-copy-", ".mp3", context.cacheDir).apply{writeText("same audio")}}
        try {
            files.forEach { db.trackDao().insertTrack(row().copy(mediaVolume="",contentUri=android.net.Uri.fromFile(it).toString(),filePath=it.path)) }
            scanner.pruneDuplicateAndGhostTracks()
            assertTrue(files.all{it.exists()});assertEquals(2,db.trackDao().getAllTracksOnce().size)
        } finally {files.forEach{it.delete()}}
    }
    @Test fun `preflight invalidation also clears stale album and artist projections`() = runBlocking {
        setRows(row()); scanner.scanDeviceMediaStore()
        val id = db.trackDao().getAllTracksOnce().single().id
        assertEquals(1, db.albumDao().observeAllAlbums().first().size)
        db.trackDao().setAvailability(id, LibraryAvailability.MISSING)
        setRows(); scanner.scanDeviceMediaStore()
        assertTrue(db.albumDao().observeAllAlbums().first().isEmpty())
        assertTrue(db.artistDao().observeAllArtists().first().isEmpty())
    }

}
