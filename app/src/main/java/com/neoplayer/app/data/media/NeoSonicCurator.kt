package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import java.net.URLDecoder
import java.util.Calendar
import java.util.Locale

enum class NeoVibeProfile(
    val id: String,
    val moodLabel: String,
    val situationLabel: String,
    val playlistTitle: String,
    val neoSubtitle: String
) {
    SAD_VIBES(
        id = "sad_vibes",
        moodLabel = "Sad Vibes",
        situationLabel = "In your feelings · Rainy window, heartbreak & 2 AM thoughts",
        playlistTitle = "Sad Vibes Mix",
        neoSubtitle = "Made for you by Neo · Emotional lyrics, heartbreak & late-night reflection"
    ),
    LATE_NIGHT_DRIVE(
        id = "late_night",
        moodLabel = "Late Night Drive",
        situationLabel = "After midnight · Neon highways, city lights & smooth cruising",
        playlistTitle = "Late Night Drive",
        neoSubtitle = "Made for you by Neo · Nocturnal grooves for empty roads & midnight thoughts"
    ),
    CHILL_UNWIND(
        id = "chill",
        moodLabel = "Chill & Unwind",
        situationLabel = "Slow Sunday · Sunset, coffee & effortless calm",
        playlistTitle = "Chill & Unwind Mix",
        neoSubtitle = "Made for you by Neo · Mellow rhythms to decompress & breathe"
    ),
    WORKOUT_HYPE(
        id = "workout",
        moodLabel = "Workout & Hype",
        situationLabel = "High adrenaline · Gym PRs, running & unstoppable energy",
        playlistTitle = "Hype & Workout Mix",
        neoSubtitle = "Made for you by Neo · High-BPM anthems for gym, hustle & peak energy"
    ),
    DEEP_FOCUS(
        id = "focus",
        moodLabel = "Deep Focus",
        situationLabel = "Flow state · Coding, studying & zero-distraction clarity",
        playlistTitle = "Deep Focus Session",
        neoSubtitle = "Made for you by Neo · Steady atmospheric cuts for study & deep work"
    ),
    FEEL_GOOD(
        id = "feel_good",
        moodLabel = "Feel-Good Vibes",
        situationLabel = "Golden hour · Windows down, sunshine & main-character mood",
        playlistTitle = "Feel-Good Sunshine",
        neoSubtitle = "Made for you by Neo · Uplifting hooks & bright daytime energy"
    ),
    PARTY_TURN_UP(
        id = "party",
        moodLabel = "Party & Turn Up",
        situationLabel = "Weekend pregame · Dancefloor, friends & bass-heavy heat",
        playlistTitle = "Weekend Turn Up",
        neoSubtitle = "Made for you by Neo · Club-ready bangers & crowd favourites"
    ),
    ROMANCE_RNB(
        id = "romance",
        moodLabel = "Romantic & Slow Jams",
        situationLabel = "Candlelight · Smooth R&B vocals, warmth & intimacy",
        playlistTitle = "Velvet Slow Jams",
        neoSubtitle = "Made for you by Neo · Silky R&B, soul & intimate vibes"
    )
}

data class VibeClassification(
    val primaryVibe: NeoVibeProfile,
    val secondaryVibe: NeoVibeProfile?,
    val moodTag: String,
    val situationTag: String,
    val confidenceReason: String
)

data class NeoGeneratedMix(
    val id: String,
    val title: String,
    val badge: String,
    val description: String,
    val moodCategory: String,
    val tracks: List<TrackEntity>
)

data class M3uEntry(
    val rawPath: String,
    val extInfTitle: String? = null,
    val durationSec: Int = -1
)

data class ParsedM3u(
    val playlistTitle: String?,
    val entries: List<M3uEntry>
)

object NeoSonicCurator {

    private val sadWords = setOf(
        "cry", "crying", "tears", "broken", "heartbreak", "lonely", "alone", "miss you",
        "hurt", "pain", "goodbye", "farewell", "sorrow", "sad", "empty", "bleed", "regret",
        "ghost", "lost", "dying", "fade", "scars", "cold", "shattered", "leave me", "without you"
    )

    private val lateNightWords = setOf(
        "midnight", "night", "2am", "3am", "4am", "moon", "neon", "drive", "highway",
        "city lights", "dark", "insomnia", "shadows", "after hours", "late", "stars", "nocturnal"
    )

    private val hypeWords = setOf(
        "grind", "hustle", "money", "power", "win", "champion", "beast", "fire", "rage",
        "run", "jump", "go hard", "flex", "boss", "energy", "unstoppable", "riot", "loud", "lit"
    )

    private val partyWords = setOf(
        "party", "club", "dance", "tonight", "dj", "shots", "bottles", "bounce", "shake",
        "vibe", "weekend", "turn up", "celebrate", "floor", "rave", "afrobeats", "amapiano"
    )

    private val romanceWords = setOf(
        "love", "kiss", "touch", "body", "baby", "darling", "forever", "hold me", "heart",
        "sweet", "desire", "passion", "yours", "honey", "close to you", "soulmate"
    )

    private val chillWords = setOf(
        "chill", "breeze", "ocean", "waves", "sunday", "coffee", "peace", "calm", "slow",
        "sunset", "clouds", "dream", "float", "easy", "relax", "lofi", "lo-fi", "acoustic"
    )

    private val feelGoodWords = setOf(
        "sunshine", "happy", "smile", "good day", "joy", "bright", "summer", "shine",
        "free", "golden", "laugh", "blessed", "paradise", "good vibes", "alive"
    )

    private val focusWords = setOf(
        "instrumental", "ambient", "piano", "study", "focus", "classical", "soundtrack",
        "score", "meditation", "minimal", "prelude", "nocturne", "interlude", "synthwave"
    )

    /**
     * Multi-source track classifier combining:
     * 1. Lyrics text (LRCLIB / embedded ID3 lyrics)
     * 2. Genre / subgenre metadata (Deezer / ID3)
     * 3. BPM / tempo & acoustic cues (Deezer track details / duration / title tags)
     * 4. Real listening time-of-day patterns from `ListeningHistoryEntity`
     */
    fun classifyTrack(
        track: TrackEntity,
        lyrics: LyricsEntity? = null,
        deezerBpm: Float? = null,
        extraGenreHint: String? = null,
        trackHistory: List<ListeningHistoryEntity> = emptyList()
    ): VibeClassification {
        val scores = mutableMapOf<NeoVibeProfile, Int>().apply {
            NeoVibeProfile.entries.forEach { put(it, 0) }
        }
        val reasons = mutableListOf<String>()

        val titleAlbum = "${track.title} ${track.album}".lowercase(Locale.ROOT)
        val genreText = "${track.genre} ${extraGenreHint.orEmpty()}".lowercase(Locale.ROOT)
        val lyricsBlob = "${lyrics?.plainLyrics.orEmpty()} ${lyrics?.syncedLrc.orEmpty()}".lowercase(Locale.ROOT)
        val combinedText = "$titleAlbum $lyricsBlob"

        fun scoreKeywords(words: Set<String>, profile: NeoVibeProfile, weightTitle: Int, weightLyrics: Int, tagName: String) {
            var titleHits = 0
            var lyricHits = 0
            for (w in words) {
                if (titleAlbum.contains(w)) titleHits++
                if (lyricsBlob.isNotBlank() && lyricsBlob.contains(w)) lyricHits++
            }
            if (titleHits > 0) {
                scores[profile] = (scores[profile] ?: 0) + titleHits * weightTitle
            }
            if (lyricHits > 0) {
                scores[profile] = (scores[profile] ?: 0) + lyricHits.coerceAtMost(5) * weightLyrics
                if (lyricHits >= 2) reasons.add("$tagName lyrics")
            }
        }

        scoreKeywords(sadWords, NeoVibeProfile.SAD_VIBES, 5, 3, "Emotional")
        scoreKeywords(lateNightWords, NeoVibeProfile.LATE_NIGHT_DRIVE, 5, 2, "Nocturnal")
        scoreKeywords(hypeWords, NeoVibeProfile.WORKOUT_HYPE, 5, 2, "High-energy")
        scoreKeywords(partyWords, NeoVibeProfile.PARTY_TURN_UP, 5, 2, "Party")
        scoreKeywords(romanceWords, NeoVibeProfile.ROMANCE_RNB, 4, 2, "Romantic")
        scoreKeywords(chillWords, NeoVibeProfile.CHILL_UNWIND, 5, 2, "Chill")
        scoreKeywords(feelGoodWords, NeoVibeProfile.FEEL_GOOD, 5, 2, "Uplifting")
        scoreKeywords(focusWords, NeoVibeProfile.DEEP_FOCUS, 6, 2, "Instrumental")

        // Title modifiers (slowed/reverb, acoustic, remix, club)
        if (combinedText.contains("slowed") || combinedText.contains("reverb")) {
            scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 6
            scores[NeoVibeProfile.LATE_NIGHT_DRIVE] = (scores[NeoVibeProfile.LATE_NIGHT_DRIVE] ?: 0) + 6
        }
        if (titleAlbum.contains("acoustic") || titleAlbum.contains("unplugged") || titleAlbum.contains("stripped")) {
            scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 4
            scores[NeoVibeProfile.CHILL_UNWIND] = (scores[NeoVibeProfile.CHILL_UNWIND] ?: 0) + 5
        }

        // Genre intelligence (Deezer / ID3)
        when {
            genreText.contains("hip-hop") || genreText.contains("rap") || genreText.contains("trap") || genreText.contains("drill") -> {
                scores[NeoVibeProfile.WORKOUT_HYPE] = (scores[NeoVibeProfile.WORKOUT_HYPE] ?: 0) + 5
                scores[NeoVibeProfile.LATE_NIGHT_DRIVE] = (scores[NeoVibeProfile.LATE_NIGHT_DRIVE] ?: 0) + 4
                reasons.add("Hip-Hop/Trap cadence")
            }
            genreText.contains("r&b") || genreText.contains("soul") || genreText.contains("neo-soul") -> {
                scores[NeoVibeProfile.ROMANCE_RNB] = (scores[NeoVibeProfile.ROMANCE_RNB] ?: 0) + 6
                scores[NeoVibeProfile.LATE_NIGHT_DRIVE] = (scores[NeoVibeProfile.LATE_NIGHT_DRIVE] ?: 0) + 4
                scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 3
                reasons.add("R&B/Soul tone")
            }
            genreText.contains("afro") || genreText.contains("amapiano") || genreText.contains("dance") ||
                genreText.contains("edm") || genreText.contains("house") || genreText.contains("electronic") -> {
                scores[NeoVibeProfile.PARTY_TURN_UP] = (scores[NeoVibeProfile.PARTY_TURN_UP] ?: 0) + 6
                scores[NeoVibeProfile.FEEL_GOOD] = (scores[NeoVibeProfile.FEEL_GOOD] ?: 0) + 4
                scores[NeoVibeProfile.WORKOUT_HYPE] = (scores[NeoVibeProfile.WORKOUT_HYPE] ?: 0) + 4
                reasons.add("Dance/Rhythmic groove")
            }
            genreText.contains("classical") || genreText.contains("ambient") || genreText.contains("jazz") ||
                genreText.contains("lo-fi") || genreText.contains("soundtrack") -> {
                scores[NeoVibeProfile.DEEP_FOCUS] = (scores[NeoVibeProfile.DEEP_FOCUS] ?: 0) + 7
                scores[NeoVibeProfile.CHILL_UNWIND] = (scores[NeoVibeProfile.CHILL_UNWIND] ?: 0) + 5
                reasons.add("Atmospheric/Focus texture")
            }
            genreText.contains("indie") || genreText.contains("folk") || genreText.contains("singer") ||
                genreText.contains("alternative") || genreText.contains("ballad") -> {
                scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 5
                scores[NeoVibeProfile.CHILL_UNWIND] = (scores[NeoVibeProfile.CHILL_UNWIND] ?: 0) + 5
                reasons.add("Indie/Alternative mood")
            }
            genreText.contains("pop") || genreText.contains("funk") || genreText.contains("disco") || genreText.contains("reggae") -> {
                scores[NeoVibeProfile.FEEL_GOOD] = (scores[NeoVibeProfile.FEEL_GOOD] ?: 0) + 6
                scores[NeoVibeProfile.PARTY_TURN_UP] = (scores[NeoVibeProfile.PARTY_TURN_UP] ?: 0) + 3
                reasons.add("Upbeat Pop energy")
            }
            genreText.contains("rock") || genreText.contains("metal") || genreText.contains("punk") -> {
                scores[NeoVibeProfile.WORKOUT_HYPE] = (scores[NeoVibeProfile.WORKOUT_HYPE] ?: 0) + 6
                reasons.add("High-drive guitar energy")
            }
        }

        // BPM / Tempo analysis from Deezer resource
        if (deezerBpm != null && deezerBpm > 30f) {
            when {
                deezerBpm < 88f -> {
                    scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 5
                    scores[NeoVibeProfile.ROMANCE_RNB] = (scores[NeoVibeProfile.ROMANCE_RNB] ?: 0) + 4
                    scores[NeoVibeProfile.CHILL_UNWIND] = (scores[NeoVibeProfile.CHILL_UNWIND] ?: 0) + 4
                    reasons.add("${deezerBpm.toInt()} BPM slow tempo")
                }
                deezerBpm in 88f..112f -> {
                    scores[NeoVibeProfile.CHILL_UNWIND] = (scores[NeoVibeProfile.CHILL_UNWIND] ?: 0) + 4
                    scores[NeoVibeProfile.LATE_NIGHT_DRIVE] = (scores[NeoVibeProfile.LATE_NIGHT_DRIVE] ?: 0) + 4
                    scores[NeoVibeProfile.FEEL_GOOD] = (scores[NeoVibeProfile.FEEL_GOOD] ?: 0) + 3
                }
                deezerBpm > 124f -> {
                    scores[NeoVibeProfile.WORKOUT_HYPE] = (scores[NeoVibeProfile.WORKOUT_HYPE] ?: 0) + 6
                    scores[NeoVibeProfile.PARTY_TURN_UP] = (scores[NeoVibeProfile.PARTY_TURN_UP] ?: 0) + 5
                    reasons.add("${deezerBpm.toInt()} BPM high tempo")
                }
            }
        }

        // Real user listening time-of-day situation signal
        if (trackHistory.isNotEmpty()) {
            val cal = Calendar.getInstance()
            val nightPlays = trackHistory.count {
                cal.timeInMillis = it.playedAt
                val h = cal.get(Calendar.HOUR_OF_DAY)
                h >= 22 || h <= 4
            }
            if (nightPlays * 2 >= trackHistory.size) {
                scores[NeoVibeProfile.LATE_NIGHT_DRIVE] = (scores[NeoVibeProfile.LATE_NIGHT_DRIVE] ?: 0) + 4
                scores[NeoVibeProfile.SAD_VIBES] = (scores[NeoVibeProfile.SAD_VIBES] ?: 0) + 2
            }
        }

        // Deterministic tie-breaker if track has minimal metadata
        val ranked = scores.entries.sortedWith(
            compareByDescending<Map.Entry<NeoVibeProfile, Int>> { it.value }
                .thenBy { ((track.title.hashCode() xor it.key.id.hashCode()) and 0x7FFFFFFF) }
        )

        val top = ranked.first()
        val primary = if (top.value > 0) {
            top.key
        } else {
            // Balanced deterministic spread across tracks with sparse tags based on duration & hash
            when {
                track.durationMs > 260_000L -> NeoVibeProfile.LATE_NIGHT_DRIVE
                track.durationMs in 1L..165_000L -> NeoVibeProfile.WORKOUT_HYPE
                else -> NeoVibeProfile.entries[((track.title + track.artist).hashCode() and 0x7FFFFFFF) % NeoVibeProfile.entries.size]
            }
        }
        val second = ranked.getOrNull(1)?.takeIf { it.value >= 4 && it.key != primary }?.key

        val moodTag = if (second != null) {
            "${primary.moodLabel} · ${second.moodLabel}"
        } else {
            primary.moodLabel
        }

        return VibeClassification(
            primaryVibe = primary,
            secondaryVibe = second,
            moodTag = moodTag,
            situationTag = primary.situationLabel,
            confidenceReason = reasons.distinct().take(2).joinToString(" + ").ifBlank { "Acoustic & Genre Profile" }
        )
    }

    /**
     * Builds Spotify-style "Made For You by Neo" personalized mixes across moods, situations,
     * time-of-day Daylist, heavy rotation, and deep cuts.
     */
    fun buildMadeForYouByNeoMixes(
        tracks: List<TrackEntity>,
        lyricsMap: Map<Long, LyricsEntity> = emptyMap(),
        history: List<ListeningHistoryEntity> = emptyList(),
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): List<NeoGeneratedMix> {
        if (tracks.isEmpty()) return emptyList()

        val historyByTrack = history.groupBy { it.trackId }
        val classified = tracks.associateWith { tr ->
            classifyTrack(
                track = tr,
                lyrics = lyricsMap[tr.id],
                trackHistory = historyByTrack[tr.id].orEmpty()
            )
        }

        fun tracksForVibe(vibe: NeoVibeProfile): List<TrackEntity> {
            val exact = tracks.filter { tr ->
                val c = classified[tr]
                tr.moodTag.contains(vibe.moodLabel, ignoreCase = true) ||
                    c?.primaryVibe == vibe ||
                    c?.secondaryVibe == vibe
            }
            return exact.sortedByDescending { it.playCount + if (it.isFavourite) 3 else 0 }.take(30)
        }

        val mixes = mutableListOf<NeoGeneratedMix>()

        // 1. Neo Daylist (adapts to current hour + real-life situation!)
        val (daylistTitle, daylistVibes, daylistDesc) = when (hourOfDay) {
            in 5..10 -> Triple(
                "Neo Morning Daylist",
                listOf(NeoVibeProfile.FEEL_GOOD, NeoVibeProfile.CHILL_UNWIND),
                "Made for you by Neo · Sunrise energy & smooth morning momentum"
            )
            in 11..16 -> Triple(
                "Neo Afternoon Flow",
                listOf(NeoVibeProfile.DEEP_FOCUS, NeoVibeProfile.WORKOUT_HYPE, NeoVibeProfile.FEEL_GOOD),
                "Made for you by Neo · Midday focus, hustle & locked-in rhythm"
            )
            in 17..21 -> Triple(
                "Neo Evening Golden Hour",
                listOf(NeoVibeProfile.CHILL_UNWIND, NeoVibeProfile.ROMANCE_RNB, NeoVibeProfile.PARTY_TURN_UP),
                "Made for you by Neo · Sunset unwind, warm R&B & evening vibes"
            )
            else -> Triple(
                "Neo Late Night Daylist",
                listOf(NeoVibeProfile.LATE_NIGHT_DRIVE, NeoVibeProfile.SAD_VIBES, NeoVibeProfile.ROMANCE_RNB),
                "Made for you by Neo · After-hours thoughts, sad vibes & midnight cruising"
            )
        }
        val daylistPool = daylistVibes.flatMap { tracksForVibe(it) }.distinctBy { it.id }
            .ifEmpty { tracks.shuffled() }
            .take(28)
        // An empty library still deserves a home screen, not a crash: skip mixes with no tracks.
        if (daylistPool.isNotEmpty()) mixes.add(
            NeoGeneratedMix(
                id = "neo_daylist",
                title = daylistTitle,
                badge = "MADE FOR YOU BY NEO",
                description = daylistDesc,
                moodCategory = daylistVibes.first().moodLabel,
                tracks = daylistPool
            )
        )

        // 2. Mood & Situation Mixes (Sad Vibes, Late Night Drive, Workout, Chill, Party, Romance, Focus, Feel-Good)
        for (vibe in NeoVibeProfile.entries) {
            val vibeTracks = tracksForVibe(vibe)
            if (vibeTracks.isNotEmpty()) {
                mixes.add(
                    NeoGeneratedMix(
                        id = "neo_${vibe.id}",
                        title = vibe.playlistTitle,
                        badge = "MADE FOR YOU BY NEO",
                        description = "${vibe.neoSubtitle} (${vibe.situationLabel.substringBefore(" ·")})",
                        moodCategory = vibe.moodLabel,
                        tracks = vibeTracks
                    )
                )
            }
        }

        // 3. On Repeat by Neo & Rediscover by Neo
        val onRepeat = tracks.sortedByDescending { it.playCount * 2 + (if (it.isFavourite) 5 else 0) }.take(25)
        if (onRepeat.isNotEmpty()) {
            mixes.add(
                NeoGeneratedMix(
                    id = "neo_on_repeat",
                    title = "On Repeat · By Neo",
                    badge = "MADE FOR YOU BY NEO",
                    description = "Made for you by Neo · Songs you can't stop spinning right now",
                    moodCategory = "Heavy Rotation",
                    tracks = onRepeat
                )
            )
        }

        return mixes
    }

    /**
     * Parses `.m3u` and `.m3u8` playlist files, supporting `#PLAYLIST:`, `#EXTINF:`,
     * Windows/Unix relative & absolute paths, `file://` URIs, and URL-encoded paths.
     */
    fun parseM3uContent(content: String, fallbackPlaylistName: String? = null): ParsedM3u {
        var playlistTitle: String? = fallbackPlaylistName?.takeIf { it.isNotBlank() }
        var pendingExtInfTitle: String? = null
        var pendingDuration = -1
        val entries = mutableListOf<M3uEntry>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isBlank()) return@forEach

            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val custom = line.substringAfter(":").trim()
                    if (custom.isNotBlank()) playlistTitle = custom
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val payload = line.substringAfter(":")
                    val durPart = payload.substringBefore(",").trim()
                    pendingDuration = durPart.toIntOrNull() ?: -1
                    val labelPart = payload.substringAfter(",", "").trim()
                    pendingExtInfTitle = labelPart.takeIf { it.isNotBlank() }
                }
                line.startsWith("#") -> Unit
                else -> {
                    entries.add(
                        M3uEntry(
                            rawPath = line,
                            extInfTitle = pendingExtInfTitle,
                            durationSec = pendingDuration
                        )
                    )
                    pendingExtInfTitle = null
                    pendingDuration = -1
                }
            }
        }

        return ParsedM3u(playlistTitle = playlistTitle, entries = entries)
    }

    /**
     * Smart 4-stage M3U entry -> TrackEntity matcher:
     * 1. Exact path / URI match
     * 2. Exact filename match against `currentFileName`, `originalFileName` (works even after file rename!), or `filePath` leaf
     * 3. `#EXTINF` `Artist - Title` or `Title` normalized match
     * 4. Fuzzy filename stem match (ignoring track numbers & punctuation)
     */
    fun matchM3uEntriesToLibrary(
        entries: List<M3uEntry>,
        libraryTracks: List<TrackEntity>
    ): List<TrackEntity> {
        if (entries.isEmpty() || libraryTracks.isEmpty()) return emptyList()

        fun decodeAndLeaf(raw: String): String {
            val decoded = runCatching { URLDecoder.decode(raw.removePrefix("file://"), "UTF-8") }.getOrDefault(raw)
            return decoded.replace('\\', '/').substringAfterLast('/').trim()
        }

        fun normalizeStem(text: String): String {
            return text
                .substringBeforeLast('.')
                .lowercase(Locale.ROOT)
                .replace(Regex("^\\d{1,3}[\\s._-]+"), "")
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
        }

        return entries.mapNotNull { entry ->
            val cleanRaw = entry.rawPath.replace('\\', '/').trim()
            val leaf = decodeAndLeaf(entry.rawPath)
            val leafLower = leaf.lowercase(Locale.ROOT)
            val stemNorm = normalizeStem(leaf)

            // Stage 1: Exact filePath or contentUri
            libraryTracks.firstOrNull {
                (it.filePath.isNotBlank() && it.filePath.replace('\\', '/').endsWith(cleanRaw, ignoreCase = true)) ||
                    it.contentUri.equals(entry.rawPath, ignoreCase = true)
            }
                // Stage 2: Exact filename match against currentFileName, originalFileName, or filePath leaf
                ?: libraryTracks.firstOrNull { tr ->
                    leafLower.isNotBlank() && (
                        tr.currentFileName.equals(leaf, ignoreCase = true) ||
                            tr.originalFileName.equals(leaf, ignoreCase = true) ||
                            tr.filePath.replace('\\', '/').substringAfterLast('/').equals(leaf, ignoreCase = true)
                        )
                }
                // Stage 3: #EXTINF "Artist - Title" or "Title" match
                ?: entry.extInfTitle?.let { extTitle ->
                    val extNorm = extTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
                    libraryTracks.firstOrNull { tr ->
                        val artistTitle = "${tr.artist} ${tr.title}".lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
                        val titleArtist = "${tr.title} ${tr.artist}".lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
                        val titleOnly = tr.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
                        extNorm == artistTitle || extNorm == titleArtist || extNorm == titleOnly
                    }
                }
                // Stage 4: Fuzzy stem match
                ?: libraryTracks.firstOrNull { tr ->
                    if (stemNorm.length < 3) false
                    else {
                        val trStemCur = normalizeStem(tr.currentFileName.ifBlank { tr.filePath.substringAfterLast('/') })
                        val trStemOrig = normalizeStem(tr.originalFileName)
                        val trArtistTitle = normalizeStem("${tr.artist} - ${tr.title}")
                        val trTitleOnly = normalizeStem(tr.title)
                        stemNorm == trStemCur ||
                            (trStemOrig.isNotBlank() && stemNorm == trStemOrig) ||
                            stemNorm == trArtistTitle ||
                            stemNorm == trTitleOnly
                    }
                }
        }
    }

    fun sanitizeAudioFileName(artist: String, title: String, extension: String): String {
        fun cleanPart(s: String): String {
            return s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim('.')
        }
        val safeTitle = cleanPart(title).ifBlank { "Track" }
        val safeArtist = cleanPart(artist)
        val ext = extension.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "mp3" }
        val base = if (safeArtist.isNotBlank() && !safeArtist.equals("Unknown Artist", ignoreCase = true)) {
            "$safeArtist - $safeTitle"
        } else {
            safeTitle
        }
        return "${base.take(140)}.$ext"
    }
}
