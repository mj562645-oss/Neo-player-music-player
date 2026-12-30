package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.ui.screens.NowPlayingLyricsViewport
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LyricsViewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `lyrics keeps screen awake until final reader leaves and restores prior flag`() {
        val view = android.view.View(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())
        val first = LyricsScreenAwake.acquire(view)
        val second = LyricsScreenAwake.acquire(view)
        assertTrue(view.keepScreenOn)
        first(); first()
        assertTrue(view.keepScreenOn)
        second()
        assertFalse(view.keepScreenOn)
        view.keepScreenOn = true
        val release = LyricsScreenAwake.acquire(view)
        release()
        assertTrue(view.keepScreenOn)
    }

    @Test fun `reading controls disappear only after three seconds and pause reveals them`() {
        var playing by mutableStateOf(true)
        lateinit var state: LyricsControlsVisibility
        compose.mainClock.autoAdvance = false
        compose.setContent { state = rememberLyricsControlsVisibility(true, playing, false, 1) }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertTrue(state.visible(true, true, false)) }
        compose.mainClock.advanceTimeBy(2_500)
        compose.runOnIdle { assertTrue(state.visible(true, true, false)) }
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle { assertFalse(state.visible(true, true, false)); playing = false }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertTrue(state.visible(true, false, false)) }
    }

    @Test fun `held slider does not time out and release restarts grace period`() {
        lateinit var state: LyricsControlsVisibility
        compose.mainClock.autoAdvance = false
        compose.setContent { state = rememberLyricsControlsVisibility(true, true, false, 1) }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { state.beginTouch() }
        compose.mainClock.advanceTimeBy(5_000)
        compose.runOnIdle { assertTrue(state.visible(true, true, false)); state.endTouch() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.advanceTimeBy(3_100)
        compose.runOnIdle { assertFalse(state.visible(true, true, false)) }
    }

    @Test fun `buffering normal mode and paused playback always expose controls`() {
        val state = LyricsControlsVisibility()
        state.hide()
        assertTrue(state.visible(false, true, false))
        assertTrue(state.visible(true, true, true))
        assertTrue(state.visible(true, false, false))
        assertFalse(state.visible(true, true, false))
        state.reveal()
        assertTrue(state.visible(true, true, false))
        state.reveal()
        assertTrue(state.visible(true, false, false))
    }

    @Test fun `new song reveals previously hidden controls`() {
        var track by mutableStateOf(1L)
        lateinit var state: LyricsControlsVisibility
        compose.setContent { state = rememberLyricsControlsVisibility(true, true, false, track) }
        compose.runOnIdle { state.hide(); track = 2L }
        compose.runOnIdle { assertTrue(state.visible(true, true, false)) }
    }

    @Test fun `background touch reveals controls without consuming child clicks`() {
        val state = LyricsControlsVisibility()
        var clicks = 0
        compose.setContent { Box(Modifier.size(300.dp).lyricsControlTouches(state, true, false)) {
            androidx.compose.material3.TextButton(onClick = { clicks++ }, modifier = Modifier.testTag("child")) {
                androidx.compose.material3.Text("Seek")
            }
        } }
        compose.runOnIdle { state.hide() }
        compose.onNodeWithTag("child").performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, clicks); assertTrue(state.visible(true, true, false)) }
    }

    @Composable private fun stage(progress: Float, showControls: Boolean = true, short: Boolean = false) {
        MorphingPlayerStage(progress, 180.dp, Modifier.size(320.dp, if (short) 240.dp else 600.dp).testTag("stage"),
            artwork = { Box(Modifier.fillMaxSize().testTag("art")) },
            metadata = { Box(Modifier.fillMaxWidth().height(64.dp).testTag("header")) },
            lyrics = { Box(Modifier.fillMaxSize().testTag("viewport")) },
            controls = { if (showControls) Box(Modifier.fillMaxWidth().height(180.dp).testTag("transport")) },
            pills = { Box(Modifier.fillMaxWidth().height(48.dp).testTag("pills")) })
    }

    @Test fun `single artwork morphs from centered hero to forty eight dp sticky thumbnail`() {
        var progress by mutableFloatStateOf(0f)
        compose.setContent { stage(progress) }
        // The test window can be shorter than 600dp; the hero must shrink to reserve transport.
        compose.onNodeWithTag("art").assertWidthIsAtLeast(120.dp)
        compose.runOnIdle { progress = 1f }
        compose.onNodeWithTag("art").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        val frame = compose.onNodeWithTag("stage").fetchSemanticsNode().boundsInRoot
        val art = compose.onNodeWithTag("art").fetchSemanticsNode().boundsInRoot
        assertEquals(frame.left, art.left, 0.5f)
        assertEquals(frame.top, art.top, 0.5f)
        compose.onAllNodesWithTag("art").assertCountEquals(1)
    }

    @Test fun `hiding transport never resizes lyrics or moves persistent pills`() {
        var visible by mutableStateOf(true)
        compose.setContent { stage(1f, visible) }
        val before = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val pills = compose.onNodeWithTag("pills").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { visible = false }
        assertEquals(before, compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot)
        assertEquals(pills, compose.onNodeWithTag("pills").fetchSemanticsNode().boundsInRoot)
    }

    @Test fun `short window constrains transport below sticky header and above pills`() {
        compose.setContent { stage(1f, short = true) }
        val header = compose.onNodeWithTag("header").fetchSemanticsNode().boundsInRoot
        val controls = compose.onNodeWithTag("transport").fetchSemanticsNode().boundsInRoot
        val pills = compose.onNodeWithTag("pills").fetchSemanticsNode().boundsInRoot
        assertTrue(controls.top >= header.bottom)
        assertTrue(controls.bottom <= pills.top)
    }

    @Test fun `synced viewport uses real line timestamps for seeking`() {
        var sought = -1L
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 400.dp)) {
            NowPlayingLyricsViewport(1, LyricsEntity(1, syncedLrc = "[00:01.25]First\n[00:03.50]Second"),
                3_600, false, false, true, 0, { sought = it }, {}, {})
        } } }
        compose.onNodeWithTag("lyrics_line_1").assertIsSelected().performClick()
        compose.runOnIdle { assertEquals(3_500L, sought) }
    }

    @Test fun `new track never displays previous song lyrics or stale seek targets`() {
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 400.dp)) {
            NowPlayingLyricsViewport(2, LyricsEntity(1, syncedLrc = "[00:01.00]Wrong song"),
                2_000, false, false, true, 0, {}, {}, {})
        } } }
        compose.onNodeWithText("Wrong song").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_fetch_lyrics").assertIsDisplayed()
    }

    @Test fun `plain lyrics stay readable without fabricated seek targets`() {
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 400.dp)) {
            NowPlayingLyricsViewport(1, LyricsEntity(1, plainLyrics = "Plain words"),
                2_000, false, false, true, 0, {}, {}, {})
        } } }
        compose.onNodeWithText("Plain words").assertIsDisplayed().assertHasNoClickAction()
    }

    @Test fun `empty view preserves find and studio actions and loading explanation`() {
        var fetching by mutableStateOf(false)
        var tools = 0
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 400.dp)) {
            NowPlayingLyricsViewport(1, null, 0, false, fetching, true, 0, {}, { fetching = true }, { tools++ })
        } } }
        compose.onNodeWithTag("now_playing_fetch_lyrics").performClick()
        compose.onNodeWithText("Finding lyrics…").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_lyrics_tools").performClick()
        compose.runOnIdle { assertEquals(1, tools) }
    }
    @Composable private fun player(mode: Boolean, onLyrics: () -> Unit, onPlay: () -> Unit = {}) {
        com.neoplayer.app.ui.theme.NeoPlayerTheme(com.neoplayer.app.ui.theme.NeoThemeConfig(reducedMotion = true)) {
            com.neoplayer.app.ui.screens.NowPlayingScreen(
                playbackState = com.neoplayer.app.playback.PlaybackUiState(currentTrack = com.neoplayer.app.data.local.TrackEntity(
                    id = 1, title = "Test song", artist = "Artist", album = "Album", contentUri = "content://media/external/audio/media/1")),
                showRemainingTime = true,
                artworkMode = com.neoplayer.app.ui.theme.ArtworkMode.ALBUM_COVER,
                onToggleArtworkMode = {}, onDismiss = {}, onTogglePlayPause = onPlay,
                onPrevious = {}, onNext = {}, onSeekTo = {}, onToggleShuffle = {}, onCycleRepeat = {},
                onToggleLike = {}, onVolumeChange = {}, onOpenLyrics = onLyrics, onOpenEqualizer = {},
                onOpenQueue = {}, onOpenTrackOptions = {}, onOpenEditMetadata = {}, onOpenAudioOutput = {},
                lyricsMode = mode)
        }
    }

    @Test fun `real player pill toggles integrated view and preserves one surface and artwork`() {
        var mode by mutableStateOf(false)
        compose.setContent { player(mode, { mode = !mode }) }
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsNotSelected().performClick()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsSelected()
        val compactHeader = compose.onNodeWithTag("now_playing_track_header").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("now_playing_artwork").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        val readingArea = compose.onNodeWithTag("now_playing_lyrics_viewport").fetchSemanticsNode().boundsInRoot
        // Header height follows the real font metrics; only the thumbnail has a fixed 48dp spec.
        assertTrue("Sticky metadata must not overlap the reading area", compactHeader.bottom <= readingArea.top)
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertIsDisplayed()
        compose.onAllNodesWithTag("now_playing_surface").assertCountEquals(1)
        compose.onAllNodesWithTag("now_playing_artwork").assertCountEquals(1)
        compose.onNodeWithTag("now_playing_lyrics_btn").performClick()
        compose.onNodeWithTag("now_playing_lyrics_btn").assertIsNotSelected()
        compose.onNodeWithTag("now_playing_lyrics_viewport").assertDoesNotExist()
    }

    @Test fun `real lyrics player keeps original play seek volume and four pill controls`() {
        var calls = 0
        compose.setContent { player(true, {}, { calls++ }) }
        compose.onNodeWithTag("now_playing_play_pause_button").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, calls) }
        compose.onNodeWithTag("now_playing_seek_slider").assertIsDisplayed()
        compose.onNodeWithTag("now_playing_volume_slider").assertIsDisplayed()
        listOf("lyrics", "eq", "queue", "options").forEach {
            compose.onNodeWithTag("now_playing_${it}_btn").assertIsDisplayed()
        }
        compose.onNodeWithTag("now_playing_autofix_button").assertExists()
        compose.onNodeWithTag("now_playing_more_button", useUnmergedTree = true).assertExists()
    }

}
