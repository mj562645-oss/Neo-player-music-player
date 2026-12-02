package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.media.EmbeddedLyricsParser
import com.example.data.media.LrcParser
import com.example.data.media.NeoFileDeduplicator
import com.example.data.media.NeoSonicCurator
import com.example.data.media.NeoVibeProfile
import com.example.data.media.CatalogProvider
import com.example.data.media.CatalogStream
import com.example.data.media.CatalogTrack
import com.example.data.media.DownloadStatus
import com.example.data.media.OnlineMusicRepository
import com.example.data.media.OpenCatalogRepository
import com.example.playback.EqPresets
import com.example.playback.SleepTimerOption
import com.example.ui.theme.BackgroundStyle
import com.example.ui.theme.DominantColorExtractor
import com.example.ui.theme.NeoPalettes
import com.example.ui.theme.NeoThemeConfig
import com.example.data.media.EnrichmentRepository
import com.example.data.media.SongMatchCandidate
import com.example.ui.screens.buildLetterAnchors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals(5, EqPresets.all.size)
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
        assertTrue(mixes.any { it.description.contains("Made for you by Neo") })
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
        val state = com.example.playback.PlaybackUiState()
        assertEquals(false, state.isBuffering)
        assertNull(state.playbackError)
    }

    @Test
    fun `only creative commons catalogues may authorise a download`() {
        // Deezer publishes 30-second previews for in-app playback only.
        val deezer = CatalogProvider.DEEZER
        assertTrue(deezer.allowsStreaming)
        assertFalse(deezer.allowsDownload)
        assertTrue(deezer.previewOnly)

        // Apple Music is catalogue/artwork only — its preview clips are not licensed to us.
        val apple = CatalogProvider.ITUNES
        assertFalse(apple.allowsStreaming)
        assertFalse(apple.allowsDownload)

        // Jamendo and Openverse are Creative Commons and explicitly allow both.
        listOf(CatalogProvider.JAMENDO, CatalogProvider.OPENVERSE).forEach { provider ->
            assertTrue(
                provider.displayName + " should allow streaming",
                provider.allowsStreaming
            )
            assertTrue(
                provider.displayName + " should allow downloads",
                provider.allowsDownload
            )
            assertFalse(provider.previewOnly)
        }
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
    fun `a creative commons row is playable and downloadable`() {
        val cc = CatalogTrack(
            id = "jamendo:42",
            provider = CatalogProvider.JAMENDO,
            title = "Open Road",
            artist = "Some CC Artist",
            licenseName = "Creative Commons",
            downloadUrl = "https://prod-1.storage.jamendo.com/x.mp3",
            stream = CatalogStream("https://prod-1.storage.jamendo.com/x.mp3", "audio/mpeg", "mp3"),
            cacheKey = "jamendo:42"
        )
        assertTrue(cc.canPlay)
        assertTrue(cc.canDownload)
        assertEquals("Creative Commons", cc.licenseLabel)
    }

    @Test
    fun `a metadata only row offers neither playback nor download`() {
        val apple = CatalogTrack(
            id = "itunes:7",
            provider = CatalogProvider.ITUNES,
            title = "Nights",
            artist = "Frank Ocean",
            cacheKey = "itunes:7"
        )
        assertFalse(apple.canPlay)
        assertFalse(apple.canDownload)
        assertTrue(apple.licenseLabel.isNotBlank())
    }

    @Test
    fun `itunes artwork is upscaled to 600px and other urls are untouched`() {
        assertEquals(
            "https://is1.mzstatic.com/image/thumb/x/600x600bb.jpg",
            OpenCatalogRepository.upscaleItunesArtwork(
                "https://is1.mzstatic.com/image/thumb/x/100x100bb.jpg"
            )
        )
        assertEquals("", OpenCatalogRepository.upscaleItunesArtwork(""))
        assertEquals(
            "https://example.com/cover.png",
            OpenCatalogRepository.upscaleItunesArtwork("https://example.com/cover.png")
        )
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
        val a = com.example.data.media.DownloadManager.buildRequestKey("deezer", "1234", "Song", "Artist")
        val b = com.example.data.media.DownloadManager.buildRequestKey("Deezer", "1234", "Song", "Artist")
        assertEquals("deezer:1234", a)
        assertEquals("provider casing must not fork the key", a, b)
        assertNotEquals(
            a,
            com.example.data.media.DownloadManager.buildRequestKey("jamendo", "1234", "Song", "Artist")
        )
    }

    @Test
    fun `download human readable sizes stay in sensible units`() {
        assertEquals("0 KB", com.example.data.media.DownloadManager.humanBytes(0L))
        assertEquals("512 KB", com.example.data.media.DownloadManager.humanBytes(524_288L))
        assertEquals("1.5 MB", com.example.data.media.DownloadManager.humanBytes(1_572_864L))
        assertEquals("2.00 GB", com.example.data.media.DownloadManager.humanBytes(2_147_483_648L))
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
        val preview = com.example.data.media.OnlineTrack(
            id = "x",
            providerId = "deezer",
            providerName = "Deezer",
            title = "T",
            artist = "A",
            isPreview = true
        )
        assertEquals("Deezer · 30s preview", preview.displaySource)

        val cc = com.example.data.media.OnlineTrack(
            id = "y",
            providerId = "jamendo",
            providerName = "Jamendo",
            title = "T",
            artist = "A",
            canDownload = true
        )
        assertEquals("Jamendo · downloadable", cc.displaySource)

        val discovery = com.example.data.media.OnlineTrack(
            id = "z",
            providerId = "itunes",
            providerName = "Apple Music",
            title = "T",
            artist = "A",
            isDiscoveryOnly = true
        )
        assertEquals("Apple Music · catalogue only", discovery.displaySource)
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


    @Test
    fun `internet archive rows are downloadable and labelled by their real licence`() {
        val archive = CatalogTrack(
            id = "archive:item1",
            provider = CatalogProvider.ARCHIVE,
            title = "Open Recording",
            artist = "Public Domain Artist",
            licenseName = OpenCatalogRepository.archiveLicenseName(
                "http://creativecommons.org/licenses/by-nc-sa/4.0/"
            ),
            downloadUrl = "https://archive.org/download/item1/track.flac",
            stream = CatalogStream(
                "https://archive.org/download/item1/track.flac",
                "audio/flac",
                "flac"
            ),
            cacheKey = "archive:item1"
        )
        assertTrue(archive.canPlay)
        assertTrue(archive.canDownload)
        assertEquals("Creative Commons BY-NC-SA", archive.licenseLabel)
    }

    @Test
    fun `archive licence urls map to readable names`() {
        fun name(url: String) = OpenCatalogRepository.archiveLicenseName(url)
        assertEquals(
            "Public Domain",
            name("http://creativecommons.org/publicdomain/mark/1.0/")
        )
        assertEquals(
            "Creative Commons BY",
            name("https://creativecommons.org/licenses/by/4.0/")
        )
        assertEquals(
            "Creative Commons BY-SA",
            name("https://creativecommons.org/licenses/by-sa/3.0/deed.en")
        )
        assertEquals("Open licence", name("https://example.com/some/licence"))
        assertEquals("Open licence", name(""))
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
}
