package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.media.LrcParser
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
        assertEquals(
            YouTubeAudioRepository.UA_WEB,
            YouTubeAudioRepository.selectUserAgentForStreamUrl("https://aac.saavncdn.com/123/song_320.mp4")
        )
    }
}
