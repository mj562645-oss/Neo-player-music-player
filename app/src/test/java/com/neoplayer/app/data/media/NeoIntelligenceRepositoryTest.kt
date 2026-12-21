package com.neoplayer.app.data.media

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class NeoIntelligenceRepositoryTest {
    private lateinit var db: NeoPlayerDatabase
    private lateinit var repo: NeoIntelligenceRepository
    private var id=0L
    private val queries=java.util.Collections.synchronizedList(mutableListOf<String>())
    @Before fun setup() = runBlocking {
        db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(),NeoPlayerDatabase::class.java).allowMainThreadQueries().setQueryCallback({ sql, _ -> queries.add(sql) },java.util.concurrent.Executor { it.run() }).build()
        repo=NeoIntelligenceRepository(db)
        id=db.trackDao().insertTrack(TrackEntity(title="Local",artist="A",album="B",durationMs=100000,contentUri="content://fixture/1"))
    }
    @After fun close() { db.close() }
    private fun snapshot(qualified: Boolean=true, finished: Boolean=false, epoch: Long=0, listened: Long=30000) =
        MeasuredSessionEntity("session",id,epoch,100000,100000+listened,listened,listened,qualified,false,false,false,finished,if(finished) "MANUAL" else "")
    @Test fun `cumulative checkpoint is idempotent for counters history and measured duration`() = runBlocking {
        repo.record(snapshot());repo.record(snapshot());repo.record(snapshot(listened=40000))
        assertEquals(1,db.trackDao().getTrackById(id)!!.playCount)
        assertEquals(1,db.intelligenceDao().stat(id)!!.plays)
        assertEquals(40000L,db.intelligenceDao().stat(id)!!.listenedMs)
        assertEquals(40000L,db.listeningHistoryDao().getAllHistoryOnce().single().durationListenedMs)
    }
    @Test fun `unfinished selection cannot create qualified history`() = runBlocking {
        repo.record(snapshot(qualified=false,listened=1000))
        assertEquals(0,db.trackDao().getTrackById(id)!!.playCount)
        assertTrue(db.listeningHistoryDao().getAllHistoryOnce().isEmpty())
    }
    @Test fun `final skip and completion apply once and stale checkpoints cannot reopen session`() = runBlocking {
        repo.record(snapshot());val final=snapshot(finished=true,listened=40000).copy(skipped=true)
        repo.record(final);repo.record(final);repo.record(snapshot())
        assertEquals(1,db.intelligenceDao().stat(id)!!.skips)
        assertEquals(40000L,db.intelligenceDao().stat(id)!!.listenedMs)
    }
    @Test fun `clear learning advances epoch rejects pending callbacks and keeps favourites playlists`() = runBlocking {
        db.trackDao().setFavourite(id,true)
        val pid=db.playlistDao().insertPlaylist(PlaylistEntity(name="Keep"));db.playlistDao().appendUnique(pid,listOf(id))
        repo.record(snapshot());repo.generate(PlaylistRequest())
        repo.clearLearning();repo.record(snapshot(finished=true,listened=60000))
        assertEquals(1L,repo.epoch());assertTrue(db.intelligenceDao().stats().isEmpty())
        assertTrue(db.listeningHistoryDao().getAllHistoryOnce().isEmpty());assertEquals(0,db.trackDao().getTrackById(id)!!.playCount)
        assertTrue(db.trackDao().getTrackById(id)!!.isFavourite);assertEquals(listOf(id),db.playlistDao().memberIds(pid))
        assertNull(db.intelligenceDao().latest("recommendations","recommendations"))
    }
    @Test fun `weekly snapshot remains stable but removed tracks never return`() = runBlocking {
        val now=1000000000L
        val original=repo.generate(PlaylistRequest(kind="discovery"),true,now)
        db.trackDao().insertTrack(TrackEntity(title="New",artist="C",album="B",contentUri="content://fixture/2"))
        assertEquals(original.tracks.map{it.id},repo.generate(PlaylistRequest(kind="discovery"),true,now+1000).tracks.map{it.id})
        db.trackDao().setExcluded(listOf(id),true)
        assertTrue(repo.generate(PlaylistRequest(kind="discovery"),true,now+2000).tracks.isEmpty())
        assertEquals(original.explanations.keys,original.tracks.map { it.id }.toSet())
    }
    @Test fun `radio persists no repeat window and stops on exhaustion`() = runBlocking {
        for(i in 2..30) db.trackDao().insertTrack(TrackEntity(title="Song $i",artist="A",album="B",contentUri="content://fixture/$i"))
        val first=repo.startRadio("song",id.toString())
        val second=repo.extendRadio()!!
        assertTrue(first.tracks.isNotEmpty());assertTrue(second.tracks.isNotEmpty())
        assertTrue(first.tracks.map{it.id}.toSet().intersect(second.tracks.map{it.id}.toSet()).isEmpty())
        assertTrue(repo.extendRadio()!!.tracks.isEmpty());assertNull(repo.extendRadio())
    }
    @Test fun `generation does not overwrite same title user playlist`() = runBlocking {
        val pid=db.playlistDao().insertPlaylist(PlaylistEntity(name="Recommended for You"));db.playlistDao().appendUnique(pid,listOf(id))
        repo.mixes();assertEquals(listOf(id),db.playlistDao().memberIds(pid))
    }
    @Test fun `generation log and unknown features survive repository recreation`() = runBlocking {
        repo.generate(PlaylistRequest(prompt="genre:Jazz;"))
        val run=db.intelligenceDao().latest("recommendations","genre:Jazz;")!!
        assertEquals(listOf(id),NeoIntelligenceRepository.decodeIds(run.trackIdsJson))
        assertTrue(run.explanationsJson.contains(id.toString()))
        val features=db.intelligenceDao().features().single();assertNull(features.tempoBpm);assertNull(features.energy)
        assertEquals(0L,NeoIntelligenceRepository(db).epoch())
    }
    @Test fun `empty library does not freeze weekly cold start and excluded seed cannot start radio`() = runBlocking {
        db.trackDao().setExcluded(listOf(id),true)
        assertTrue(repo.generate(PlaylistRequest(kind="discovery"),true,1000000000L).tracks.isEmpty())
        assertTrue(repo.startRadio("song",id.toString()).tracks.isEmpty())
        assertNull(db.intelligenceDao().activeRadio())
        db.trackDao().setExcluded(listOf(id),false)
        assertEquals(listOf(id),repo.generate(PlaylistRequest(kind="discovery"),true,1000000001L).tracks.map { it.id })
    }

    @Test fun `new radio supersedes old session and starts with selected song`() = runBlocking {
        val other=db.trackDao().insertTrack(TrackEntity(title="Favourite",artist="A",album="B",contentUri="content://fixture/2",isFavourite=true))
        val first=repo.startRadio("song",id.toString())
        val second=repo.startRadio("song",other.toString())
        assertEquals(id,first.tracks.first().id);assertEquals(other,second.tracks.first().id)
        assertEquals(first.tracks.map { it.id },NeoIntelligenceRepository.decodeIds(db.intelligenceDao().latest("radio","song:$id")!!.trackIdsJson))
        assertNotEquals(first.radioSessionId,second.radioSessionId)
        assertEquals(second.radioSessionId,db.intelligenceDao().activeRadio()!!.id)
        repo.stopRadio();assertNull(repo.extendRadio())
    }

    @Test fun `ten mixes share one library stats and feature input load`() = runBlocking {
        queries.clear();repo.mixes()
        val read=queries.toList().map { it.uppercase() }
        assertEquals(1,read.count { it.startsWith("SELECT * FROM TRACKS ") })
        assertEquals(1,read.count { it=="SELECT * FROM LISTENING_STATS" })
        assertEquals(1,read.count { it=="SELECT * FROM TRACK_FEATURES" })
    }

    @Test fun `unchanged reactive mix refresh does not duplicate generation history`() = runBlocking {
        repo.mixes()
        val before=db.openHelper.readableDatabase.query("SELECT count(*) FROM generation_runs").use { it.moveToFirst();it.getInt(0) }
        repo.mixes()
        val after=db.openHelper.readableDatabase.query("SELECT count(*) FROM generation_runs").use { it.moveToFirst();it.getInt(0) }
        assertEquals(before,after)
    }

    @Test fun `missing returning and excluded identity keeps measured feedback and playlist membership`() = runBlocking {
        val pid=db.playlistDao().insertPlaylist(PlaylistEntity(name="Keep identity"))
        db.playlistDao().appendUnique(pid,listOf(id));db.trackDao().setFavourite(id,true)
        repo.record(snapshot(finished=true).copy(completed=true))
        val stats=db.intelligenceDao().stat(id)!!
        db.trackDao().setAvailability(id,"VOLUME_UNAVAILABLE")
        assertTrue(repo.generate(PlaylistRequest()).tracks.isEmpty())
        assertEquals(listOf(id),db.playlistDao().memberIds(pid));assertEquals(stats,db.intelligenceDao().stat(id))
        db.trackDao().setAvailability(id,"AVAILABLE")
        assertEquals(listOf(id),repo.generate(PlaylistRequest()).tracks.map { it.id })
        db.trackDao().setExcluded(listOf(id),true)
        assertTrue(repo.generate(PlaylistRequest()).tracks.isEmpty())
        assertEquals(stats,db.intelligenceDao().stat(id));assertTrue(db.trackDao().getTrackById(id)!!.isFavourite)
    }

    @Test fun `backward wall clock correction does not discard valid cumulative listening`() = runBlocking {
        repo.record(snapshot())
        repo.record(snapshot(listened=40000).copy(updatedAt=50000))
        assertEquals(40000L,db.intelligenceDao().stat(id)!!.listenedMs)
        assertEquals(40000L,db.listeningHistoryDao().getAllHistoryOnce().single().durationListenedMs)
    }
    @Test fun `newer wall time cannot regress a cumulative session checkpoint`() = runBlocking {
        repo.record(snapshot(listened=40000))
        repo.record(snapshot(listened=30000).copy(updatedAt=9999999))
        assertEquals(40000L,db.intelligenceDao().stat(id)!!.listenedMs)
        assertEquals(40000L,db.intelligenceDao().session("session")!!.listenedMs)
    }

    @Test fun `connected result maps only live accessible library ids and preserves existing playlist`() = runBlocking {
        val unavailableId = db.trackDao().insertTrack(
            TrackEntity(title="Unavailable",artist="B",album="B",contentUri="content://fixture/unavailable")
        )
        val existingId = db.playlistDao().insertPlaylist(PlaylistEntity(name="Backend Mix"))
        db.playlistDao().appendUnique(existingId,listOf(id))
        val backend = FakeConnectedProvider(ConnectedPlaylistResult.Success(
            ConnectedPlaylistResponse(
                title="Backend Mix",
                description="Connected recommendations.",
                recommendations=listOf(
                    ConnectedTrackRecommendation("999999",90,"Not in the submitted library"),
                    ConnectedTrackRecommendation(id.toString(),82,"Local metadata match"),
                    ConnectedTrackRecommendation(unavailableId.toString(),70,"Became unavailable")
                )
            )
        )) {
            db.trackDao().setAvailability(unavailableId,"VOLUME_UNAVAILABLE")
        }
        val connectedRepo = NeoIntelligenceRepository(db,connectedProvider=backend,hasCloudConsent={true})

        val mix=connectedRepo.generate(PlaylistRequest(prompt="quiet drive",kind="prompt"))

        assertEquals("NEO-INT",mix.badge)
        assertEquals(listOf(id),mix.tracks.map { it.id })
        assertTrue(mix.explanations[id]!!.any { it.contains("Local metadata match") })
        assertTrue(mix.explanations[id]!!.any { it.contains("match score 82") })
        assertTrue(mix.description.contains("suggestion(s) were unavailable"))
        assertEquals(listOf(id),db.playlistDao().memberIds(existingId))
        assertEquals(1,db.playlistDao().observeAllPlaylists().first().size)
    }

    @Test fun `explicit generated save creates a new playlist without replacing same title playlist`() = runBlocking {
        val existingTrack=db.trackDao().insertTrack(
            TrackEntity(title="Existing",artist="A",album="B",contentUri="content://fixture/existing")
        )
        val unavailableTrack=db.trackDao().insertTrack(
            TrackEntity(title="Gone",artist="A",album="B",contentUri="content://fixture/gone")
        )
        db.trackDao().setAvailability(unavailableTrack,"VOLUME_UNAVAILABLE")
        val existingPlaylist=db.playlistDao().insertPlaylist(PlaylistEntity(name="Backend Mix"))
        db.playlistDao().appendUnique(existingPlaylist,listOf(existingTrack))
        val mix=NeoGeneratedMix(
            id="backend",title="Backend Mix",badge="NEO-INT",description="Connected",
            moodCategory="Prompt",tracks=listOf(db.trackDao().getTrackById(id)!!,db.trackDao().getTrackById(unavailableTrack)!!)
        )

        val saved=db.saveGeneratedMixAsNewPlaylist(mix)
        val playlists=db.playlistDao().observeAllPlaylists().first()

        assertEquals(1,saved)
        assertEquals(2,playlists.size)
        assertEquals(listOf(existingTrack),db.playlistDao().memberIds(existingPlaylist))
        val generated=playlists.single { it.id != existingPlaylist }
        assertEquals("Backend Mix",generated.name)
        assertEquals(listOf(id),db.playlistDao().memberIds(generated.id))
    }

    @Test fun `connected service failure falls back to explicitly labeled offline rules`() = runBlocking {
        val backend=FakeConnectedProvider(ConnectedPlaylistResult.Unavailable("Neo-int is rate limited (HTTP 429)"))
        val connectedRepo=NeoIntelligenceRepository(db,connectedProvider=backend,hasCloudConsent={true})

        val mix=connectedRepo.generate(PlaylistRequest(prompt="quiet drive",kind="prompt"))

        assertEquals("OFFLINE",mix.badge)
        assertEquals(listOf(id),mix.tracks.map { it.id })
        assertTrue(mix.description.contains("rate limited"))
        assertTrue(mix.description.contains("local fallback, not a backend response"))
        assertFalse(mix.description.contains("Connected Neo-int ·"))
    }

    @Test fun `empty connected result falls back to offline and is not labeled as backend success`() = runBlocking {
        val backend=FakeConnectedProvider(ConnectedPlaylistResult.Success(
            ConnectedPlaylistResponse("Empty Mix","No recommendations.",emptyList())
        ))
        val connectedRepo=NeoIntelligenceRepository(db,connectedProvider=backend,hasCloudConsent={true})

        val mix=connectedRepo.generate(PlaylistRequest(prompt="quiet drive",kind="prompt"))

        assertEquals("OFFLINE",mix.badge)
        assertEquals(listOf(id),mix.tracks.map { it.id })
        assertTrue(mix.description.contains("no usable local track matches"))
        assertTrue(mix.description.contains("local fallback, not a backend response"))
    }

    @Test fun `cloud opt in is required before connected provider can receive library input`() = runBlocking {
        val backend=FakeConnectedProvider(ConnectedPlaylistResult.Success(
            ConnectedPlaylistResponse("Cloud Mix","Should not be used",emptyList())
        ))
        val localRepo=NeoIntelligenceRepository(db,connectedProvider=backend,hasCloudConsent={false})

        val mix=localRepo.generate(PlaylistRequest(prompt="quiet drive",kind="prompt"))

        assertEquals(0,backend.calls)
        assertEquals("OFFLINE",mix.badge)
        assertTrue(mix.description.contains("No track or listening data was sent"))
    }

    @Test fun `connected call cancellation propagates instead of publishing fallback`() = runBlocking {
        val called=CompletableDeferred<Unit>()
        val backend=object: ConnectedPlaylistIntelligenceProvider {
            override val isConfigured=true
            override suspend fun generate(request: PlaylistRequest,input: IntelligenceInput): ConnectedPlaylistResult {
                called.complete(Unit)
                kotlinx.coroutines.awaitCancellation()
            }
        }
        val connectedRepo=NeoIntelligenceRepository(db,connectedProvider=backend,hasCloudConsent={true})
        val job=launch {
            connectedRepo.generate(PlaylistRequest(prompt="quiet drive",kind="prompt"))
        }

        called.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
    @Test fun `stale radio requester cannot consume new session candidates`() = runBlocking {
        for(i in 2..25) db.trackDao().insertTrack(TrackEntity(title="Song $i",artist="A",album="B",contentUri="content://fixture/$i"))
        val old=repo.startRadio("song",id.toString())
        val latest=repo.startRadio("artist","A")
        val before=db.intelligenceDao().activeRadio()!!
        assertNull(repo.extendRadio(old.radioSessionId))
        assertEquals(before,db.intelligenceDao().activeRadio())
        assertNotNull(repo.extendRadio(latest.radioSessionId))
    }

    private class FakeConnectedProvider(
        private val result: ConnectedPlaylistResult,
        private val beforeResult: suspend () -> Unit = {}
    ) : ConnectedPlaylistIntelligenceProvider {
        override val isConfigured=true
        var calls=0
        override suspend fun generate(request: PlaylistRequest,input: IntelligenceInput): ConnectedPlaylistResult {
            calls++
            beforeResult()
            return result
        }
    }

}
