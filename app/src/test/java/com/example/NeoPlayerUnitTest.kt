package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.media.EmbeddedLyricsParser
import com.example.data.media.LrcParser
import com.example.data.media.NeoFileDeduplicator
import com.example.data.media.NeoSonicCurator
import com.example.data.media.NeoVibeProfile
import com.example.data.media.YouTubeAudioRepository
import com.example.playback.EqPresets
import com.example.playback.SleepTimerOption
import com.example.ui.theme.BackgroundStyle
import com.example.ui.theme.DominantColorExtractor
import com.example.ui.theme.NeoPalettes
import com.example.ui.theme.NeoThemeConfig
import org.junit.Assert.assertEquals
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
    fun `youtube sign-in-free url extractor and title cleaner parse cleanly`() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeAudioRepository.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&pp=ygU")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeAudioRepository.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?si=test")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeAudioRepository.extractYouTubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ")
        )

        val (artist, title) = YouTubeAudioRepository.cleanSongTitleAndArtist(
            rawTitle = "Burna Boy - City Boys (Official Music Video)",
            fallbackChannel = "BurnaBoyVEVO"
        )
        assertEquals("Burna Boy", artist)
        assertEquals("City Boys", title)

        val (topicArtist, topicTitle) = YouTubeAudioRepository.cleanSongTitleAndArtist(
            rawTitle = "Nights [Official Audio]",
            fallbackChannel = "Frank Ocean - Topic"
        )
        assertEquals("Frank Ocean", topicArtist)
        assertEquals("Nights", topicTitle)

        assertEquals(
            YouTubeAudioRepository.UA_ANDROID_VR,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://rr2---sn-abc.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140")
        )
        assertEquals(
            YouTubeAudioRepository.UA_IOS,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://rr2---sn-abc.googlevideo.com/videoplayback?c=IOS&itag=140")
        )
        // Plain media hosts (Saavn/Akamai) now use a browser UA, never an InnerTube client UA.
        assertEquals(
            YouTubeAudioRepository.UA_BROWSER,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://aac.saavncdn.com/123/song_320.mp4")
        )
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
    fun `saavn bitrate variants keep the real cdn stem and end with the raw url`() {
        val variants = YouTubeAudioRepository.saavnBitrateVariants(
            "https://aac.saavncdn.com/248/x_saavncdn/abc_96.mp4"
        )
        assertEquals("https://aac.saavncdn.com/248/x_saavncdn/abc_320.mp4", variants.first().url)
        assertEquals(320_000, variants.first().bitrate)
        assertTrue(variants.any { it.url.endsWith("/abc_160.mp4") })
        assertEquals(
            "https://aac.saavncdn.com/248/x_saavncdn/abc_96.mp4",
            variants.last().url
        )

        // When the catalogue url IS one of the generated variants it is not probed twice,
        // but it is still always part of the candidate list.
        val already320 = YouTubeAudioRepository.saavnBitrateVariants(
            "https://aac.saavncdn.com/9/abc_320.mp4"
        )
        assertTrue(already320.any { it.url == "https://aac.saavncdn.com/9/abc_320.mp4" })
        assertEquals(already320.size, already320.distinctBy { it.url }.size)

        // Non-CDN urls (no .mp4 file name) are never rewritten: only the raw url is returned.
        val foreign = YouTubeAudioRepository.saavnBitrateVariants("https://example.com/audio/track")
        assertEquals(1, foreign.size)
        assertEquals("https://example.com/audio/track", foreign.first().url)

        // No url is ever probed twice.
        assertEquals(variants.size, variants.distinctBy { it.url }.size)
    }

    @Test
    fun `playback ui state starts idle with no buffering and no error`() {
        val state = com.example.playback.PlaybackUiState()
        assertEquals(false, state.isBuffering)
        assertNull(state.playbackError)
    }

    @Test
    fun `signed googlevideo urls keep their client ua while proxied and saavn urls use a browser ua`() {
        // Signed CDN urls must keep the exact InnerTube client that minted them (else 403).
        assertEquals(
            YouTubeAudioRepository.UA_ANDROID_VR,
            YouTubeAudioRepository.selectUserAgentForStreamUrl(
                "https://rr2---sn-abc.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140"
            )
        )
        assertEquals(
            YouTubeAudioRepository.UA_IOS,
            YouTubeAudioRepository.selectUserAgentForStreamUrl(
                "https://rr2---sn-abc.googlevideo.com/videoplayback?c=IOS&itag=140"
            )
        )
        // Proxied mirrors + Saavn/Akamai are ordinary media hosts -> browser UA.
        assertEquals(
            YouTubeAudioRepository.UA_BROWSER,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://inv.nadeko.net/latest_version?id=dQw4w9WgXcQ&itag=140")
        )
        assertEquals(
            YouTubeAudioRepository.UA_BROWSER,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://aac.saavncdn.com/248/abc_96.mp4")
        )
    }
}
