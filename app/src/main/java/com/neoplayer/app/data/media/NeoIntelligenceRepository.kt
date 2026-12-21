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
class NeoIntelligenceRepository(
    private val db: NeoPlayerDatabase,
    private val context: android.content.Context? = null,
    private val connectedProvider: ConnectedPlaylistIntelligenceProvider? = null,
    private val hasCloudConsent: suspend () -> Boolean = { false }
) {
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
            if(previous?.finished == true || (previous != null && previous.listenedMs > snapshot.listenedMs)) return@withTransaction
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
        val merged=cached.toMutableMap()
        changes.forEach { merged[it.trackId]=it }
        return IntelligenceInput(tracks,dao.stats(),merged.values.toList(),now,db.lyricsDao().getAllLyricsOnce())
    }

    suspend fun generate(request: PlaylistRequest, cacheWeekly: Boolean = false, now: Long = System.currentTimeMillis()): NeoGeneratedMix =
        withContext(Dispatchers.IO) {
            val snapshot = generationMutex.withLock { input(now) }
            val connectedAttempt = requestConnected(request, snapshot, cacheWeekly)
            generationMutex.withLock {
                generateFrom(request, snapshot, cacheWeekly, now, connectedAttempt)
            }
        }

    private data class ConnectedAttempt(
        val result: ConnectedPlaylistResult? = null,
        val reason: String? = null,
        val attempted: Boolean = false
    )

    private suspend fun requestConnected(
        request: PlaylistRequest,
        input: IntelligenceInput,
        cacheWeekly: Boolean
    ): ConnectedAttempt {
        if (cacheWeekly || request.kind != "prompt") return ConnectedAttempt()
        val provider = connectedProvider
        if (provider == null || !provider.isConfigured) {
            return ConnectedAttempt(reason = "Connected Neo-int is not configured")
        }
        val consent = try {
            hasCloudConsent()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return ConnectedAttempt(reason = "Cloud consent could not be checked")
        }
        if (!consent) return ConnectedAttempt()
        val result = try {
            provider.generate(request, input)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ConnectedPlaylistResult.Unavailable("Neo-int could not be reached")
        }
        return ConnectedAttempt(result = result, attempted = true)
    }

    private suspend fun generateFrom(
        request: PlaylistRequest,
        input: IntelligenceInput,
        cacheWeekly: Boolean,
        now: Long,
        connectedAttempt: ConnectedAttempt = ConnectedAttempt()
    ): NeoGeneratedMix {
            val startEpoch = epoch()
            val context = if(cacheWeekly) "week:${Math.floorDiv(now,604_800_000L)}" else request.prompt.ifBlank { request.kind + request.mood?.let { ":$it" }.orEmpty() }
            val previous = if(cacheWeekly) dao.latest(request.kind,context) else null
            var fallbackReason = connectedAttempt.reason
            val connected = if (previous == null && !cacheWeekly && request.kind == "prompt") {
                when (val result = connectedAttempt.result) {
                    is ConnectedPlaylistResult.Success ->
                        mapConnectedResponse(result.playlist, request, input)
                            ?: run {
                                fallbackReason = "Neo-int returned no usable local track matches"
                                null
                            }
                    is ConnectedPlaylistResult.Unavailable -> {
                        fallbackReason = result.reason
                        null
                    }
                    null -> null
                }
            } else null
            val ranked = if(previous != null) {
                val byId = input.tracks.associateBy { it.id }
                val reasons = JSONObject(previous.explanationsJson)
                val ids = decodeIds(previous.trackIdsJson)
                ids.mapNotNull { id -> byId[id]?.let { t -> ExplainedTrack(t,0.0,
                    reasons.optJSONArray(id.toString())?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()) } }
            } else if (connected != null) {
                connected.tracks.map { track ->
                    val reasons = connected.explanations[track.id].orEmpty()
                    ExplainedTrack(track, 0.0, reasons)
                }
            } else {
                withContext(Dispatchers.Default) { OfflineNeoIntelligence.generate(request,input) }
            }
            val situation = SituationPlaylist.intents.firstOrNull { it.id == request.situation }
            val title = connected?.title ?: situation?.title ?: when(request.kind) { "discovery" -> if(cacheWeekly) "Weekly Local Discovery" else "Local Discovery"; "forgotten" -> "Forgotten Gems"; "radio" -> "Neo Local Radio"; "prompt" -> "Your Offline Playlist"; else -> request.mood?.let { "${it.replaceFirstChar(Char::titlecase)} Mix" } ?: "Recommended for You" }
            val connectedMix = connected != null
            val description = connected?.description ?: if(request.issues.isNotEmpty()) request.issues.joinToString(". ") else
                listOfNotNull(
                    fallbackReason?.let { "$it; offline rules were used instead." },
                    situation?.description,
                    "Offline rules using favourites, measured listening and local metadata. Themes are inferred, not verified song meanings.",
                    if (cacheWeekly) "Weekly cached order; inaccessible tracks omitted." else "No cloud response was used."
                ).joinToString("\n")
            val explanations = connected?.explanations ?: ranked.associate { it.track.id to it.reasons }
            if(previous == null && (request.issues.isEmpty() || connectedMix) && epoch() == startEpoch && (!cacheWeekly || input.tracks.isNotEmpty())) {
                val reasons = JSONObject(); explanations.forEach { (id,why) -> reasons.put(id.toString(),JSONArray(why)) }
                val last = dao.latest(request.kind,context)
                val idsJson = encodeIds(ranked.map { it.track.id })
                val whyJson = reasons.toString()
                if(request.kind == "prompt" || last == null || last.trackIdsJson != idsJson || last.explanationsJson != whyJson) {
                dao.saveRun(GenerationRunEntity(UUID.randomUUID().toString(),request.kind,context,now,
                    if (connectedMix) "neo-int:/api/playlists/generate" else OfflineNeoIntelligence.VERSION,
                    "tracks=${input.tracks.size};stats=${input.stats.sumOf { it.plays+it.skips }};epoch=${epoch()}",
                    idsJson,whyJson,description))
                dao.pruneRuns()
                }
            }
            val source = if (connectedMix) "NEO-INT" else "OFFLINE"
            val sourceDescription = if (connectedMix) {
                "$description\nGenerated by connected Neo-int."
            } else {
                val privacyNote = if (connectedAttempt.attempted) {
                    "The connected request failed; these results are local fallback, not a backend response."
                } else {
                    "No track or listening data was sent."
                }
                "$description\nGenerated by offline rules · $privacyNote"
            }
            val mixId = if (connectedMix) "neo_int_${UUID.randomUUID()}" else "neo_${request.kind}_${request.mood.orEmpty()}"
            return NeoGeneratedMix(mixId,
                title,source,sourceDescription,request.mood ?: "Local",ranked.map { it.track },explanations)
    }

    private suspend fun mapConnectedResponse(
        response: ConnectedPlaylistResponse,
        request: PlaylistRequest,
        input: IntelligenceInput
    ): NeoGeneratedMix? {
        val submitted = OfflineNeoIntelligence.generate(
            request.copy(issues = emptyList(), limit = 80),
            input
        ).map { it.track }.distinctBy { it.id }
        val submittedById = submitted.associateBy { it.id.toString() }
        val currentlyAvailable = db.trackDao().getAllTracksOnce()
            .filter { it.id > 0L && it.contentUri.isNotBlank() && it.availability == "AVAILABLE" && !it.isExcluded }
            .associateBy { it.id }
        val seen = mutableSetOf<Long>()
        val availableRecommendations = response.recommendations.mapNotNull { recommendation ->
            val submittedTrack = submittedById[recommendation.trackId] ?: return@mapNotNull null
            val track = currentlyAvailable[submittedTrack.id] ?: return@mapNotNull null
            if (track.id <= 0L || track.contentUri.isBlank() || track.availability != "AVAILABLE" ||
                track.isExcluded || !seen.add(track.id)
            ) return@mapNotNull null
            track to listOf(recommendation.transitionReason, "Neo-int match score ${recommendation.matchScore}")
        }
        val mapped = availableRecommendations.take(request.limit.coerceIn(1, 20))
        if (mapped.isEmpty() || response.title.isBlank() || response.description.isBlank()) return null
        return NeoGeneratedMix(
            id = "neo_int_${UUID.randomUUID()}",
            title = response.title,
            badge = "NEO-INT",
            description = buildString {
                append(response.description)
                val omitted = response.recommendations.size - availableRecommendations.size
                if (omitted > 0) append("\n$omitted returned suggestion(s) were unavailable in the submitted library and were omitted.")
            },
            moodCategory = request.mood ?: "Prompt",
            tracks = mapped.map { it.first },
            explanations = mapped.associate { (track, reasons) -> track.id to reasons }
        )
    }

    suspend fun explain(id: Long): String = withContext(Dispatchers.IO) {
        val input = input(System.currentTimeMillis())
        OfflineNeoIntelligence.generate(PlaylistRequest(limit=1,candidateIds=setOf(id)),input).firstOrNull()?.reasons?.joinToString(" · ")
            ?: "Unavailable or excluded songs are not recommended."
    }

    suspend fun mixes(): List<NeoGeneratedMix> = withContext(Dispatchers.IO) { generationMutex.withLock {
        val now = System.currentTimeMillis()
        val snapshot = input(now)
        val requests = listOf(PlaylistRequest(kind="recommendations"),PlaylistRequest(kind="discovery"),PlaylistRequest(kind="forgotten")) +
            listOf("calm","focus","energetic","happy","sad","romantic","party").map { PlaylistRequest(kind="mood",mood=it) }
        requests.map { generateFrom(it,snapshot,it.kind == "discovery",now) }.filter { it.tracks.isNotEmpty() }
    } }

    suspend fun startRadio(kind: String, seed: String): NeoGeneratedMix = withContext(Dispatchers.IO) { radioMutex.withLock {
        dao.stopRadios()
        dao.pruneRadios()
        val session = RadioSessionEntity(UUID.randomUUID().toString(),kind,seed,"[]",true,System.currentTimeMillis())
        dao.saveRadio(session)
        radioBatch(session,20)
    } }
    suspend fun extendRadio(expectedSessionId: String? = null): NeoGeneratedMix? = withContext(Dispatchers.IO) { radioMutex.withLock {
        dao.activeRadio()?.takeIf { expectedSessionId == null || it.id == expectedSessionId }?.let { radioBatch(it,15) }
    } }
    suspend fun stopRadio() = radioMutex.withLock { dao.stopRadios() }
    private suspend fun radioBatch(session: RadioSessionEntity, limit: Int): NeoGeneratedMix {
        val tracks = db.trackDao().getAllTracksOnce().filter { it.availability == "AVAILABLE" && !it.isExcluded }
        val seeds = when(session.kind) {
            "artist" -> tracks.filter { it.artist.equals(session.seed,true) }.map { it.id }.toSet()
            "album" -> tracks.filter { "${it.artist}\u001f${it.album}" == session.seed }.map { it.id }.toSet()
            else -> tracks.filter { it.id == session.seed.toLongOrNull() }.map { it.id }.toSet()
        }
        val seen = decodeIds(session.seenIdsJson)
        val mix = generate(PlaylistRequest(kind="radio",seedIds=seeds,exclude=seen.toSet(),limit=limit,prompt="${session.kind}:${session.seed}",
            issues=if(seeds.isEmpty()) listOf("Radio seed is unavailable or excluded") else emptyList()))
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
