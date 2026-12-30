package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.screens.NowPlayingScreen
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1000dp-h700dp-land-mdpi")
class WideLyricsLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(id = 1, title = "Song title", artist = "Artist", album = "Album", contentUri = "content://media/external/audio/media/1")
    private val lyrics = LyricsEntity(1, syncedLrc = (0..79).joinToString("\n") { "[${(it / 60).toString().padStart(2, '0')}:${(it % 60).toString().padStart(2, '0')}.00]Line $it" })

    @Composable private fun player(width: Dp = 960.dp, height: Dp = 600.dp, mode: Boolean = true,
        onLyrics: () -> Unit = {}, onPlay: () -> Unit = {}, onSeek: (Long) -> Unit = {},
        position: Long = 20_000L, playing: Boolean = false, reduced: Boolean = true,
        onEq: () -> Unit = {}, onQueue: () -> Unit = {}, onOptions: () -> Unit = {}, onOutput: () -> Unit = {},
        onLike: () -> Unit = {}, onFix: () -> Unit = {}) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = reduced)) {
            Box(Modifier.size(width, height).testTag("frame")) {
                NowPlayingScreen(PlaybackUiState(currentTrack = track, isPlaying = playing, durationMs = 80_000, positionMs = position),
                    true, ArtworkMode.ALBUM_COVER, {}, {}, onPlay, {}, {}, onSeek, {}, {}, onLike, {},
                    onLyrics, onEq, onQueue, onOptions, onAutoFix = onFix,
                    onOpenEditMetadata = {}, onOpenAudioOutput = onOutput, lyricsMode = mode, lyrics = lyrics)
            }
        }
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test fun `window policy supports landscape and portrait tablets but not narrow multiwindow`() {
        assertTrue(useWidePlayerLayout(800.dp, 360.dp))
        assertTrue(useWidePlayerLayout(900.dp, 1200.dp))
        assertFalse(useWidePlayerLayout(400.dp, 300.dp))
        assertFalse(useWidePlayerLayout(700.dp, 1000.dp))
    }

    @Test fun `wide lyrics uses balanced left player and full height right pane`() {
        compose.setContent { player() }
        val stage = bounds("now_playing_stage")
        val pills = bounds("now_playing_pills")
        val pane = bounds("now_playing_lyrics_viewport")
        assertTrue(pills.right < pane.left)
        assertEquals(0.42f, pills.width / (pills.width + pane.width), 0.02f)
        assertEquals(stage.top, pane.top, 1f)
        assertEquals(stage.bottom, pane.bottom, 1f)
        assertEquals(stage.bottom, pills.bottom, 1f)
        assertTrue(bounds("now_playing_artwork").bottom <= bounds("now_playing_track_header").top)
        assertTrue(bounds("now_playing_track_header").bottom <= bounds("now_playing_controls").top)
        assertTrue(bounds("now_playing_controls").bottom <= pills.top)
    }

    @Test fun `wide top label stays visible with handle buttons and song identity`() {
        compose.setContent { player() }
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
        compose.onNodeWithText("Song title").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_drag_handle").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_collapse_button").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_top_options_button").assertIsDisplayed()
        compose.onAllNodesWithTag("now_playing_artwork").assertCountEquals(1)
        compose.onAllNodesWithTag("now_playing_play_pause_button").assertCountEquals(1)
    }

    @Test fun `wide controls do not disappear after playback idle`() {
        compose.setContent { player(playing = true) }
        compose.mainClock.advanceTimeBy(4_000)
        compose.onNodeWithTag("now_playing_play_pause_button").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_volume_slider").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_seek_slider").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsSelected()
    }

    @Test fun `wide pill exits to standard split album view with right controls`() {
        var mode by mutableStateOf(true)
        compose.setContent { player(mode = mode, onLyrics = { mode = !mode }) }
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsNotSelected()
        assertTrue(bounds("now_playing_artwork").right < bounds("now_playing_track_header").left)
        assertTrue(bounds("now_playing_pills").center.x > bounds("frame").center.x)
    }

    @Test fun `short landscape scales artwork and keeps all custom controls visible`() {
        compose.setContent { player(width = 800.dp, height = 411.dp) }
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        listOf("play_pause_button", "seek_slider", "volume_slider", "lyrics_btn", "eq_btn", "queue_btn", "options_btn").forEach {
            assertTrue("$it must remain visible in short landscape", compose.onNodeWithTag("now_playing_$it").isDisplayed())
        }
        assertTrue("Volume must clear the pill bar", bounds("now_playing_volume_slider").bottom <= bounds("now_playing_pills").top)
        compose.onNodeWithContentDescription("Toggle Shuffle").assertIsDisplayed()
        compose.onNodeWithContentDescription("Previous Track").assertIsDisplayed()
        compose.onNodeWithContentDescription("Next Track").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cycle Repeat").assertIsDisplayed()
    }

    @Test fun `same control callbacks work in split mode`() {
        val calls = IntArray(6)
        compose.setContent { player(onPlay = { calls[0]++ }, onEq = { calls[1]++ }, onQueue = { calls[2]++ },
            onOutput = { calls[3]++ }, onLike = { calls[4]++ }, onFix = { calls[5]++ }) }
        listOf("play_pause_button", "eq_btn", "queue_btn", "options_btn", "like_button", "autofix_button").forEach {
            compose.onNodeWithTag("now_playing_$it").performClick()
        }
        compose.runOnIdle { assertArrayEquals(intArrayOf(1, 1, 1, 1, 1, 1), calls) }
    }

    @Test fun `tap seeks actual timestamp and centers lyric in right pane`() {
        var position by mutableStateOf(20_000L)
        compose.setContent { player(position = position, onSeek = { position = it }) }
        compose.onNodeWithTag("lyrics_line_20").assertIsSelected().assertIsDisplayed()
        assertEquals(bounds("now_playing_lyrics_viewport").center.y, bounds("lyrics_line_20").center.y, 2f)
        compose.onNodeWithTag("lyrics_line_21").performClick()
        compose.runOnIdle { assertEquals(21_000L, position) }
        compose.onNodeWithTag("lyrics_line_21").assertIsSelected().assertIsDisplayed()
        assertEquals(bounds("now_playing_lyrics_viewport").center.y, bounds("lyrics_line_21").center.y, 2f)
    }

    @Test fun `portrait retains requested top title and resizing reuses lyric follow state`() {
        var width by mutableStateOf(960.dp)
        var height by mutableStateOf(600.dp)
        compose.setContent { player(width, height) }
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertExists()
        compose.runOnIdle { width = 380.dp; height = 640.dp }
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
        compose.onNodeWithTag("lyrics_resume_sync").assertExists()
        compose.runOnIdle { width = 960.dp; height = 600.dp }
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
        compose.onNodeWithTag("lyrics_resume_sync").performClick()
        compose.onNodeWithTag("lyrics_line_20").assertIsSelected().assertIsDisplayed()
    }

    @Test fun `animated transition finishes with a single player and lyric pane`() {
        var mode by mutableStateOf(false)
        compose.setContent { player(mode = mode, onLyrics = { mode = !mode }, reduced = false) }
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodesWithTag("now_playing_artwork").assertCountEquals(1)
        compose.onAllNodesWithTag("synced_lyrics_list").assertCountEquals(1)
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
    }
    @Test
    @Config(qualifiers = "w900dp-h1200dp-port-mdpi")
    fun `portrait tablet uses split without relying on landscape orientation`() {
        compose.setContent { player(width = 900.dp, height = 1100.dp) }
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
        compose.onNodeWithTag("now_playing_volume_slider").assertIsDisplayed()
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
    }

    @Test fun `large fonts keep pills separate and volume reachable in short window`() {
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current.density
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density, 1.8f)) {
                player(width = 800.dp, height = 411.dp)
            }
        }
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("now_playing_volume_slider").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
    }

    @Test fun `recreation restores manual lyric browsing instead of snapping back`() {
        val restoration = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restoration.setContent { player() }
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("lyrics_resume_sync").assertExists().performClick()
        compose.onNodeWithTag("lyrics_line_20").assertIsSelected().assertIsDisplayed()
    }

}
