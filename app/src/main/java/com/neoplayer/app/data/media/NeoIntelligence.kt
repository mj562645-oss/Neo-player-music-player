package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.ListeningStatsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.TrackFeatureEntity
import java.util.Locale
import kotlin.math.ln

/** Offline providers return existing library IDs; connected generation is an optional adapter. */
interface PlaylistIntelligenceProvider {
    val providerLabel: String
    fun generate(request: PlaylistRequest, input: IntelligenceInput): List<ExplainedTrack>
}

interface ConnectedPlaylistIntelligenceProvider {
    val isConfigured: Boolean
    suspend fun generate(request: PlaylistRequest, input: IntelligenceInput): ConnectedPlaylistResult
}

sealed interface ConnectedPlaylistResult {
    data class Success(val playlist: ConnectedPlaylistResponse) : ConnectedPlaylistResult
    data class Unavailable(val reason: String) : ConnectedPlaylistResult
}

data class ConnectedPlaylistResponse(
    val title: String,
    val description: String,
    val recommendations: List<ConnectedTrackRecommendation>
)

data class ConnectedTrackRecommendation(
    val trackId: String,
    val matchScore: Int,
    val transitionReason: String
)

sealed interface ConnectedTaggingResult {
    data class Success(val suggestion: ConnectedTaggingSuggestion) : ConnectedTaggingResult
    data class Unavailable(val reason: String) : ConnectedTaggingResult
}

data class ConnectedTaggingSuggestion(
    val title: String,
    val artist: String,
    val featuredArtists: List<String>,
    val albumArtist: String,
    val album: String,
    val releaseType: String,
    val genre: String,
    val subgenre: String,
    val year: Int,
    val trackNumber: Int,
    val versionType: String,
    val explicitStatus: String,
    val isrc: String,
    val mood: String,
    val coverArtUrl: String?,
    val titleVerified: Boolean,
    val artistVerified: Boolean,
    val albumVerified: Boolean,
    val genreVerified: Boolean,
    val yearVerified: Boolean,
    val trackNumberVerified: Boolean,
    val overallConfidence: Int,
    val filenameSignal: Int,
    val metadataSignal: Int,
    val databaseSignal: Int,
    val acousticSignal: Int,
    val reasoning: List<String>,
    val duplicateWarning: String,
    val musicBrainzStatus: String,
    val musicBrainzQuery: String
)

data class PlaylistRequest(
    val prompt: String = "", val kind: String = "recommendations", val seedIds: Set<Long> = emptySet(),
    val artist: String? = null, val album: String? = null, val genre: String? = null,
    val mood: String? = null, val minTempo: Double? = null, val maxTempo: Double? = null,
    val minEnergy: Double? = null, val maxEnergy: Double? = null,
    val limit: Int = 30, val exclude: Set<Long> = emptySet(), val favouritesOnly: Boolean = false,
    val issues: List<String> = emptyList(), val candidateIds: Set<Long>? = null, val situation: String? = null
)
data class IntelligenceInput(val tracks: List<TrackEntity>, val stats: List<ListeningStatsEntity>,
    val features: List<TrackFeatureEntity>, val now: Long = System.currentTimeMillis(),
    val lyrics: List<com.neoplayer.app.data.local.LyricsEntity> = emptyList())
data class ExplainedTrack(val track: TrackEntity, val score: Double, val reasons: List<String>)

object LocalPlaylistParser {
    const val HELP = "Offline filters: artist:Name; album:Title; genre:Jazz; mood:calm; bpm:90-120; energy:0.2-0.6; limit:20. Try heartbreak and moving on, rainy late-night drive, confident workout or Sunday morning. Also favourites, forgotten, discovery, focus, sad, happy, romantic, party. Situation matches use cached lyrics and title/tags; themes are inferred, not verified meanings. Live Apple/Last.fm/MusicBrainz and streaming candidates are not connected to this builder. Missing audio features are never guessed. Optional connected Neo-int previews require an HTTPS endpoint and explicit consent; offline recommendations remain available."
    fun parse(raw: String): PlaylistRequest {
        val text = raw.trim().take(500)
        var rest = text
        val issues = mutableListOf<String>()
        val fields = linkedMapOf<String,String>()
        Regex("(?i)(artist|album|genre|mood|bpm|energy|limit):\\s*(\"[^\"]*\"|[^;]+)(?:;|$)").findAll(text).forEach {
            fields[it.groupValues[1].lowercase(Locale.ROOT)] = it.groupValues[2].trim().trim('"')
            rest = rest.replace(it.value, " ")
        }
        fun range(key: String, max: Double): Pair<Double?,Double?> {
            val v = fields[key] ?: return null to null
            val parts = v.split('-').map { it.trim().toDoubleOrNull() }
            if (parts.size != 2 || parts.any { it == null || !it.isFinite() || it < 0 || it > max } || parts[0]!! > parts[1]!!) {
                issues += "Invalid $key range: use minimum-maximum"; return null to null
            }
            return parts[0] to parts[1]
        }
        val bpm = range("bpm",400.0); val energy = range("energy",1.0)
        val known = mapOf("workout" to "energetic", "hype" to "energetic", "focus" to "focus", "chill" to "calm",
            "calm" to "calm", "sad" to "sad", "happy" to "happy", "romantic" to "romantic", "party" to "party", "sleep" to "calm")
        val lower = rest.lowercase(Locale.ROOT)
        val situation = SituationPlaylist.intent(lower)
        val mood = fields["mood"]?.lowercase(Locale.ROOT) ?: known.entries.firstOrNull { Regex("\\b${it.key}\\b").containsMatchIn(lower) }?.value
        val kind = when { Regex("\\bforgotten\\b").containsMatchIn(lower) -> "forgotten"; Regex("\\bdiscovery\\b").containsMatchIn(lower) -> "discovery"; else -> "prompt" }
        val leftovers = lower.replace(Regex("\\b(workout|hype|focus|chill|calm|sad|happy|romantic|party|sleep|forgotten|discovery|favourites|favorites|songs|tracks|playlist|make|me|a|for|please|and|some|music)\\b")," ").trim()
        if (leftovers.isNotBlank() && situation == null) issues += "Not understood: $leftovers. Use explicit artist:, album: or genre: filters."
        val limit = fields["limit"]?.toIntOrNull()
        if (fields.containsKey("limit") && (limit == null || limit !in 1..100)) issues += "Limit must be 1–100"
        if (text.isBlank()) issues += "Describe a playlist first"
        return PlaylistRequest(text,kind,artist=fields["artist"],album=fields["album"],genre=fields["genre"],mood=if (situation == null || fields.containsKey("mood")) mood else null,
            minTempo=bpm.first,maxTempo=bpm.second,minEnergy=energy.first,maxEnergy=energy.second,
            limit=(limit ?: 30).coerceIn(1,100),favouritesOnly=lower.contains("favourites") || lower.contains("favorites"),issues=issues,situation=situation?.id)
    }
}

object OfflineNeoIntelligence : PlaylistIntelligenceProvider {
    override val providerLabel = "Neo offline rules · no cloud model"
    const val VERSION = "neo-local-v1"
    fun mood(track: TrackEntity): String {
        fun detect(text: String): String = when {
            listOf("workout","hype","energetic","metal","punk").any(text::contains) -> "energetic"
            listOf("focus","classical","soundtrack").any(text::contains) -> "focus"
            listOf("chill","calm","ambient","lo-fi").any(text::contains) -> "calm"
            listOf("sad","melanchol").any(text::contains) -> "sad"
            listOf("romantic","romance","r&b").any(text::contains) -> "romantic"
            listOf("happy","feel good","funk").any(text::contains) -> "happy"
            listOf("party","dance","disco").any(text::contains) -> "party"
            else -> ""
        }
        val explicit = detect(track.moodTag.substringBefore('·').trim().lowercase(Locale.ROOT))
        return explicit.ifBlank { detect("${track.situationTag} ${track.genre}".lowercase(Locale.ROOT)) }
    }
    override fun generate(request: PlaylistRequest, input: IntelligenceInput): List<ExplainedTrack> {
        if (request.issues.isNotEmpty()) return emptyList()
        val stats = input.stats.associateBy { it.trackId }; val features = input.features.associateBy { it.trackId }
        val accessible = input.tracks.filter { it.id > 0 && it.contentUri.isNotBlank() && it.availability == "AVAILABLE" && !it.isExcluded }.distinctBy { it.id }
        val situation = SituationPlaylist.intents.firstOrNull { it.id == request.situation }
        val lyrics = input.lyrics.associateBy { it.trackId }
        val situationEvidence = if (situation == null) emptyMap() else accessible.associate { it.id to SituationPlaylist.evidence(situation, it, lyrics[it.id]) }
        val seeds = accessible.filter { it.id in request.seedIds }
        val artists = mutableMapOf<String,Double>(); val genres = mutableMapOf<String,Double>()
        accessible.forEach { t ->
            val s = stats[t.id]; val weight = (if(t.isFavourite) 3.0 else 0.0) + (s?.let { it.completions + it.replays * 1.5 - it.skips * 0.5 } ?: 0.0)
            artists[t.artist.lowercase(Locale.ROOT)] = (artists[t.artist.lowercase(Locale.ROOT)] ?: 0.0) + weight.coerceAtLeast(0.0)
            if(t.genre.isNotBlank()) genres[t.genre.lowercase(Locale.ROOT)] = (genres[t.genre.lowercase(Locale.ROOT)] ?: 0.0) + weight.coerceAtLeast(0.0)
        }
        val ranked = accessible.asSequence().filter { t ->
            val f = features[t.id]; val s = stats[t.id]
            (situation == null || (situationEvidence[t.id]?.score ?: 0.0) > 0.0) && t.id !in request.exclude && (request.candidateIds == null || t.id in request.candidateIds) && (!request.favouritesOnly || t.isFavourite) &&
                (request.artist == null || t.artist.contains(request.artist,true)) &&
                (request.album == null || t.album.contains(request.album,true)) &&
                (request.genre == null || t.genre.contains(request.genre,true)) &&
                (request.mood == null || (f?.mood?.ifBlank { mood(t) } ?: mood(t)) == request.mood) &&
                (request.minTempo == null || f?.tempoBpm?.let { it >= request.minTempo } == true) &&
                (request.maxTempo == null || f?.tempoBpm?.let { it <= request.maxTempo } == true) &&
                (request.minEnergy == null || f?.energy?.let { it >= request.minEnergy } == true) &&
                (request.maxEnergy == null || f?.energy?.let { it <= request.maxEnergy } == true) &&
                (request.kind != "forgotten" || ((t.isFavourite || t.playCount > 0 || (s?.plays ?: 0) > 0) &&
                    maxOf(t.lastPlayedAt,s?.lastPlayedAt ?: 0) < input.now - 30L*86_400_000))
        }.map { t ->
            val s = stats[t.id]; val f = features[t.id]; val why = mutableListOf<String>(); var score = 0.0
            situationEvidence[t.id]?.let { score += it.score; why += it.reasons }
            if(t.isFavourite) { score += 5; why += "You marked this favourite" }
            if(s != null) {
                score += ln(1.0+s.completions)*4 + ln(1.0+s.replays)*3
                if(s.completions > 0) why += "${s.completions} measured completions"
                if(s.replays > 0) why += "${s.replays} recent replays"
                val penalty = s.skips.toDouble()/(s.plays+s.skips+1)*6
                score -= penalty
                if(s.lastSkippedAt > input.now - 7L*86_400_000 && s.lastSkippedAt > s.lastPlayedAt) score -= 4
                if(s.skips > 0) why += "Skip feedback lowers rank"
            }
            val a = artists[t.artist.lowercase(Locale.ROOT)] ?: 0.0; val g = genres[t.genre.lowercase(Locale.ROOT)] ?: 0.0
            if(a > 0) { score += ln(1+a)*2; why += "Artist related to your favourites/listening" }
            if(g > 0) { score += ln(1+g); why += "Genre related to your favourites/listening" }
            val seed = seeds.firstOrNull { it.artist.equals(t.artist,true) || (it.genre.isNotBlank() && it.genre.equals(t.genre,true)) || (it.album.isNotBlank() && it.album.equals(t.album,true) && it.artist.equals(t.artist,true)) }
            if(seed != null) { score += if(seed.artist.equals(t.artist,true)) 8 else 4; why += "Related locally to ${seed.title}" }
            if(request.kind == "discovery") {
                val plays = s?.plays ?: t.playCount
                score += if(plays == 0) 6.0 else 3.0/(plays+1)
                why += if(plays == 0) "Unplayed local discovery" else "Less-played local discovery"
            }
            if(request.kind == "forgotten") { score += 3; why += "Not played for at least 30 days" }
            if(request.mood != null) why += "${request.mood} · ${f?.provenance ?: "metadata cue, not audio analysis"}"
            if(request.minTempo != null || request.maxTempo != null) why += "${f?.tempoBpm} BPM · ${f?.provenance}"
            if(request.minEnergy != null || request.maxEnergy != null) why += "Energy ${f?.energy} · ${f?.provenance}"
            if(why.isEmpty()) why += "Accessible local track; limited preference evidence"
            ExplainedTrack(t,score,why)
        }.sortedWith(compareByDescending<ExplainedTrack> { it.score }.thenBy { it.track.id }).toList()
        // Greedy diversity, deterministic and bounded; no shuffle or invented tracks.
        val selected = mutableListOf<ExplainedTrack>(); val remaining = ranked.toMutableList(); val counts = mutableMapOf<String,Int>()
        repeat(minOf(request.limit.coerceIn(1,100),remaining.size)) {
            val best = remaining.maxWithOrNull(compareBy<ExplainedTrack> { it.score - (counts[it.track.artist] ?: 0)*2.5 }.thenByDescending { it.track.id }) ?: return@repeat
            selected += best; remaining.remove(best); counts[best.track.artist] = (counts[best.track.artist] ?: 0)+1
        }
        if(request.kind == "radio" && request.seedIds.size == 1) {
            val seed = ranked.firstOrNull { it.track.id in request.seedIds }
            if(seed != null) return (listOf(seed.copy(reasons=listOf("You chose this song as the radio seed")+seed.reasons)) + selected.filter { it.track.id != seed.track.id }).take(request.limit.coerceIn(1,100))
        }
        return selected
    }
}
