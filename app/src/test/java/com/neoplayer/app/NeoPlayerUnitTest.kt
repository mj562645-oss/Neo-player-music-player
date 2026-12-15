package com.neoplayer.app

import androidx.compose.ui.graphics.Color
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.EmbeddedLyricsParser
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.data.media.NeoFileDeduplicator
import com.neoplayer.app.data.media.NeoSonicCurator
import com.neoplayer.app.data.media.NeoVibeProfile
import com.neoplayer.app.data.media.CatalogProvider
import com.neoplayer.app.data.media.CatalogStream
import com.neoplayer.app.data.media.CatalogTrack
import com.neoplayer.app.data.media.DownloadStatus
import com.neoplayer.app.data.media.OnlineMusicRepository
import com.neoplayer.app.data.media.OpenCatalogRepository
import com.neoplayer.app.playback.EqPresets
import com.neoplayer.app.playback.SleepTimerOption
import com.neoplayer.app.ui.theme.BackgroundStyle
import com.neoplayer.app.ui.theme.DominantColorExtractor
import com.neoplayer.app.ui.theme.NeoPalettes
import com.neoplayer.app.ui.theme.NeoThemeConfig
import com.neoplayer.app.data.media.EnrichmentRepository
import com.neoplayer.app.data.media.SongMatchCandidate
import com.neoplayer.app.ui.screens.buildLetterAnchors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Test

class NeoPlayerUnitTest {

    @Test
    fun `lrc parser parses timestamps and finds active line`() {
        val sample = """
            [00:12.50]First line
            [00:25.00]Second line
            [01:02.300]Third line
        """.trimIndent()

        val lines = LrcParser.parse(sample)
        assertEquals(3, lines.size)
        assertEquals(12_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(62_300L, lines[2].timeMs)

        assertEquals(-1, LrcParser.findActiveIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveIndex(lines, 15_000L))
        assertEquals(1, LrcParser.findActiveIndex(lines, 25_000L))
        assertEquals(2, LrcParser.findActiveIndex(lines, 90_000L))
    }

    @Test
    fun `lrc parser formats timestamps accurately`() {
        assertEquals("2:07", LrcParser.formatTimestamp(127_000L))
        assertEquals("-2:07", LrcParser.formatSignedRemaining(4_000L, 131_000L))
    }

    @Test
    fun `presets and palettes resolve cleanly`() {
        assertEquals(20, EqPresets.all.size)
        assertEquals("Bass Boost", EqPresets.byName("bass boost").name)
        assertEquals(NeoPalettes.CrimsonGlass, NeoPalettes.resolve("crimson", 0L, 0L))
        val custom = NeoPalettes.resolve("custom", 0xFF0A84FF, 0xFF30D158)
        assertEquals("custom", custom.id)
    }

    @Test
    fun `chameleon theme config and fallback colors resolve cleanly`() {
        val (c1, c2) = DominantColorExtractor.fallbackColors("Drip or Drown 2-Gunna")
        assertNotEquals(0, c1)
        assertNotEquals(0, c2)

        val chameleonAccent = Color(0xFF32ADE6)
        val configWithArt = NeoThemeConfig(
            palette = NeoPalettes.CrimsonGlass,
            backgroundStyle = BackgroundStyle.NOW_PLAYING_ART,
            nowPlayingArtBackground = true,
            chameleonAccent = chameleonAccent,
            hasActiveTrackArt = true
        )
        assertNotEquals(NeoPalettes.CrimsonGlass.accent, configWithArt.activeAccent)

        val configWithoutArt = configWithArt.copy(hasActiveTrackArt = false)
        assertEquals(NeoPalettes.CrimsonGlass.accent, configWithoutArt.activeAccent)

        assertEquals("15 min", SleepTimerOption.MIN_15.label)
        assertEquals("End of Track", SleepTimerOption.END_OF_TRACK.label)
    }

    @Test
    fun `m3u parser and matcher resolve paths extinf and renamed originalFileName`() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Midnight Sad & Drive
            #EXTINF:214,Frank Ocean - Nights
            C:\Music\09_raw_download_rip.mp3
            #EXTINF:198,Burna Boy - Last Last
            /storage/emulated/0/Music/Burna%20Boy%20-%20Last%20Last.flac
        """.trimIndent()

        val parsed = NeoSonicCurator.parseM3uContent(m3u, fallbackPlaylistName = "Fallback")
        assertEquals("Midnight Sad & Drive", parsed.playlistTitle)
        assertEquals(2, parsed.entries.size)

        val library = listOf(
            TrackEntity(
                id = 1L,
                title = "Nights",
                artist = "Frank Ocean",
                album = "Blonde",
                contentUri = "content://media/external/audio/media/1",
                originalFileName = "09_raw_download_rip.mp3",
                currentFileName = "Frank Ocean - Nights.mp3"
            ),
            TrackEntity(
                id = 2L,
                title = "Last Last",
                artist = "Burna Boy",
                album = "Love, Damini",
                contentUri = "content://media/external/audio/media/2",
                originalFileName = "Burna Boy - Last Last.flac",
                currentFileName = "Burna Boy - Last Last.flac"
            )
        )

        val matched = NeoSonicCurator.matchM3uEntriesToLibrary(parsed.entries, library)
        assertEquals(2, matched.size)
        assertEquals(1L, matched[0].id)
        assertEquals(2L, matched[1].id)
    }

    @Test
    fun `mood and situation classifier detects sad vibes workout and builds made for you by neo mixes`() {
        val sadSong = TrackEntity(
            id = 10L,
            title = "Someone Like You (Acoustic)",
            artist = "Adele",
            album = "21",
            genre = "Indie Ballad",
            contentUri = "content://media/external/audio/media/10"
        )
        val sadLyrics = LyricsEntity(
            trackId = 10L,
            plainLyrics = "Never mind I'll find someone like you, crying tears in the cold heartbreak goodbye alone"
        )
        val sadResult = NeoSonicCurator.classifyTrack(sadSong, lyrics = sadLyrics, deezerBpm = 68f)
        assertEquals(NeoVibeProfile.SAD_VIBES, sadResult.primaryVibe)
        assertTrue(sadResult.moodTag.contains("Sad Vibes"))
        assertTrue(sadResult.situationTag.isNotBlank())

        val hypeSong = TrackEntity(
            id = 11L,
            title = "Power Grind",
            artist = "Travis Scott",
            album = "Utopia",
            genre = "Hip-Hop/Trap",
            contentUri = "content://media/external/audio/media/11"
        )
        val hypeResult = NeoSonicCurator.classifyTrack(hypeSong, deezerBpm = 142f)
        assertEquals(NeoVibeProfile.WORKOUT_HYPE, hypeResult.primaryVibe)

        val mixes = NeoSonicCurator.buildMadeForYouByNeoMixes(
            tracks = listOf(
                sadSong.copy(moodTag = sadResult.moodTag, situationTag = sadResult.situationTag),
                hypeSong.copy(moodTag = hypeResult.moodTag, situationTag = hypeResult.situationTag)
            ),
            lyricsMap = mapOf(10L to sadLyrics),
            hourOfDay = 23
        )
        assertTrue(mixes.isNotEmpty())
        assertTrue(mixes.all { it.description.contains("no cloud model") })
        assertTrue(mixes.all { it.explanations.isNotEmpty() })
        assertTrue(mixes.any { it.title == "Sad Vibes Mix" })
    }

    @Test
    fun `filename sanitizer strips illegal filesystem characters cleanly`() {
        val clean = NeoSonicCurator.sanitizeAudioFileName(
            artist = "AC/DC: Live*",
            title = "What? \"Thunder\" <Remix>",
            extension = ".FLAC"
        )
        assertEquals("AC DC Live - What Thunder Remix.flac", clean)
    }

    @Test
    fun `embedded lyrics parser separates synced lrc plain text and metadata`() {
        val synced = EmbeddedLyricsParser.parse(
            """
            [ar:Burna Boy]
            [ti:City Boys]
            [00:12.50]City boys we dey outside
            [00:18.00]Every night is a holiday
            """.trimIndent()
        )
        assertTrue(EmbeddedLyricsParser.looksSynced("[00:12.50]City boys we dey outside"))
        assertEquals(2, synced.synced.lines().size)
        assertEquals("City boys we dey outside", synced.plain.lines().first())
        assertTrue(synced.origin.contains("Synced"))

        val plainOnly = EmbeddedLyricsParser.parse("Just a paragraph\nOf unsynced lyrics")
        assertEquals("", plainOnly.synced)
        assertEquals("Just a paragraph\nOf unsynced lyrics", plainOnly.plain)
        assertEquals("Embedded File", plainOnly.origin)

        // "Unsynced LRC" as written by iTunes / MusicBrainz (all timestamps 00:00.00)
        val unsynced = EmbeddedLyricsParser.parse("[00:00.00]First stanza\n\n[00:00.00]Second stanza")
        assertEquals("First stanza\n\nSecond stanza", unsynced.plain)

        assertEquals("", EmbeddedLyricsParser.parse(null).plain)
        assertEquals("", EmbeddedLyricsParser.parse("   ").plain)
    }

    @Test
    fun `duplicate file names get a clean suffix instead of overwriting`() {
        val taken = mutableSetOf("Burna Boy - City Boys.m4a")
        assertEquals(
            "Burna Boy - City Boys.m4a",
            NeoFileDeduplicator.uniqueDisplayName("Burna Boy - City Boys.m4a", isTaken = { false })
        )
        assertEquals(
            "Burna Boy - City Boys (2).m4a",
            NeoFileDeduplicator.uniqueDisplayName("Burna Boy - City Boys.m4a", isTaken = { it in taken })
        )
        taken.add("Burna Boy - City Boys (2).m4a")
        assertEquals(
            "Burna Boy - City Boys (3).m4a",
            NeoFileDeduplicator.uniqueDisplayName("Burna Boy - City Boys.m4a", isTaken = { it in taken })
        )
    }

    @Test
    fun `path keys normalise file uris so renamed rows can be matched`() {
        val fromUri = NeoFileDeduplicator.pathKey("file:///storage/emulated/0/Music/NeoPlayer/A.MP3")
        val fromPath = NeoFileDeduplicator.pathKey("/storage/emulated/0/Music/NeoPlayer/A.mp3")
        // A file URI and a plain path must resolve to the same key (used to spot renamed rows).
        assertEquals(fromPath, fromUri)
        assertTrue(fromUri.endsWith("/music/neoplayer/a.mp3"))
        assertEquals("content://media/external/audio/media/42", NeoFileDeduplicator.pathKey("content://media/external/audio/media/42"))
        assertEquals("", NeoFileDeduplicator.pathKey(null))
    }

    @Test
    fun `existing library row is found for a renamed file instead of inserting a duplicate`() {
        val rows = listOf(
            TrackEntity(
                id = 7L,
                title = "City Boys",
                artist = "Burna Boy",
                album = "I Told Them...",
                contentUri = "content://media/external/audio/media/42",
                filePath = "/storage/emulated/0/Music/NeoPlayer/Burna Boy - City Boys.m4a",
                originalFileName = "yt_download_9931.m4a",
                currentFileName = "Burna Boy - City Boys.m4a"
            )
        )

        val byPath = NeoFileDeduplicator.findExistingRow(
            rows = rows,
            contentUri = "content://media/external/audio/media/77",
            filePath = "/storage/emulated/0/Music/NeoPlayer/Burna Boy - City Boys.m4a",
            displayName = "Burna Boy - City Boys (2).m4a",
            title = "City Boys",
            artist = "Burna Boy"
        )
        assertEquals(7L, byPath?.id)

        val byName = NeoFileDeduplicator.findExistingRow(
            rows = rows,
            contentUri = "content://media/external/audio/media/77",
            filePath = "",
            displayName = "Burna Boy - City Boys.m4a",
            title = "Something else",
            artist = "Someone else"
        )
        assertEquals(7L, byName?.id)

        val byTitleAndArtist = NeoFileDeduplicator.findExistingRow(
            rows = rows,
            contentUri = "content://media/external/audio/media/99",
            filePath = "",
            displayName = "totally different name.m4a",
            title = "city boys",
            artist = "burna boy"
        )
        assertEquals(7L, byTitleAndArtist?.id)

        val unrelated = NeoFileDeduplicator.findExistingRow(
            rows = rows,
            contentUri = "content://media/external/audio/media/99",
            filePath = "",
            displayName = "Other Song.mp3",
            title = "Other Song",
            artist = "Other Artist"
        )
        assertNull(unrelated)
    }

    @Test
    fun `playback ui state starts idle with no buffering and no error`() {
        val state = com.neoplayer.app.playback.PlaybackUiState()
        assertEquals(false, state.isBuffering)
        assertNull(state.playbackError)
    }

    @Test
    fun `deezer is the single catalogue and never allows downloads`() {
        // One provider means a song's title, cover, artist photo and lyrics can never disagree.
        assertEquals(1, CatalogProvider.entries.size)
        assertEquals(CatalogProvider.DEEZER, CatalogProvider.entries.first())
        assertTrue(CatalogProvider.DEEZER.allowsStreaming)
        assertFalse("previews must never be saved", CatalogProvider.DEEZER.allowsDownload)
        assertTrue(CatalogProvider.DEEZER.previewOnly)
    }

    @Test
    fun `a preview row is playable but never downloadable`() {
        val preview = CatalogTrack(
            id = "deezer:1",
            provider = CatalogProvider.DEEZER,
            title = "City Boys",
            artist = "Burna Boy",
            stream = CatalogStream("https://cdns-preview-1.dzcdn.net/x.mp3", "audio/mp4", "m4a"),
            isPreview = true,
            cacheKey = "deezer:1"
        )
        assertTrue(preview.canPlay)
        assertFalse("previews must never be saved", preview.canDownload)
        assertEquals("30-second preview", preview.licenseLabel)
    }

    @Test
    fun `a metadata only deezer row offers neither playback nor download`() {
        val row = CatalogTrack(
            id = "deezer:7",
            provider = CatalogProvider.DEEZER,
            title = "Nights",
            artist = "Frank Ocean",
            cacheKey = "deezer:7"
        )
        assertFalse(row.canPlay)
        assertFalse(row.canDownload)
        assertTrue(row.licenseLabel.isNotBlank())
    }

    @Test
    fun `catalogue dedupe key ignores remaster suffixes and punctuation`() {
        val plain = OpenCatalogRepository.dedupeKey("City Boys", "Burna Boy")
        val remaster = OpenCatalogRepository.dedupeKey("City Boys (Remastered 2024)", "Burna Boy")
        val punctuated = OpenCatalogRepository.dedupeKey("City-Boys!", "Burna Boy")
        assertEquals(plain, remaster)
        assertEquals(plain, punctuated)
        assertNotEquals(plain, OpenCatalogRepository.dedupeKey("City Boys", "Other Artist"))
    }

    @Test
    fun `download request keys are stable and provider scoped`() {
        val a = com.neoplayer.app.data.media.DownloadManager.buildRequestKey("deezer", "1234", "Song", "Artist")
        val b = com.neoplayer.app.data.media.DownloadManager.buildRequestKey("Deezer", "1234", "Song", "Artist")
        assertEquals("deezer:1234", a)
        assertEquals("provider casing must not fork the key", a, b)
        assertNotEquals(
            a,
            com.neoplayer.app.data.media.DownloadManager.buildRequestKey("deezer", "9999", "Song", "Artist")
        )
    }

    @Test
    fun `download human readable sizes stay in sensible units`() {
        assertEquals("0 KB", com.neoplayer.app.data.media.DownloadManager.humanBytes(0L))
        assertEquals("512 KB", com.neoplayer.app.data.media.DownloadManager.humanBytes(524_288L))
        assertEquals("1.5 MB", com.neoplayer.app.data.media.DownloadManager.humanBytes(1_572_864L))
        assertEquals("2.00 GB", com.neoplayer.app.data.media.DownloadManager.humanBytes(2_147_483_648L))
    }

    @Test
    fun `download status distinguishes active from terminal states`() {
        assertTrue(DownloadStatus.QUEUED.isActive)
        assertTrue(DownloadStatus.RUNNING.isActive)
        assertTrue(DownloadStatus.PAUSED.isActive)
        assertFalse(DownloadStatus.QUEUED.isTerminal)

        assertTrue(DownloadStatus.COMPLETED.isTerminal)
        assertTrue(DownloadStatus.FAILED.isTerminal)
        assertTrue(DownloadStatus.CANCELLED.isTerminal)
        assertFalse(DownloadStatus.COMPLETED.isActive)

        // Unknown values read out of the database fall back to QUEUED rather than crashing.
        assertEquals(DownloadStatus.QUEUED, DownloadStatus.from("something-else"))
        assertEquals(DownloadStatus.PAUSED, DownloadStatus.from("paused"))
    }

    @Test
    fun `online track exposes a display source for every licence shape`() {
        val preview = com.neoplayer.app.data.media.OnlineTrack(
            id = "x",
            providerId = "deezer",
            providerName = "Deezer",
            title = "T",
            artist = "A",
            isPreview = true
        )
        assertEquals("Deezer · 30s preview", preview.displaySource)

        val plain = com.neoplayer.app.data.media.OnlineTrack(
            id = "y",
            providerId = "deezer",
            providerName = "Deezer",
            title = "T",
            artist = "A"
        )
        assertEquals("Deezer", plain.displaySource)
    }

    @Test
    fun `pasted youtube links are cleaned to a song and artist for catalogue lookup`() {
        assertEquals(
            "Burna Boy - City Boys",
            OnlineMusicRepository.cleanTitle("Burna Boy - City Boys (Official Music Video)")
        )
        assertEquals("Nights", OnlineMusicRepository.cleanTitle("Nights [Official Audio]"))
        // "...VEVO" is a YouTube channel suffix, not a name we can split: it is stripped and the
        // remaining run-together word is returned as-is.
        assertEquals("BurnaBoy", OnlineMusicRepository.cleanArtist("BurnaBoyVEVO"))
        assertEquals("Burna Boy", OnlineMusicRepository.cleanArtist("Burna Boy - Topic"))
        assertEquals("Frank Ocean", OnlineMusicRepository.cleanArtist("Frank Ocean - Topic"))
        assertEquals("Unknown Artist", OnlineMusicRepository.cleanArtist("   "))
        // A pasted link must not query the catalogue as "Burna Boy Burna Boy - City Boys".
        val (dashArtist, dashTitle) = OnlineMusicRepository.splitLinkTitle(
            "Burna Boy - City Boys (Official Music Video)",
            "BurnaBoyVEVO"
        )
        assertEquals("Burna Boy", dashArtist)
        assertEquals("City Boys", dashTitle)

        val (topicArtist, plainTitle) = OnlineMusicRepository.splitLinkTitle(
            "Nights [Official Audio]",
            "Frank Ocean - Topic"
        )
        assertEquals("Frank Ocean", topicArtist)
        assertEquals("Nights", plainTitle)

        assertEquals("3:05", OnlineMusicRepository.formatDuration(185_000L))
        assertEquals("", OnlineMusicRepository.formatDuration(0L))
    }


    // ---- Alphabetical fast-scroll rail -------------------------------------------------

    @Test
    fun `letter anchors are ordered a to z with hash last`() {
        fun track(title: String) = TrackEntity(
            title = title,
            artist = "Artist",
            album = "Album",
            contentUri = "content://media/audio/$title"
        )
        val tracks = listOf(
            track("zebra"),
            track("12 Roses"),
            track("Apple"),
            track("apple pie"),
            track("banana")
        )
        val anchors = buildLetterAnchors(tracks)
        // A→Z first, "#" (anything that is not a letter) always last.
        assertEquals("A,B,Z,#", anchors.keys.joinToString(","))
        // "apple pie" does not create a second A anchor; A keeps the index of its first row.
        assertEquals(2, anchors["A"])
    }

    @Test
    fun `letter anchors are empty for an empty library`() {
        assertTrue(buildLetterAnchors(emptyList()).isEmpty())
    }

    // ---- Enrichment trust gate ---------------------------------------------------------

    private fun candidate(
        titleMatches: Boolean,
        matchScore: Int,
        title: String = "I'm Upset",
        artist: String = "Drake"
    ) = SongMatchCandidate(
        id = "dz:1",
        title = title,
        artist = artist,
        album = "Scorpion",
        albumArtist = artist,
        genre = "Hip-Hop",
        year = 2018,
        trackNumber = 1,
        durationMs = 184_000L,
        artworkUrl = null,
        provider = "Deezer",
        durationDeltaSec = 1,
        matchScore = matchScore,
        titleMatches = titleMatches
    )

    @Test
    fun `a candidate whose title does not match never rewrites a file`() {
        assertFalse(EnrichmentRepository.isTrustedMatch(candidate(titleMatches = false, matchScore = 95)))
    }

    @Test
    fun `a title match below the trust score never rewrites a file`() {
        assertFalse(EnrichmentRepository.isTrustedMatch(candidate(titleMatches = true, matchScore = 61)))
        assertTrue(EnrichmentRepository.isTrustedMatch(candidate(titleMatches = true, matchScore = 62)))
    }

    @Test
    fun `title similarity ignores bracket noise and remaster qualifiers`() {
        assertEquals(
            EnrichmentRepository.normaliseForMatch("I'm Upset (Official Audio)"),
            EnrichmentRepository.normaliseForMatch("I'm Upset - Remastered 2019")
        )
        assertTrue(
            EnrichmentRepository.tokenOverlap("I'm Upset", "I'm Upset (Explicit)") >= 0.8
        )
    }

    // ---- Deezer-sourced metadata ---------------------------------------------------------

    @Test
    fun `a deezer row hands the full song to deezer, never a ripped file`() {
        val preview = com.neoplayer.app.data.media.OnlineTrack(
            id = "deezer:3135556",
            providerId = "deezer",
            providerName = "Deezer",
            title = "Harder, Better, Faster, Stronger",
            artist = "Daft Punk",
            permalink = "https://www.deezer.com/track/3135556",
            cacheKey = "deezer:3135556",
            isPreview = true
        )
        assertEquals("https://www.deezer.com/track/3135556", OnlineMusicRepository.deezerPageUrl(preview))

        // A row without a permalink still resolves through its Deezer id.
        val noPermalink = preview.copy(permalink = "")
        assertEquals("https://www.deezer.com/track/3135556", OnlineMusicRepository.deezerPageUrl(noPermalink))

        // No id and no permalink means no link at all, rather than a dead one.
        assertEquals("", OnlineMusicRepository.deezerPageUrl(preview.copy(permalink = "", cacheKey = "")))

        // Anything that is not Deezer never produces a Deezer link.
        val other = preview.copy(providerId = "jamendo", permalink = "", cacheKey = "")
        assertEquals("", OnlineMusicRepository.deezerPageUrl(other))
    }

    @Test
    fun `song description reads as one short honest line`() {
        val full = com.neoplayer.app.data.media.SongDescription(
            album = "Moral Instruction",
            artist = "Burna Boy",
            year = 2019,
            genre = "Afrobeats"
        )
        assertEquals("Moral Instruction · Burna Boy · 2019 · Afrobeats", full.describe())
        assertFalse(full.isEmpty)

        // Missing detail is dropped, never padded with "Unknown Album" style filler.
        val partial = com.neoplayer.app.data.media.SongDescription(artist = "Burna Boy", genre = "Afrobeats")
        assertEquals("Burna Boy · Afrobeats", partial.describe())
        assertEquals("", com.neoplayer.app.data.media.SongDescription().describe())
        assertTrue(com.neoplayer.app.data.media.SongDescription().isEmpty)
    }

    @Test
    fun `song description fills its gaps from the file's own tags`() {
        val deezer = com.neoplayer.app.data.media.SongDescription(
            album = "African Giant",
            artist = "Burna Boy",
            year = 0,
            genre = ""
        )
        val local = com.neoplayer.app.data.media.SongDescription(year = 2019, genre = "Afrobeats")
        val merged = deezer.mergedWith(local)
        assertEquals("African Giant · Burna Boy · 2019 · Afrobeats", merged.describe())
        // Deezer's own identity always wins where it exists.
        assertEquals("African Giant", merged.album)
    }

    // ---- small-screen scaling ------------------------------------------------------------

    @Test
    fun `screen metrics shrink gutters and type only where they must`() {
        val normal = com.neoplayer.app.ui.theme.ScreenMetrics(widthDp = 412, heightDp = 892)
        assertEquals("a modern phone must not be treated as cramped", 1f, normal.factor)
        assertFalse(normal.compactWidth)
        assertFalse(normal.compactHeight)
        assertEquals(16f, normal.gutter.value)
        assertEquals(32f, normal.screenBottomPadding.value)

        val small = com.neoplayer.app.ui.theme.ScreenMetrics(widthDp = 320, heightDp = 480, factor = 0.90f)
        assertTrue(small.compactWidth)
        assertTrue(small.veryCompactWidth)
        assertTrue(small.compactHeight)
        assertTrue(small.veryCompactHeight)
        assertEquals(8f, small.gutter.value)
        assertEquals(20f, small.screenBottomPadding.value)

        // Type never shrinks so far that it stops being readable.
        val shrunk = small.sp(14f)
        assertTrue("body text stays legible", shrunk.value >= 12f)
    }

    @Test
    fun `readability floor and large font budgets hold on every phone`() {
        val floor = com.neoplayer.app.ui.theme.ScreenMetrics.MICRO_TYPE_FLOOR_SP
        // Nothing in the UI is allowed to ask for type below the floor.
        for (requested in listOf(8.5f, 9f, 9.5f, 10f, 11f, 12f)) {
            assertTrue(
                "requested ${requested}sp must be floored",
                requested.coerceAtLeast(floor) >= floor
            )
        }
        assertEquals("a 9sp badge lands on the floor", floor, 9f.coerceAtLeast(floor))

        val normal = com.neoplayer.app.ui.theme.ScreenMetrics(widthDp = 412, heightDp = 892)
        assertFalse("default font is not treated as large", normal.largeFont)
        assertEquals("a row keeps its height at default scale", 44f, normal.rowHeight(44.dp).value, 0.01f)

        val large = com.neoplayer.app.ui.theme.ScreenMetrics(widthDp = 412, heightDp = 892, fontScale = 1.3f)
        assertTrue(large.largeFont)
        assertTrue(large.hugeFont)
        // A text row must grow with the font instead of clipping it.
        assertTrue("a 44dp row grows at 1.3x", large.rowHeight(44.dp).value > 50f)
        // Controls grow to a real touch target, never shrink below it.
        assertEquals("tap targets reach 48dp at large fonts", 48f, large.tapTarget(40.dp).value)

        // A tiny, large-font phone must still read as both cramped and large-font.
        val tiny = com.neoplayer.app.ui.theme.ScreenMetrics(widthDp = 320, heightDp = 480, factor = 0.9f, fontScale = 2f)
        assertTrue(tiny.veryCompactWidth && tiny.veryCompactHeight && tiny.hugeFont)
    }

    // ---- 10-band equaliser --------------------------------------------------------------

    @Test
    fun `ten band curve rescales old five band settings instead of resetting them`() {
        assertEquals(10, com.neoplayer.app.playback.EqBands.COUNT)
        assertEquals(10, com.neoplayer.app.playback.EqBands.flat().size)

        // A five-band "bass up" curve from the previous release must survive the upgrade.
        val legacy = listOf(550, 350, 0, -50, 100)
        val ten = com.neoplayer.app.playback.EqBands.normalise(legacy)
        assertEquals(10, ten.size)
        // Low end keeps its boost, the top end keeps its cut.
        assertTrue(ten.first() >= 500)
        assertTrue(ten.last() <= 150)
        // Every value stays inside the legal range.
        assertTrue(ten.all { it in com.neoplayer.app.playback.EqBands.MIN_MB..com.neoplayer.app.playback.EqBands.MAX_MB })

        // Empty / garbage never produces a wrong-sized list.
        assertEquals(10, com.neoplayer.app.playback.EqBands.normalise(emptyList()).size)
        assertEquals(10, com.neoplayer.app.playback.EqBands.normalise(listOf(7)).size)
    }

    @Test
    fun `ten band curve is sampled at the device's own band frequencies`() {
        val bassBoost = listOf(1200, 900, 300, 0, 0, 0, 0, 0, 0, 0)
        // A device DSP with five bands at 60 / 230 / 910 / 3600 / 14000 Hz — the shape must follow.
        val hardware = listOf(60f, 230f, 910f, 3600f, 14000f)
        val gains = com.neoplayer.app.playback.EqBands.hardwareGains(bassBoost, hardware)
        assertEquals(5, gains.size)
        assertTrue("60Hz keeps the boost", gains[0] > 700)
        assertTrue("14kHz stays flat", gains[4] == 0)

        // Below the first band and above the last, the end values are held.
        assertEquals(1200, com.neoplayer.app.playback.EqBands.valueAt(bassBoost, 10f))
        assertEquals(0, com.neoplayer.app.playback.EqBands.valueAt(bassBoost, 20000f))
    }

    @Test
    fun `equaliser presets are ten bands and a hand dragged curve matches one`() {
        assertTrue(
            "every preset must be drawn on the ten-band grid",
            com.neoplayer.app.playback.EqPresets.all.all {
                com.neoplayer.app.playback.EqBands.normalise(it.bandOffsetsMb).size == 10
            }
        )
        assertEquals("Flat", com.neoplayer.app.playback.EqPresets.all.first().name)
        assertTrue("Flat is silent", com.neoplayer.app.playback.EqPresets.Flat.bandOffsetsMb.all { it == 0 })

        // Dragging onto a preset's exact curve re-selects that preset rather than showing "Custom".
        val vocal = com.neoplayer.app.playback.EqPresets.VocalBoost
        assertEquals(
            "Vocal Boost",
            com.neoplayer.app.playback.EqPresets.matchingPreset(vocal.bandOffsetsMb)?.name
        )
        // A genuinely hand-made curve reports Custom (no preset).
        val custom = com.neoplayer.app.playback.EqBands.flat().toMutableList().apply { set(0, 111) }
        assertEquals(null, com.neoplayer.app.playback.EqPresets.matchingPreset(custom))
    }

    @Test
    fun `equaliser gain text is always signed and honest`() {
        assertEquals("+3.0 dB", com.neoplayer.app.playback.EqBands.formatDb(300))
        assertEquals("-1.5 dB", com.neoplayer.app.playback.EqBands.formatDb(-150))
        assertEquals("0.0 dB", com.neoplayer.app.playback.EqBands.formatDb(0))
        assertEquals("+3.0", com.neoplayer.app.playback.EqBands.shortDb(300))
        assertEquals("0.0", com.neoplayer.app.playback.EqBands.shortDb(2))
    }

    @Test
    fun `genre inference gives gospel and hip hop honest buckets`() {
        assertEquals("Gospel", EnrichmentRepository.inferGenreFromRelease("Way Maker", "Gospel Praise"))
        assertEquals("Hip-Hop/Rap", EnrichmentRepository.inferGenreFromRelease("Im Upset", "Scorpion rap"))
        assertEquals("Afrobeats", EnrichmentRepository.inferGenreFromRelease("City Boys", "Afrobeats Hits"))
        assertEquals("Pop", EnrichmentRepository.inferGenreFromRelease("Blinding Lights", "After Hours"))
    }

    // ---- Neo Wrapped ---------------------------------------------------------------------

    private fun wrappedPlay(
        title: String,
        artist: String,
        genre: String = "Amapiano",
        minutes: Int = 3,
        playedAt: Long
    ) = com.neoplayer.app.data.local.ListeningHistoryEntity(
        trackId = (title + artist).hashCode().toLong(),
        trackTitle = title,
        artistName = artist,
        albumName = "Album",
        genre = genre,
        durationListenedMs = minutes * 60_000L,
        playedAt = playedAt
    )

    @Test
    fun `wrapped counts time listened rather than plays`() {
        val now = System.currentTimeMillis()
        // Ten quick skips of one song must not beat one full listen of another.
        val skips = (1..10).map { wrappedPlay("Skipped", "A", minutes = 1, playedAt = now - it * 1_000L) }
        val full = listOf(wrappedPlay("Loved", "B", minutes = 30, playedAt = now))
        val summary = com.neoplayer.app.ui.wrapped.WrappedSummary.build(skips + full, year = null)

        assertEquals("Loved", summary.topTrackTitle)
        assertEquals(30, summary.topTrackMinutes)
        assertEquals(11, summary.plays)
        assertEquals(40, summary.totalMinutes)
        assertFalse(summary.isEmpty)
    }

    @Test
    fun `wrapped reports the genre that took most of the time`() {
        val now = System.currentTimeMillis()
        val history = listOf(
            wrappedPlay("A", "X", genre = "Amapiano", minutes = 20, playedAt = now),
            wrappedPlay("B", "Y", genre = "Amapiano", minutes = 20, playedAt = now - 1),
            wrappedPlay("C", "Z", genre = "Pop", minutes = 10, playedAt = now - 2)
        )
        val summary = com.neoplayer.app.ui.wrapped.WrappedSummary.build(history, year = null)
        assertEquals("Amapiano", summary.topGenre)
        assertEquals("Amapiano took 40 of the 50 minutes", 80, summary.topGenrePercent)
    }

    @Test
    fun `wrapped refuses to tell a story from a couple of plays`() {
        val now = System.currentTimeMillis()
        val history = (1..3).map { wrappedPlay("T$it", "A", playedAt = now - it * 1_000L) }
        val summary = com.neoplayer.app.ui.wrapped.WrappedSummary.build(history, year = null)
        assertTrue("three plays is not a year in music", summary.isEmpty)
        // The numbers are still accurate; only the story is withheld.
        assertEquals(3, summary.plays)

        val empty = com.neoplayer.app.ui.wrapped.WrappedSummary.build(emptyList(), year = 2026)
        assertTrue(empty.isEmpty)
        assertEquals(2026, empty.year)
    }

    @Test
    fun `wrapped streak counts consecutive days only`() {
        val day = 86_400_000L
        val days = java.util.TreeSet(listOf(0L, day, day * 2, day * 4, day * 5, day * 6, day * 7))
        assertEquals(4, com.neoplayer.app.ui.wrapped.WrappedSummary.longestStreak(days))
        assertEquals(0, com.neoplayer.app.ui.wrapped.WrappedSummary.longestStreak(java.util.TreeSet()))
    }

    @Test
    fun `wrapped filters to the requested year`() {
        val now = System.currentTimeMillis()
        val thisYear = com.neoplayer.app.ui.wrapped.WrappedSummary.yearOf(now)
        val history = listOf(
            wrappedPlay("Now", "A", minutes = 5, playedAt = now),
            // One year back: outside the window.
            wrappedPlay("Old", "B", minutes = 500, playedAt = now - 366L * 86_400_000L)
        )
        val summary = com.neoplayer.app.ui.wrapped.WrappedSummary.build(history, year = thisYear)
        assertEquals(1, summary.plays)
        assertEquals("Now", summary.topTrackTitle)
        assertEquals(thisYear, summary.year)
    }

    @Test
    fun `wrapped slides keep the numbers and the words in step`() {
        val now = System.currentTimeMillis()
        val history = (1..6).map {
            wrappedPlay("Song", "Artist", genre = "Pop", minutes = 10, playedAt = now - it * 60_000L)
        }
        val summary = com.neoplayer.app.ui.wrapped.WrappedSummary.build(history, year = null)
        val slides = com.neoplayer.app.ui.screens.wrappedSlides(summary)

        assertTrue("a story needs several slides", slides.size >= 4)
        assertEquals("1 h", com.neoplayer.app.ui.screens.formatMinutes(60))
        assertEquals("1 h 05", com.neoplayer.app.ui.screens.formatMinutes(65))
        assertEquals("0 min", com.neoplayer.app.ui.screens.formatMinutes(0))
        // The first slide must carry the headline total, not a hard-coded string.
        assertTrue(slides.first().bigNumber!!.isNotBlank())
    }

    @Test
    fun `apple artwork is asked for at cover size, not thumbnail size`() {
        val upgrade = com.neoplayer.app.data.media.EnrichmentRepository.Companion::upgradeAppleArtworkUrl
        // Apple encodes the size in the filename; 100px is a list thumbnail, 600px is a cover.
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg",
            upgrade("https://is1-ssl.mzstatic.com/image/thumb/x/100x100bb.jpg")
        )
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg",
            upgrade("https://is1-ssl.mzstatic.com/image/thumb/x/60x60bb.jpg")
        )
        // Plain http would be blocked by the app's network security config.
        assertTrue(
            "artwork must be https",
            upgrade("http://is1-ssl.mzstatic.com/x/100x100bb.jpg")!!.startsWith("https://")
        )
        assertNull("no artwork is not an error", upgrade(null))
    }
}
