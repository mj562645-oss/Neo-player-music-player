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
@Config(sdk = [36], application = Application::class, qualifiers = "w1000dp-h900dp-land-mdpi")
class NowPlayingPanelTest {
    @get:Rule val compose = createComposeRule()
    private val insets = WindowInsets(left = 18.dp, top = 24.dp, right = 10.dp, bottom = 28.dp)
    private val track = TrackEntity(1, title = "Song", artist = "Artist", album = "Album", contentUri = "content://media/1")

    @Composable private fun frame(width: Dp = 960.dp, height: Dp = 650.dp, content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            Box(Modifier.size(width, height).testTag("panel_frame")) {
                NowPlayingPanel(insets = insets, content = content)
            }
        }
    }
    @Composable private fun player(lyricsMode: Boolean, onLyrics: () -> Unit = {}, onPlay: () -> Unit = {}, playing: Boolean = false) {
        NowPlayingScreen(playbackState = PlaybackUiState(currentTrack = track, isPlaying = playing, durationMs = 10_000, positionMs = 1000),
            showRemainingTime = true, artworkMode = ArtworkMode.ALBUM_COVER, onToggleArtworkMode = {}, onDismiss = {},
            onTogglePlayPause = onPlay, onPrevious = {}, onNext = {}, onSeekTo = {}, onToggleShuffle = {},
            onCycleRepeat = {}, onToggleLike = {}, onVolumeChange = {}, onOpenLyrics = onLyrics,
            onOpenEqualizer = {}, onOpenQueue = {}, onOpenTrackOptions = {}, onOpenEditMetadata = {},
            onOpenAudioOutput = {}, lyricsMode = lyricsMode, lyrics = LyricsEntity(1, syncedLrc = "[00:01.00]Test lyric"))
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun assertInsets() {
        val outer = bounds("panel_frame")
        val panel = bounds("now_playing_panel")
        assertEquals(0f, panel.left - outer.left, 1f)
        assertEquals(0f, panel.top - outer.top, 1f)
        assertEquals(0f, outer.right - panel.right, 1f)
        assertEquals(0f, outer.bottom - panel.bottom, 1f)
    }
    @Test fun `ambient panel is full bleed behind status bar without side or bottom margins`() {
        compose.setContent { frame { Box(Modifier.fillMaxSize()) } }
        assertInsets()
    }
    @Test fun `portrait panel is full bleed without changing to a wide presentation`() {
        compose.setContent { frame(380.dp, 800.dp) { player(false) } }
        assertInsets()
        compose.onNodeWithText("Now Playing").assertIsDisplayed()
        val art = bounds("now_playing_artwork")
        assertTrue(bounds("now_playing_drag_handle").top >= bounds("panel_frame").top + 36f)
        assertTrue(art.top >= bounds("now_playing_collapse_button").bottom)
        assertEquals(bounds("now_playing_foreground_safe_area").center.x, art.center.x, 1f)
        assertTrue(art.bottom < bounds("now_playing_track_header").top)
    }
    @Test fun `ambient consumes no inset while descendant foreground protects all system edges`() {
        compose.setContent { frame {
            Box(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
                Box(Modifier.fillMaxSize().testTag("inset_child"))
            }
        } }
        assertInsets()
        val panel = bounds("now_playing_panel")
        val child = bounds("inset_child")
        assertEquals(panel.top + 24f, child.top, 1f)
        assertEquals(panel.left + 18f, child.left, 1f)
        assertEquals(panel.right - 10f, child.right, 1f)
        assertEquals(panel.bottom - 28f, child.bottom, 1f)
    }
    @Test fun `wide lyrics keeps artwork split and controls inside the frame then restores standard player`() {
        var mode by mutableStateOf(true)
        var plays = 0
        compose.setContent { frame { player(mode, { mode = !mode }, { plays++ }) } }
        assertInsets()
        compose.onNodeWithTag("now_playing_artwork").assertIsDisplayed()
        compose.onNodeWithTag("lyrics_line_0").assertIsDisplayed()
        assertTrue(bounds("now_playing_pills").right < bounds("now_playing_lyrics_viewport").left)
        compose.onNodeWithTag("now_playing_play_pause_button").performClick()
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.runOnIdle { assertEquals(1, plays) }
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertDoesNotExist()
        assertTrue(bounds("now_playing_artwork").right < bounds("now_playing_track_header").left)
        assertInsets()
    }
    @Test fun `short landscape keeps custom transport reachable without touching either system bar`() {
        compose.setContent { frame(800.dp, 411.dp) { player(true) } }
        assertInsets()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_play_pause_button").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("now_playing_volume_slider").performScrollTo().assertIsDisplayed()
        val panel = bounds("now_playing_panel")
        assertTrue(bounds("now_playing_volume_slider").bottom <= panel.bottom)
        assertTrue(bounds("now_playing_pills").bottom <= panel.bottom)
    }
    @Test fun `reading mode fades entire control zone without resizing lyric viewport and pause restores it`() {
        var playing by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent { frame(400.dp, 850.dp) { player(true, playing = playing) } }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        val viewport = bounds("now_playing_lyrics_viewport")
        val shadow = bounds("lyrics_control_scrim")
        compose.onNodeWithTag("now_playing_pills").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(3_500)
        compose.waitForIdle()
        compose.onNodeWithTag("now_playing_pills").assertDoesNotExist()
        assertEquals(viewport, bounds("now_playing_lyrics_viewport"))
        assertEquals(shadow, bounds("lyrics_control_scrim"))
        compose.onNodeWithTag("lyrics_control_scrim").assertExists()
        // A reading-surface tap restores the same controls and shadow without changing anchors.
        compose.onNodeWithTag("now_playing_surface").performTouchInput { click(center) }
        // Drain Android's post-touch measure/placement frame, as for pause below. A manually
        // advanced animation clock alone does not guarantee that platform traversal has run.
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("now_playing_pills").assertIsDisplayed()
        assertEquals(shadow, bounds("lyrics_control_scrim"))
        assertEquals(viewport, bounds("now_playing_lyrics_viewport"))
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(3_500)
        compose.waitForIdle()
        compose.onNodeWithTag("now_playing_pills").assertDoesNotExist()
        compose.runOnIdle { playing = false }
        // Resume normal test-clock synchronization after the explicit reading timeout. Android
        // measure/draw work can enqueue a frame after a manually advanced clock's last tick.
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("now_playing_pills").assertIsDisplayed()
    }

    @Test fun `lyric shadow covers full screen width and entire control zone through bottom inset`() {
        compose.setContent { frame(400.dp, 850.dp) { player(true) } }
        val panel = bounds("now_playing_panel")
        val scrim = bounds("lyrics_control_scrim")
        assertEquals(panel.left, scrim.left, 1f)
        assertEquals(panel.right, scrim.right, 1f)
        assertEquals(panel.bottom, scrim.bottom, 1f)
        assertTrue(scrim.height >= bounds("now_playing_stage").height * 0.38f)
        assertTrue(scrim.top < bounds("now_playing_seek_slider").top)
        assertTrue(scrim.bottom > bounds("now_playing_pills").bottom)
    }

}
