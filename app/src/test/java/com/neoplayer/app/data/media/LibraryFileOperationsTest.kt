package com.neoplayer.app.data.media

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.*
import com.neoplayer.app.playback.LocalPlaybackValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LibraryFileOperationsTest {
    private lateinit var context: Context
    private lateinit var db: NeoPlayerDatabase
    private lateinit var scanner: MediaStoreScanner
    private lateinit var access: FakeAccess
    private lateinit var operations: LibraryFileOperations
    private var snapshot = LibrarySnapshot(emptyList(), emptySet())

    private inner class FakeAccess : AudioFileAccess {
        override var sdk = 30
        val states = mutableMapOf<String, FilePresence>()
        val outcomes = mutableMapOf<String, AudioDeleteResult>()
        val deleted = mutableListOf<String>()
        val requests = mutableListOf<List<String>>()
        var throwRequest = false
        var interruptDelete = false
        var confirmDirect=true
        val aliases=mutableMapOf<String,String>()
        override fun resolve(value: String)=aliases[value] ?: value
        override fun identity(value: String)=resolve(value)
        override fun isMediaUri(value: String) = resolve(value).startsWith("content://media/")
        override fun inspect(value: String) = states[value] ?: FilePresence.PRESENT
        override fun delete(value: String): AudioDeleteResult {
            deleted += value
            if (interruptDelete) throw CancellationException("simulated process interruption")
            val result=outcomes[value] ?: AudioDeleteResult.Deleted
            if(result==AudioDeleteResult.Deleted && confirmDirect) {
                states[value]=FilePresence.ABSENT
                aliases.filterValues { it==resolve(value) }.keys.forEach { states[it]=FilePresence.ABSENT }
            }
            return result
        }
        override fun request(values: List<String>, action: FileAction): IntentSender {
            if (throwRequest) error("Provider unavailable")
            requests += values
            return sender()
        }
    }
    private fun sender() = PendingIntent.getBroadcast(context,0,Intent("neo.TEST"),PendingIntent.FLAG_IMMUTABLE).intentSender
    private suspend fun add(n: Int = 1, uri: String = "content://media/external_primary/audio/media/$n"): TrackEntity {
        val row = TrackEntity(title="Song $n", artist="Artist", album="Album",contentUri=uri,
            mediaStoreId=n.toLong(), mediaVolume="external_primary",mediaVersion="v1",audioFingerprint="hash-$n",
            isFavourite=true,playCount=7,artworkUri="file:///fixture.jpg")
        return row.copy(id=db.trackDao().insertTrack(row))
    }
    private suspend fun ledger() = db.fileOperationDao().active()
    private suspend fun result(id: String) = db.fileOperationDao().forOperation(id)
    private suspend fun available(id: Long) = db.trackDao().getTrackById(id)?.availability
    private suspend fun start(vararg rows: TrackEntity, action: FileAction = FileAction.DELETE) = operations.start(rows.map { it.id }, action)
    private suspend fun consent(vararg rows: TrackEntity, action: FileAction = FileAction.DELETE) = start(*rows,action=action) as FileOperationProgress.Consent
    @Before fun setup() {
        context=ApplicationProvider.getApplicationContext()
        db=Room.inMemoryDatabaseBuilder(context,NeoPlayerDatabase::class.java).allowMainThreadQueries().build()
        scanner=MediaStoreScanner(context,db.trackDao(),db.albumDao(),db.artistDao(),db.lyricsDao(),db.playlistDao(),db,
            LibrarySnapshotSource { _,_,_ -> snapshot })
        access=FakeAccess()
        operations=LibraryFileOperations(db,scanner,access)
    }
    @Test fun `confirmed deletion evicts playback before row and relationships then stays absent on scan`() = runBlocking {
        val a = add()
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Keep"))
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlist, a.id, 0))
        db.lyricsDao().upsertLyrics(LyricsEntity(a.id, plainLyrics = "Words"))
        db.queueDao().replaceQueue(listOf(a.id, a.id))
        var callbacks = 0
        operations = LibraryFileOperations(db, scanner, access) { uri, id ->
            callbacks++
            assertEquals(a.contentUri, uri)
            assertNotNull(db.trackDao().getTrackById(id))
        }
        val c = consent(a)
        assertEquals(0, callbacks)
        access.states[a.contentUri] = FilePresence.ABSENT
        operations.consentResult(c.operationId, true, c.requestToken)
        assertEquals(1, callbacks)
        assertNull(db.trackDao().getTrackById(a.id))
        assertNull(db.lyricsDao().getLyricsForTrack(a.id))
        assertTrue(db.playlistDao().memberIds(playlist).isEmpty())
        assertTrue(db.queueDao().getQueueTracksOnce().isEmpty())
        scanner.scanDeviceMediaStore(true)
        assertNull(db.trackDao().getTrackById(a.id))
    }
    @Test fun `denial and trash never invoke permanent deletion callback`() = runBlocking {
        val a = add()
        operations = LibraryFileOperations(db, scanner, access) { _, _ -> fail("Not a permanent deletion") }
        val denied = consent(a)
        operations.consentResult(denied.operationId, false, denied.requestToken)
        val trash = consent(a, action = FileAction.TRASH)
        access.states[a.contentUri] = FilePresence.TRASHED
        operations.consentResult(trash.operationId, true, trash.requestToken)
        assertEquals("TRASHED", available(a.id))
    }
    @After fun close() { scanner.stopWatchingDirectories(); db.close() }

    @Test fun `remove is persistent and never touches files or saved relationships`() = runBlocking {
        val a=add(); val p=db.playlistDao().insertPlaylist(PlaylistEntity(name="Keep"))
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(p,a.id,0))
        db.lyricsDao().upsertLyrics(LyricsEntity(a.id,plainLyrics="Lyrics"))
        db.listeningHistoryDao().insertEvent(ListeningHistoryEntity(trackId=a.id,trackTitle=a.title,artistName=a.artist,albumName=a.album,genre="Other",durationListenedMs=42))
        db.queueDao().replaceQueue(listOf(a.id,a.id))
        operations.removeFromNeo(listOf(a.id,a.id))
        assertTrue(db.trackDao().getAllTracksOnce().isEmpty()); assertTrue(access.deleted.isEmpty()); assertTrue(access.requests.isEmpty())
        assertEquals(7,db.trackDao().getTrackById(a.id)!!.playCount)
        assertEquals("Lyrics",db.lyricsDao().getLyricsForTrack(a.id)!!.plainLyrics)
        assertEquals(1,db.listeningHistoryDao().getAllHistoryOnce().size)
        assertTrue(db.playlistDao().observeTracksForPlaylist(p).first().isEmpty())
        assertTrue(db.queueDao().getQueueTracksOnce().isEmpty())
        snapshot=LibrarySnapshot(listOf(VolumeSnapshot("external_primary","v1",2,listOf(a.copy(id=0)))),setOf("external_primary"))
        scanner.scanDeviceMediaStore(true)
        assertTrue(db.trackDao().getTrackById(a.id)!!.isExcluded)
        assertTrue(db.trackDao().observeFavouriteTracks().first().isEmpty())
        assertTrue(db.trackDao().searchTracks("Song").first().isEmpty())
        assertTrue(db.albumDao().observeAllAlbums().first().isEmpty())
        assertNull(LocalPlaybackValidator(context,db.trackDao()).validate(a))
        operations.restoreRemoved()
        assertEquals(a.id,db.playlistDao().observeTracksForPlaylist(p).first().single().id)
    }
    @Test fun `excluded identity stays excluded after provider ID recovery`() = runBlocking {
        val a=add(); operations.removeFromNeo(listOf(a.id))
        snapshot=LibrarySnapshot(listOf(VolumeSnapshot("external_primary","v2",2,listOf(a.copy(id=0,mediaStoreId=99,contentUri="content://media/external_primary/audio/media/99",mediaVersion="v2")))),setOf("external_primary"))
        scanner.scanDeviceMediaStore(true)
        val tracked=db.trackDao().getTrackedTracksOnce().single()
        assertEquals(a.id,tracked.id); assertTrue(tracked.isExcluded)
        assertTrue(db.trackDao().getAllTracksOnce().isEmpty())
    }
    @Test fun `restoring removed missing files does not make them playable`() = runBlocking {
        val a=add();operations.removeFromNeo(listOf(a.id));access.states[a.contentUri]=FilePresence.ABSENT
        operations.restoreRemoved();assertEquals("MISSING",available(a.id));assertTrue(db.trackDao().getAllTracksOnce().isEmpty())
    }
    @Test fun `Android 11 waits for consent and verifies system deletion without deleting again`() = runBlocking {
        val a=add();val c=consent(a)
        assertEquals("AVAILABLE",available(a.id));assertTrue(access.deleted.isEmpty())
        access.states[a.contentUri]=FilePresence.ABSENT
        operations.consentResult(c.operationId,true,c.requestToken)
        assertNull(available(a.id));assertTrue(access.deleted.isEmpty());assertEquals("SUCCEEDED",result(c.operationId).single().state)
        assertNull(db.trackDao().getTrackById(a.id))
    }
    @Test fun `denial keeps rows and cancels remaining batch`() = runBlocking {
        val a=add();val b=add(2, "content://documents/document/2");val c=consent(a,b)
        operations.consentResult(c.operationId,false,c.requestToken)
        assertEquals("AVAILABLE",available(a.id));assertEquals("AVAILABLE",available(b.id))
        assertTrue(access.deleted.isEmpty());assertEquals(listOf("DENIED","CANCELLED"),result(c.operationId).map{it.state})
    }
    @Test fun `RESULT OK with no deletion is not success`() = runBlocking {
        val a=add();val c=consent(a);operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals("AVAILABLE",available(a.id));assertEquals("FAILED",result(c.operationId).single().state)
    }
    @Test fun `unknown post-consent inventory never implies deletion`() = runBlocking {
        val a=add();val c=consent(a);access.states[a.contentUri]=FilePresence.UNKNOWN
        operations.consentResult(c.operationId,true,c.requestToken);assertEquals("AVAILABLE",available(a.id))
    }
    @Test fun `mixed successful and failed system results update only successes and preserve queue order`() = runBlocking {
        val a=add();val b=add(2);db.queueDao().replaceQueue(listOf(b.id,a.id,b.id))
        val c=consent(a,b);access.states[a.contentUri]=FilePresence.ABSENT
        val summary=operations.consentResult(c.operationId,true,c.requestToken) as FileOperationProgress.Message
        assertTrue(summary.text.startsWith("1/2"));assertEquals("AVAILABLE",available(b.id))
        assertEquals(listOf(b.id,b.id),db.queueDao().getQueueTracksOnce().map{it.id})
    }
    @Test fun `Android 10 recoverable grant retries only the affected file once`() = runBlocking {
        access.sdk=29;val a=add();access.outcomes[a.contentUri]=AudioDeleteResult.Consent(sender())
        val c=consent(a);assertEquals(1,access.deleted.size)
        access.outcomes.remove(a.contentUri);operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals(2,access.deleted.size);assertNull(available(a.id))
    }
    @Test fun `Android 10 denied recoverable grant never retries`() = runBlocking {
        access.sdk=29;val a=add();access.outcomes[a.contentUri]=AudioDeleteResult.Consent(sender())
        val c=consent(a);operations.consentResult(c.operationId,false,c.requestToken)
        assertEquals(1,access.deleted.size);assertEquals("AVAILABLE",available(a.id))
    }
    @Test fun `repeated recoverable exception after grant fails rather than looping`() = runBlocking {
        access.sdk=29;val a=add();access.outcomes[a.contentUri]=AudioDeleteResult.Consent(sender())
        val c=consent(a);assertTrue(operations.consentResult(c.operationId,true,c.requestToken) is FileOperationProgress.Message)
        assertEquals("FAILED",result(c.operationId).single().state);assertEquals(2,access.deleted.size)
    }
    @Test fun `zero rows and storage failures keep library rows`() = runBlocking {
        access.sdk=28;val a=add();access.outcomes[a.contentUri]=AudioDeleteResult.Failed("zero rows")
        start(a);assertEquals("AVAILABLE",available(a.id));assertEquals(1,db.trackDao().getAllTracksOnce().size)
    }
    @Test fun `duplicate selected IDs are processed once in selection order`() = runBlocking {
        val a=add();val b=add(2)
        val c=operations.start(listOf(b.id,a.id,b.id),FileAction.DELETE) as FileOperationProgress.Consent
        assertEquals(listOf(b.contentUri,a.contentUri),access.requests.single());assertEquals(listOf(b.id,a.id),result(c.operationId).map{it.trackId})
    }
    @Test fun `duplicate result callback is idempotent`() = runBlocking {
        val a=add();val c=consent(a);access.states[a.contentUri]=FilePresence.ABSENT
        operations.consentResult(c.operationId,true,c.requestToken);operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals(1,access.requests.size);assertTrue(access.deleted.isEmpty());assertTrue(ledger().isEmpty())
    }
    @Test fun `new operation cannot overwrite pending consent`() = runBlocking {
        val a=add();val b=add(2);val c=consent(a);start(b)
        assertEquals(c.operationId,ledger().single().operationId);assertEquals(1,access.requests.size)
    }
    @Test fun `pending consent survives coordinator recreation and cancellation`() = runBlocking {
        val a=add();val c=consent(a)
        operations=LibraryFileOperations(db,scanner,access)
        assertEquals(c.operationId,operations.pending.first().single().operationId)
        operations.cancelPending();assertTrue(ledger().isEmpty());assertEquals("AVAILABLE",available(a.id))
    }
    @Test fun `continue verifies system completion after lost callback`() = runBlocking {
        val a=add();consent(a);access.states[a.contentUri]=FilePresence.ABSENT
        operations=LibraryFileOperations(db,scanner,access);operations.continuePending()
        assertNull(available(a.id));assertEquals(1,access.requests.size)
    }
    @Test fun `continue reopens unfinished consent only on explicit request`() = runBlocking {
        val a=add();consent(a);operations=LibraryFileOperations(db,scanner,access)
        assertEquals(1,access.requests.size);operations.continuePending();assertEquals(2,access.requests.size)
    }
    @Test fun `interrupted direct deletion is not repeated on continuation`() = runBlocking {
        access.sdk=29;val a=add();access.interruptDelete=true
        try { start(a);fail("expected cancellation") } catch (_: CancellationException) { }
        assertEquals("EXECUTING",ledger().single().state)
        operations=LibraryFileOperations(db,scanner,access);operations.continuePending()
        assertEquals(1,access.deleted.size);assertEquals("AVAILABLE",available(a.id));assertTrue(ledger().isEmpty())
    }
    @Test fun `changed URI during pending consent cannot mutate recovered identity`() = runBlocking {
        val a=add();val c=consent(a)
        db.trackDao().moveIdentityUri(a.id,"content://media/external_primary/audio/media/99")
        access.states[a.contentUri]=FilePresence.ABSENT
        operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals("AVAILABLE",available(a.id));assertEquals("FAILED",result(c.operationId).single().state)
    }
    @Test fun `request creation failure is reported without modifying library`() = runBlocking {
        val a=add();access.throwRequest=true;val outcome=start(a)
        assertTrue(outcome is FileOperationProgress.Message);assertTrue(ledger().isEmpty());assertEquals("AVAILABLE",available(a.id))
    }
    @Test fun `trash waits for actual trashed state and never falls back to deletion`() = runBlocking {
        val a=add();val c=consent(a,action=FileAction.TRASH);access.states[a.contentUri]=FilePresence.TRASHED
        operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals("TRASHED",available(a.id));assertTrue(access.deleted.isEmpty())
        assertNull(LocalPlaybackValidator(context,db.trackDao()).validate(a))
    }
    @Test fun `unsupported trash never deletes legacy or SAF files`() = runBlocking {
        access.sdk=29;val a=add();start(a,action=FileAction.TRASH)
        assertTrue(access.deleted.isEmpty());assertEquals("AVAILABLE",available(a.id))
    }
    @Test fun `missing before operation is not claimed as a successful delete`() = runBlocking {
        val a=add();access.states[a.contentUri]=FilePresence.ABSENT
        val outcome=start(a) as FileOperationProgress.Message
        assertTrue(outcome.text.startsWith("0/1"));assertTrue(access.requests.isEmpty());assertTrue(access.deleted.isEmpty())
    }
    @Test fun `system batch is bounded and remaining items survive denial`() = runBlocking {
        val rows=(1..501).map { add(it) }
        val c=operations.start(rows.map{it.id},FileAction.DELETE) as FileOperationProgress.Consent
        assertEquals(500,access.requests.single().size)
        operations.consentResult(c.operationId,false,c.requestToken)
        assertTrue(ledger().isEmpty());assertEquals(501,db.trackDao().getAllTracksOnce().size)
    }
    @Test fun `cancel after lost successful callback reconciles completed files without more requests`() = runBlocking {
        val a=add();consent(a);access.states[a.contentUri]=FilePresence.ABSENT
        operations.cancelPending();assertNull(available(a.id));assertEquals(1,access.requests.size)
    }
    @Test fun `stale metadata writes cannot reverse a newer exclusion`() = runBlocking {
        val a=add();operations.removeFromNeo(listOf(a.id))
        db.trackDao().updateTrack(a.copy(title="Edited earlier"))
        assertTrue(db.trackDao().getTrackById(a.id)!!.isExcluded)
        assertTrue(db.trackDao().getAllTracksOnce().isEmpty())
    }
    @Test fun `direct mixed batch records successes without removing failed rows`() = runBlocking {
        access.sdk=29;val a=add();val b=add(2)
        access.outcomes[b.contentUri]=AudioDeleteResult.Failed("denied")
        val summary=start(a,b) as FileOperationProgress.Message
        assertTrue(summary.text.startsWith("1/2"));assertNull(available(a.id))
        assertEquals("AVAILABLE",available(b.id));assertNull(db.trackDao().getTrackById(a.id))
    }
    @Test fun `next bounded consent batch contains only unprocessed items`() = runBlocking {
        val rows=(1..501).map { add(it) }
        val first=operations.start(rows.map{it.id},FileAction.DELETE) as FileOperationProgress.Consent
        rows.take(500).forEach { access.states[it.contentUri]=FilePresence.ABSENT }
        val second=operations.consentResult(first.operationId,true,first.requestToken) as FileOperationProgress.Consent
        assertEquals(listOf(rows.last().contentUri),access.requests.last())
        assertEquals(2,access.requests.size);assertEquals(first.operationId,second.operationId)
        operations.consentResult(first.operationId,false,first.requestToken) // stale first-batch callback
        assertEquals("AWAITING_CONSENT",ledger().single().state)
        operations.consentResult(second.operationId,false,second.requestToken)
        assertEquals(1,db.trackDao().getAllTracksOnce().size)
    }
    @Test fun `trash RESULT OK is insufficient if the provider still reports present`() = runBlocking {
        val a=add();val c=consent(a,action=FileAction.TRASH)
        operations.consentResult(c.operationId,true,c.requestToken)
        assertEquals("AVAILABLE",available(a.id));assertEquals("FAILED",result(c.operationId).single().state)
        assertTrue(access.deleted.isEmpty())
    }

    @Test fun `unreadable MediaStore item still requests Android authorization`() = runBlocking {
        val a=add();access.states[a.contentUri]=FilePresence.UNKNOWN
        val c=consent(a)
        assertEquals(listOf(a.contentUri),access.requests.single())
        operations.consentResult(c.operationId,false,c.requestToken)
        assertNotNull(db.trackDao().getTrackById(a.id))
    }
    @Test fun `direct provider success without confirmed absence keeps all metadata`() = runBlocking {
        access.sdk=29;access.confirmDirect=false;val a=add()
        val response=start(a) as FileOperationProgress.Message
        assertTrue(response.text.contains("could not be verified"))
        assertNotNull(db.trackDao().getTrackById(a.id));assertTrue(db.trackDao().getTrackById(a.id)!!.isFavourite)
    }
    @Test fun `document aliases are included in one consent and all confirmed rows removed`() = runBlocking {
        val a=add();val alias=add(2,"content://neo.documents/document/audio42")
        access.aliases[alias.contentUri]=a.contentUri
        val c=consent(alias)
        assertEquals(listOf(a.contentUri),access.requests.single())
        assertEquals(2,result(c.operationId).size)
        access.states[a.contentUri]=FilePresence.ABSENT;access.states[alias.contentUri]=FilePresence.ABSENT
        operations.consentResult(c.operationId,true,c.requestToken)
        assertTrue(db.trackDao().getTrackedTracksOnce().isEmpty())
        scanner.scanDeviceMediaStore(true)
        assertTrue(db.trackDao().getTrackedTracksOnce().isEmpty())
    }
    @Test fun `direct alias batch deletes physical target once and removes aliases only`() = runBlocking {
        access.sdk=29;val a=add();val alias=add(2,"content://neo.documents/document/audio42");val copy=add(3)
        access.aliases[alias.contentUri]=a.contentUri
        db.trackDao().updateTrack(copy.copy(audioFingerprint=a.audioFingerprint))
        start(a)
        assertEquals(1,access.deleted.size)
        assertNull(available(a.id));assertNull(available(alias.id));assertNotNull(available(copy.id))
    }
    @Test fun `Android10 approved recoverable deletion removes all original aliases`() = runBlocking {
        access.sdk=29;val a=add();val alias=add(2,"content://neo.documents/document/audio42")
        access.aliases[alias.contentUri]=a.contentUri
        access.outcomes[a.contentUri]=AudioDeleteResult.Consent(sender())
        val c=consent(a);access.outcomes.remove(a.contentUri)
        operations.consentResult(c.operationId,true,c.requestToken)
        assertTrue(db.trackDao().getTrackedTracksOnce().isEmpty());assertEquals(2,access.deleted.size)
    }
    @Test fun `Android policy versions 11 through newest require consent and retain cancelled files`() = runBlocking {
        for(sdk in listOf(30,31,32,33,36)) {
            access.sdk=sdk;val a=add(sdk)
            val c=consent(a)
            operations.consentResult(c.operationId,false,c.requestToken)
            assertNotNull(db.trackDao().getTrackById(a.id))
        }
        assertTrue(access.deleted.isEmpty())
    }
    @Test fun `playback callback failure does not leave a deleted file in Room`() = runBlocking {
        access.sdk=29;val a=add()
        operations=LibraryFileOperations(db,scanner,access) { _,_ -> error("controller disconnected") }
        start(a)
        assertNull(db.trackDao().getTrackById(a.id))
    }
    @Test fun `permanent delete cleans orphan features but preserves listening history`() = runBlocking {
        access.sdk=29;val a=add()
        db.intelligenceDao().saveFeatures(listOf(TrackFeatureEntity(a.id,"fixture")))
        assertNotNull(db.intelligenceDao().feature(a.id))
        db.listeningHistoryDao().insertEvent(ListeningHistoryEntity(trackId=a.id,trackTitle=a.title,artistName=a.artist,albumName=a.album,genre="Other",durationListenedMs=12))
        start(a)
        assertNull(db.intelligenceDao().feature(a.id))
        assertEquals(1,db.listeningHistoryDao().getAllHistoryOnce().size)
    }
    @Test fun `unreferenced artwork extraction is removed but shared artwork is preserved`() = runBlocking {
        access.sdk=29
        val art=java.io.File(context.filesDir,"artwork_cache/delete-owned.jpg").apply { parentFile!!.mkdirs();writeText("fixture") }
        val a=add();val b=add(2);val artUri=android.net.Uri.fromFile(art).toString()
        db.trackDao().updateTrack(a.copy(artworkUri=artUri));db.trackDao().updateTrack(b.copy(artworkUri=artUri))
        start(a);assertTrue(art.exists())
        start(b);assertFalse(art.exists())
    }
    @Test fun `actual private files with each supported extension are physically deleted and stay absent`() = runBlocking {
        operations=LibraryFileOperations(db,scanner,AndroidAudioFileAccess(context,29))
        for((index,extension) in listOf("mp3","flac","wav","m4a").withIndex()) {
            val dir=java.io.File(context.filesDir,"deletion-fixtures/Music").apply { mkdirs() }
            val file=java.io.File(dir,"test.$extension").apply { writeBytes(byteArrayOf(1,2,3,4)) }
            val a=add(100+index,android.net.Uri.fromFile(file).toString())
            val response=start(a) as FileOperationProgress.Message
            assertTrue(response.text.startsWith("1/1"));assertFalse(file.exists());assertNull(db.trackDao().getTrackById(a.id))
        }
        scanner.scanDeviceMediaStore(true)
        assertTrue(db.trackDao().getTrackedTracksOnce().isEmpty())
    }

    @Test fun `resolved document target survives process loss and no longer resolvable source`() = runBlocking {
        val target="content://media/external_primary/audio/media/42"
        val a=add(42,"content://neo.documents/document/source")
        access.aliases[a.contentUri]=target
        val c=consent(a)
        assertEquals(target,result(c.operationId).single().targetUri)
        access.aliases.clear();access.states[a.contentUri]=FilePresence.UNKNOWN
        access.states[target]=FilePresence.ABSENT
        operations=LibraryFileOperations(db,scanner,access)
        operations.consentResult(c.operationId,true,c.requestToken)
        assertNull(db.trackDao().getTrackById(a.id))
    }

    @Test fun `confirmed deletion detaches completed download only and retains history artwork`() = runBlocking {
        access.sdk=29;val a=add();val unrelated=add(2)
        val art=java.io.File(context.filesDir,"artwork_cache/history.jpg").apply { parentFile!!.mkdirs();writeText("fixture") }
        val artUri=android.net.Uri.fromFile(art).toString()
        db.trackDao().updateTrack(a.copy(artworkUri=artUri))
        db.listeningHistoryDao().insertEvent(ListeningHistoryEntity(trackId=a.id,trackTitle=a.title,artistName=a.artist,albumName=a.album,genre="Other",durationListenedMs=12,artworkUri=artUri))
        val record=DownloadRecordEntity(requestKey="one",title="Song",artist="Artist",status="COMPLETED",savedUri=a.contentUri,trackId=a.id)
        val saved=db.downloadDao().upsert(record)
        val other=db.downloadDao().upsert(record.copy(requestKey="two",savedUri=unrelated.contentUri,trackId=unrelated.id))
        start(a)
        assertTrue(art.exists());assertEquals("CANCELLED",db.downloadDao().getById(saved)!!.status)
        assertEquals("",db.downloadDao().getById(saved)!!.savedUri)
        assertEquals("COMPLETED",db.downloadDao().getById(other)!!.status)
        assertNotNull(db.trackDao().getTrackById(unrelated.id))
    }

}
