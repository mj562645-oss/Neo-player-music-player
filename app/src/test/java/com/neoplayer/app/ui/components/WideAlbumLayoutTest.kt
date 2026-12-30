package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.screens.NowPlayingScreen
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1000dp-h700dp-land-mdpi")
class WideAlbumLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(id = 1, title = "Test song", artist = "Artist", album = "Album", contentUri = "content://media/external/audio/media/1")

    @Composable private fun player(
        width: Dp = 960.dp, height: Dp = 600.dp, mode: Boolean = false,
        reduced: Boolean = true, onLyrics: () -> Unit = {}, onAction: (String) -> Unit = {},
        onSeek: (Long) -> Unit = {}, onVolume: (Float) -> Unit = {}, playing: Boolean = false,
        current: TrackEntity = track, queueMode: Boolean = false
    ) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = reduced)) {
            Box(Modifier.size(width, height).testTag("frame")) {
                NowPlayingScreen(
                    playbackState = PlaybackUiState(currentTrack = current, durationMs = 100_000, positionMs = 5_000, isPlaying = playing),
                    showRemainingTime = false, artworkMode = ArtworkMode.ALBUM_COVER,
                    onToggleArtworkMode = {}, onDismiss = { onAction("collapse") },
                    onTogglePlayPause = { onAction("play") }, onPrevious = { onAction("previous") },
                    onNext = { onAction("next") }, onSeekTo = onSeek,
                    onToggleShuffle = { onAction("shuffle") }, onCycleRepeat = { onAction("repeat") },
                    onToggleLike = { onAction("like") }, onVolumeChange = onVolume,
                    onOpenLyrics = onLyrics, onOpenEqualizer = { onAction("eq") },
                    onOpenQueue = { onAction("queue") }, onOpenTrackOptions = { onAction("options") },
                    onAutoFix = { onAction("fix") }, onOpenFixSheet = { onAction("fix-options") },
                    onOpenEditMetadata = {}, onOpenAudioOutput = { onAction("output") }, lyricsMode = mode,
                    queueMode = queueMode, queueContent = { Box(Modifier.size(400.dp).testTag("embedded_queue_test")) },
                    lyrics = LyricsEntity(1, syncedLrc = "[00:01.00]First line\n[00:05.00]Second line"))
            }
        }
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test fun `album art is large square centered in left half and controls fill equal right half`() {
        compose.setContent { player() }
        // Stage now includes the full-width scrim; content retains its original 24dp gutters.
        val frame = bounds("now_playing_stage")
        val stage = androidx.compose.ui.geometry.Rect(frame.left + 24f, frame.top, frame.right - 24f, frame.bottom)
        val art = bounds("now_playing_artwork")
        val header = bounds("now_playing_track_header")
        val pills = bounds("now_playing_pills")
        assertEquals(stage.left + pills.width / 2f, art.center.x, 1f)
        assertEquals(stage.center.y, art.center.y, 1f)
        assertEquals(art.width, art.height, 1f)
        assertTrue(art.width >= 250f)
        assertEquals((stage.width - 28f) / 2f, pills.width, 1f)
        assertEquals(stage.right, pills.right, 1f)
        assertEquals(pills.left, header.left, 1f)
        assertTrue(art.right < header.left)
        assertTrue(header.bottom <= bounds("now_playing_controls").top)
        assertTrue(bounds("now_playing_controls").bottom <= pills.top)
        assertEquals(stage.bottom, pills.bottom, 1f)
    }

    @Test fun `wide standard mode retains centered source label and floating chrome`() {
        compose.setContent { player() }
        compose.onNodeWithText("Album").assertIsDisplayed()
        compose.onNodeWithText("Test song").assertIsDisplayed()
        compose.onNodeWithText("MP3").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_drag_handle").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_collapse_button").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_top_options_button").assertIsDisplayed()
        assertTrue(bounds("now_playing_track_header").top >= bounds("now_playing_top_options_button").bottom)
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsNotSelected()
    }

    @Test fun `short standard landscape keeps artwork volume and complete transport visible`() {
        compose.setContent { player(width = 800.dp, height = 411.dp) }
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed().assertHeightIsAtLeast(160.dp)
        listOf("seek_slider", "play_pause_button", "volume_slider", "lyrics_btn", "eq_btn", "queue_btn", "options_btn").forEach {
            compose.onNodeWithTag("now_playing_$it").assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Toggle Shuffle").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cycle Repeat").assertDoesNotExist()
        listOf("Previous Track", "Next Track").forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed()
        }
        assertTrue(bounds("now_playing_volume_slider").bottom <= bounds("now_playing_pills").top)
        compose.onNodeWithText("-1:35").assertIsDisplayed()
    }

    @Test fun `original actions seek and volume still use one callback owner`() {
        val actions = mutableListOf<String>()
        var sought = -1L
        var volume = -1f
        compose.setContent { player(onAction = { actions.add(it) }, onSeek = { sought = it }, onVolume = { volume = it }) }
        listOf("play_pause_button", "like_button", "autofix_button", "eq_btn", "queue_btn", "options_btn").forEach {
            compose.onNodeWithTag("now_playing_$it").performClick()
        }
        compose.onNodeWithContentDescription("Toggle Shuffle").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cycle Repeat").assertDoesNotExist()
        listOf("Previous Track", "Next Track").forEach {
            compose.onNodeWithContentDescription(it).performClick()
        }
        compose.onNodeWithTag("now_playing_top_options_button").performClick()
        compose.onNodeWithTag("now_playing_collapse_button").performClick()
        compose.onNodeWithTag("now_playing_seek_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.onNodeWithTag("now_playing_volume_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0.25f) }
        compose.runOnIdle {
            assertEquals(listOf("play", "like", "fix", "eq", "queue", "output", "previous", "next", "options", "collapse"), actions)
            assertEquals(50_000L, sought)
            assertEquals(0.25f, volume, 0.001f)
        }
    }

    @Test fun `lyrics pill moves controls left shrinks art and opens right lyrics then returns`() {
        var mode by mutableStateOf(false)
        compose.setContent { player(mode = mode, onLyrics = { mode = !mode }) }
        val largeArt = bounds("now_playing_artwork").width
        val rightPills = bounds("now_playing_pills")
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsSelected()
        compose.onNodeWithTag("lyrics_line_1").assertIsSelected().assertIsDisplayed()
        assertTrue(bounds("now_playing_artwork").width < largeArt)
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
        compose.onAllNodesWithTag("now_playing_artwork").assertCountEquals(1)
        compose.onAllNodesWithTag("now_playing_play_pause_button").assertCountEquals(1)
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        assertEquals(rightPills, bounds("now_playing_pills"))
        assertEquals(largeArt, bounds("now_playing_artwork").width, 1f)
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertDoesNotExist()
    }

    @Test fun `animated toggle keeps single nodes and returns to right column`() {
        var mode by mutableStateOf(false)
        compose.setContent { player(mode = mode, reduced = false, onLyrics = { mode = !mode }) }
        val initialArt = bounds("now_playing_artwork")
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodesWithTag("now_playing_artwork").assertCountEquals(1)
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(initialArt, bounds("now_playing_artwork"))
        compose.onAllNodesWithTag("now_playing_play_pause_button").assertCountEquals(1)
    }

    @Test fun `resizing to portrait restores unchanged centered standard view and top title`() {
        var width by mutableStateOf(960.dp)
        var height by mutableStateOf(600.dp)
        compose.setContent { player(width, height) }
        compose.runOnIdle { width = 380.dp; height = 640.dp }
        compose.onNodeWithText("Album").assertIsDisplayed()
        assertEquals(bounds("frame").center.x, bounds("now_playing_artwork").center.x, 1f)
        assertTrue(bounds("now_playing_artwork").bottom < bounds("now_playing_track_header").top)
        compose.runOnIdle { width = 960.dp; height = 600.dp }
        compose.onNodeWithText("Album").assertIsDisplayed()
        assertTrue(bounds("now_playing_artwork").right < bounds("now_playing_track_header").left)
    }

    @Test
    @Config(qualifiers = "w900dp-h1200dp-port-mdpi")
    fun `portrait tablet uses equal album and control columns`() {
        compose.setContent { player(width = 900.dp, height = 1100.dp) }
        // Stage now includes the full-width scrim; content retains its original 24dp gutters.
        val frame = bounds("now_playing_stage")
        val stage = androidx.compose.ui.geometry.Rect(frame.left + 24f, frame.top, frame.right - 24f, frame.bottom)
        val art = bounds("now_playing_artwork")
        val pills = bounds("now_playing_pills")
        assertEquals(stage.center.y, art.center.y, 1f)
        assertEquals(stage.left + pills.width / 2f, art.center.x, 1f)
        assertTrue(art.right < pills.left)
        compose.onNodeWithTag("now_playing_volume_slider").assertIsDisplayed()
    }

    @Test fun `large text preserves artwork and pills while volume remains reachable`() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.8f)) {
                player(width = 800.dp, height = 411.dp)
            }
        }
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_volume_slider").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("now_playing_artwork").right < bounds("now_playing_pills").left)
    }

    @Test fun `playing standard wide controls stay visible after idle`() {
        compose.setContent { player(playing = true) }
        compose.mainClock.advanceTimeBy(4_000)
        compose.onNodeWithTag("now_playing_play_pause_button").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_seek_slider").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_volume_slider").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsNotSelected()
    }
    @Test fun `one background node survives cover lyrics and queue switches`() {
        var mode by mutableStateOf(false)
        var queue by mutableStateOf(false)
        compose.setContent { player(mode=mode, queueMode=queue) }
        val mesh = compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id
        val area = bounds("now_playing_orbit_background")
        compose.runOnIdle { mode=true }
        compose.onAllNodesWithTag("now_playing_orbit_background").assertCountEquals(1)
        assertEquals(mesh,compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id)
        compose.runOnIdle { queue=true }
        compose.onNodeWithTag("embedded_queue_test").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_artwork").assertDoesNotExist()
        assertEquals(mesh,compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id)
        assertEquals(area,bounds("now_playing_orbit_background"))
        compose.runOnIdle { queue=false; mode=false }
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed()
        assertEquals(mesh,compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id)
    }

    @Test fun `immersive artwork has no foreground card and atmosphere survives reading modes`() {
        var mode by mutableStateOf(false)
        var queue by mutableStateOf(false)
        compose.setContent { player(width=411.dp,height=650.dp,mode=mode,queueMode=queue) }
        compose.onNodeWithTag("now_playing_artwork_curtain").assertDoesNotExist()
        compose.onNodeWithTag("soft_album_cover").assertDoesNotExist()
        compose.onNodeWithTag("immersive_album_environment").assertIsDisplayed()
        val environment = compose.onNodeWithTag("immersive_album_environment").fetchSemanticsNode().id
        val mesh = compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id
        compose.runOnIdle { mode=true }
        compose.onNodeWithTag("soft_album_cover").assertIsDisplayed()
        assertEquals(environment,compose.onNodeWithTag("immersive_album_environment").fetchSemanticsNode().id)
        compose.runOnIdle { queue=true }
        compose.onNodeWithTag("embedded_queue_test").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_artwork_curtain").assertDoesNotExist()
        assertEquals(mesh,compose.onNodeWithTag("now_playing_orbit_background").fetchSemanticsNode().id)
        compose.onAllNodesWithTag("now_playing_orbit_background").assertCountEquals(1)
        assertEquals(bounds("now_playing_surface"),bounds("now_playing_orbit_background"))
    }

    @Test fun `moody mesh stays below status and never moves foreground controls`() {
        var current by mutableStateOf(track.copy(dominantColorArgb=0xFFFF2200.toInt(),secondaryColorArgb=0xFFEE5511.toInt()))
        compose.mainClock.autoAdvance=false
        compose.setContent {player(reduced=false,current=current)}
        compose.mainClock.advanceTimeBy(700)
        val tags=listOf("now_playing_artwork","now_playing_track_header","now_playing_controls","now_playing_seek_slider",
            "now_playing_play_pause_button","now_playing_volume_slider","now_playing_pills","now_playing_collapse_button","now_playing_top_options_button")
        val before=tags.associateWith {bounds(it)}
        compose.runOnIdle {current=current.copy(dominantColorArgb=0xFF334466.toInt(),secondaryColorArgb=0xFF778899.toInt())}
        compose.mainClock.advanceTimeBy(2200)
        tags.forEach {assertEquals("Background moved $it",before[it],bounds(it))}
        assertEquals(bounds("now_playing_surface"),bounds("now_playing_orbit_background"))
        compose.onNodeWithContentDescription("Toggle Shuffle").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cycle Repeat").assertDoesNotExist()
    }
}
