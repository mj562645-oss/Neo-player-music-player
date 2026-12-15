package com.neoplayer.app.data.media

import androidx.room.withTransaction
import com.neoplayer.app.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Single Room-backed owner. Pure ranking runs off main; writes share Room's transaction boundary. */
class NeoIntelligenceRepository(private val db: NeoPlayerDatabase, private val context: android.content.Context? = null) {
    private val dao = db.intelligenceDao()
    private val generationMutex = Mutex()
    private val radioMutex = Mutex()
    suspend fun epoch(): Long = dao.epoch() ?: 0

    suspend fun record(snapshot: MeasuredSessionEntity) = withContext(Dispatchers.IO) {
        if(snapshot.qualified && context != null && dao.session(snapshot.token)?.qualified != true) {
            db.trackDao().getTrackById(snapshot.trackId)?.let { track ->
                val cached = dao.feature(track.id)
                if(track.availability == "AVAILABLE" && !track.isExcluded &&
                    (cached == null || cached.signature != signature(track) || !cached.provenance.startsWith("local ID3"))) {
                    val bpm = LocalTempoTags.read(context,track)
                    dao.saveFeatures(listOf(TrackFeatureEntity(track.id,signature(track),tempoBpm=bpm,
                        mood=OfflineNeoIntelligence.mood(track),provenance=if(bpm != null) "local ID3 TBPM tag; mood metadata cue; energy unknown" else "local ID3 checked; no BPM tag; metadata mood cue; energy unknown",updatedAt=snapshot.updatedAt)))
                }
            }
        }
        db.withTransaction {
            if(snapshot.epoch != epoch()) return@withTransaction
            val previous = dao.session(snapshot.token)
            if(previous?.finished == true || (previous != null && previous.updatedAt > snapshot.updatedAt)) return@withTransaction
            val track = db.trackDao().getTrackById(snapshot.trackId) ?: return@withTransaction
            val old = dao.stat(track.id) ?: ListeningStatsEntity(track.id)
            fun added(value: Boolean, oldValue: Boolean?) = if(value && oldValue != true) 1 else 0
            val play = added(snapshot.qualified,previous?.qualified)
            val skip = added(snapshot.skipped,previous?.skipped)
            dao.saveStats(old.copy(plays=old.plays+play,completions=old.completions+added(snapshot.completed,previous?.completed),
                skips=old.skips+skip,replays=old.replays+added(snapshot.replay,previous?.replay),
                listenedMs=old.listenedMs+(snapshot.listenedMs-(previous?.listenedMs ?: 0)).coerceAtLeast(0),
                lastPlayedAt=if(play>0) snapshot.startedAt else old.lastPlayedAt,
                lastSkippedAt=if(skip>0) snapshot.updatedAt else old.lastSkippedAt))
            var historyId = previous?.historyId ?: 0
            if(play>0) {
                db.trackDao().recordPlay(track.id,snapshot.startedAt)
                historyId = db.listeningHistoryDao().insertEvent(ListeningHistoryEntity(trackId=track.id,trackTitle=track.title,
                    artistName=track.artist,albumName=track.album,genre=track.genre,artworkUri=track.artworkUri,
                    durationListenedMs=snapshot.listenedMs,playedAt=snapshot.startedAt))
            } else if(historyId>0) db.listeningHistoryDao().updateMeasuredDuration(historyId,snapshot.listenedMs)
            dao.saveSession(snapshot.copy(historyId=historyId))
            if(snapshot.finished) dao.pruneSessions(snapshot.updatedAt-90L*86_400_000)
        }
    }

    suspend fun clearLearning() = withContext(Dispatchers.IO) { radioMutex.withLock { generationMutex.withLock {
        db.withTransaction {
            dao.saveState(IntelligenceStateEntity(epoch=epoch()+1))
            dao.clearStats(); dao.clearSessions(); dao.clearRuns(); dao.clearRadios()
            db.listeningHistoryDao().clearHistory(); db.trackDao().resetPlayCounters()
        }
    } } }

    private suspend fun input(now: Long): IntelligenceInput {
        val tracks = db.trackDao().getAllTracksOnce().filter { it.availability == "AVAILABLE" && !it.isExcluded }
        val cached = dao.features().associateBy { it.trackId }
        val changes = tracks.mapNotNull { t ->
            val signature = signature(t)
            if(cached[t.id]?.signature == signature) null else TrackFeatureEntity(t.id,signature,
                mood=OfflineNeoIntelligence.mood(t),updatedAt=now)
        }
        if(changes.isNotEmpty()) dao.saveFeatures(changes)
        return IntelligenceInput(tracks,dao.stats(),dao.features(),now)
    }

    suspend fun generate(request: PlaylistRequest, cacheWeekly: Boolean = false, now: Long = System.currentTimeMillis()): NeoGeneratedMix =
        withContext(Dispatchers.IO) { generationMutex.withLock {
            val startEpoch = epoch()
            val input = input(now)
            val context = if(cacheWeekly) "week:${Math.floorDiv(now,604_800_000L)}" else request.prompt.ifBlank { request.kind + request.mood?.let { ":$it" }.orEmpty() }
            val previous = if(cacheWeekly) dao.latest(request.kind,context) else null
            val ranked = if(previous != null) {
                val byId = input.tracks.associateBy { it.id }
                val reasons = JSONObject(previous.explanationsJson)
                val ids = decodeIds(previous.trackIdsJson)
                ids.mapNotNull { id -> byId[id]?.let { t -> ExplainedTrack(t,0.0,
                    reasons.optJSONArray(id.toString())?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()) } }
            } else OfflineNeoIntelligence.generate(request,input)
            val title = when(request.kind) { "discovery" -> if(cacheWeekly) "Weekly Local Discovery" else "Local Discovery"; "forgotten" -> "Forgotten Gems"; "radio" -> "Neo Local Radio"; "prompt" -> "Your Offline Playlist"; else -> request.mood?.let { "${it.replaceFirstChar(Char::titlecase)} Mix" } ?: "Recommended for You" }
            val description = if(request.issues.isNotEmpty()) request.issues.joinToString(". ") else
                "Offline rules using favourites, measured listening and local metadata. ${if(cacheWeekly) "Weekly cached order; inaccessible tracks omitted." else "No cloud model or invented tracks."}"
            val explanations = ranked.associate { it.track.id to it.reasons }
            if(previous == null && request.issues.isEmpty() && epoch() == startEpoch && (!cacheWeekly || input.tracks.isNotEmpty())) {
                val reasons = JSONObject(); explanations.forEach { (id,why) -> reasons.put(id.toString(),JSONArray(why)) }
                dao.saveRun(GenerationRunEntity(UUID.randomUUID().toString(),request.kind,context,now,OfflineNeoIntelligence.VERSION,
                    "tracks=${input.tracks.size};stats=${input.stats.sumOf { it.plays+it.skips }};epoch=${epoch()}",
                    encodeIds(ranked.map { it.track.id }),reasons.toString(),description))
                dao.pruneRuns()
            }
            NeoGeneratedMix("neo_${request.kind}_${request.mood.orEmpty()}",title,"OFFLINE",description,request.mood ?: "Local",ranked.map { it.track },explanations)
        } }

    suspend fun explain(id: Long): String = withContext(Dispatchers.IO) {
        val input = input(System.currentTimeMillis())
        val only = input.copy(tracks=input.tracks.filter { it.id == id })
        OfflineNeoIntelligence.generate(PlaylistRequest(limit=1),only).firstOrNull()?.reasons?.joinToString(" · ")
            ?: "Unavailable or excluded songs are not recommended."
    }

    suspend fun mixes(): List<NeoGeneratedMix> {
        val result = mutableListOf(generate(PlaylistRequest(kind="recommendations")),generate(PlaylistRequest(kind="discovery"),true),generate(PlaylistRequest(kind="forgotten")))
        for(mood in listOf("calm","focus","energetic","happy","sad","romantic","party")) result += generate(PlaylistRequest(kind="mood",mood=mood))
        return result.filter { it.tracks.isNotEmpty() }
    }

    suspend fun startRadio(kind: String, seed: String): NeoGeneratedMix = withContext(Dispatchers.IO) { radioMutex.withLock {
        dao.stopRadios()
        dao.pruneRadios()
        val session = RadioSessionEntity(UUID.randomUUID().toString(),kind,seed,"[]",true,System.currentTimeMillis())
        dao.saveRadio(session)
        radioBatch(session,20)
    } }
    suspend fun extendRadio(): NeoGeneratedMix? = withContext(Dispatchers.IO) { radioMutex.withLock { dao.activeRadio()?.let { radioBatch(it,15) } } }
    suspend fun stopRadio() = radioMutex.withLock { dao.stopRadios() }
    private suspend fun radioBatch(session: RadioSessionEntity, limit: Int): NeoGeneratedMix {
        val tracks = db.trackDao().getAllTracksOnce().filter { it.availability == "AVAILABLE" && !it.isExcluded }
        val seeds = when(session.kind) {
            "artist" -> tracks.filter { it.artist.equals(session.seed,true) }.map { it.id }.toSet()
            "album" -> tracks.filter { "${it.artist}\u001f${it.album}" == session.seed }.map { it.id }.toSet()
            else -> tracks.filter { it.id == session.seed.toLongOrNull() }.map { it.id }.toSet()
        }
        val seen = decodeIds(session.seenIdsJson)
        var mix = generate(PlaylistRequest(kind="radio",seedIds=seeds,exclude=seen.toSet(),limit=limit,prompt="${session.kind}:${session.seed}",
            issues=if(seeds.isEmpty()) listOf("Radio seed is unavailable or excluded") else emptyList()))
        if(session.kind == "song" && seen.isEmpty()) {
            val seed = tracks.firstOrNull { it.id in seeds }
            if(seed != null) mix = mix.copy(tracks=(listOf(seed)+mix.tracks.filter { it.id != seed.id }).take(limit),
                explanations=mix.explanations + (seed.id to listOf("You chose this song as the radio seed")))
        }
        // Bounded persistent no-repeat window; exhausted library ends rather than inventing results.
        dao.saveRadio(session.copy(seenIdsJson=encodeIds((seen+mix.tracks.map { it.id }).takeLast(5000)),updatedAt=System.currentTimeMillis(),active=mix.tracks.isNotEmpty()))
        return mix.copy(radioSessionId=session.id)
    }
    companion object {
        fun signature(t: TrackEntity) = "${t.contentUri}|${t.dateModifiedSeconds}|${t.sizeBytes}|${t.audioFingerprint}|${t.mediaGeneration}|${t.genre}|${t.moodTag}|${t.situationTag}"
        fun encodeIds(ids: List<Long>) = JSONArray(ids).toString()
        fun decodeIds(json: String): List<Long> = runCatching { val a=JSONArray(json); (0 until a.length()).map { a.getLong(it) } }.getOrDefault(emptyList())
    }
}
