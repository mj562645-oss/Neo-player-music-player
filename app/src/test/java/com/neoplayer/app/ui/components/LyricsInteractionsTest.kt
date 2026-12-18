package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.LrcLine
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LyricsInteractionsTest {
    @get:Rule val compose = createComposeRule()
    private val lines = (0..79).map { LrcLine(it * 1_000L, "Line $it") }

    @Test fun `lyrics play control toggles playback and accessible state`() {
        var playing by mutableStateOf(false)
        var calls = 0
        compose.setContent { MaterialTheme {
            LyricsPlayPauseButton(playing, false, true, true, { playing = !playing; calls++ })
        } }
        compose.onNodeWithTag("lyrics_play_pause_button").assertContentDescriptionEquals("Play").performClick()
        compose.onNodeWithTag("lyrics_play_pause_button").assertContentDescriptionEquals("Pause").performClick()
        compose.runOnIdle { assertEquals(2, calls); assertFalse(playing) }
    }

    @Test fun `reduced motion buffering keeps a labelled operable control`() {
        var called = false
        compose.setContent { MaterialTheme { LyricsPlayPauseButton(false, true, true, true, { called = true }) } }
        compose.onNodeWithTag("lyrics_play_pause_button")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Buffering"))
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertTrue(called) }
    }

    @Test fun `no selected song disables lyrics playback`() {
        var called = false
        compose.setContent { MaterialTheme { LyricsPlayPauseButton(false, false, false, true, { called = true }) } }
        compose.onNodeWithTag("lyrics_play_pause_button").assertIsNotEnabled().performClick()
        compose.runOnIdle { assertFalse(called) }
    }

    @Test fun `animated playing control remains visible and clickable`() {
        var called = false
        compose.setContent { MaterialTheme { LyricsPlayPauseButton(true, false, true, false, { called = true }) } }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithTag("lyrics_play_pause_button").assertIsDisplayed().assertContentDescriptionEquals("Pause").performClick()
        compose.runOnIdle { assertTrue(called) }
    }

    @Test fun `active lyric follows forward and backward position changes and tap seeks exact timestamp`() {
        var active by mutableIntStateOf(20)
        var sought = -1L
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(1, lines, active, true, true, 24.sp, 10.dp, Color.White, { sought = it })
        } } }
        compose.onNodeWithTag("lyrics_line_20").assertIsDisplayed().assertIsSelected()
        compose.runOnIdle { active = 22 }
        compose.onNodeWithTag("lyrics_line_22").assertIsDisplayed().assertIsSelected().performClick()
        compose.runOnIdle { assertEquals(22_000L, sought); active = 3 }
        compose.onNodeWithTag("lyrics_line_3").assertIsDisplayed().assertIsSelected()
    }

    @Test fun `manual paused browsing is not snapped back and resume returns to current lyric`() {
        var active by mutableIntStateOf(20)
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(1, lines, active, false, true, 24.sp, 10.dp, Color.White, {})
        } } }
        compose.onNodeWithTag("lyrics_line_20").assertIsDisplayed()
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertIsDisplayed()
        compose.runOnIdle { active = 50 }
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithTag("lyrics_line_50").assertDoesNotExist()
        compose.onNodeWithTag("lyrics_resume_sync").performClick()
        compose.onNodeWithTag("lyrics_line_50").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("lyrics_resume_sync").assertDoesNotExist()
    }

    @Test fun `new track resets manual browsing and follows its own lyric`() {
        var track by mutableLongStateOf(1)
        var active by mutableIntStateOf(20)
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(track, lines, active, false, true, 24.sp, 10.dp, Color.White, {})
        } } }
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertExists()
        compose.runOnIdle { track = 2; active = 0 }
        compose.onNodeWithTag("lyrics_line_0").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("lyrics_resume_sync").assertDoesNotExist()
    }

    @Test fun `explicit scrub resync request overrides manual browsing even while paused`() {
        var request by mutableIntStateOf(0)
        var active by mutableIntStateOf(20)
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(1, lines, active, false, true, 24.sp, 10.dp, Color.White, {}, resyncRequest = request)
        } } }
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertExists()
        compose.runOnIdle { active = 60; request++ }
        compose.onNodeWithTag("lyrics_line_60").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("lyrics_resume_sync").assertDoesNotExist()
    }
    @Test fun `playing lyrics resume following after an idle browsing grace period`() {
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(1, lines, 20, true, true, 24.sp, 10.dp, Color.White, {})
        } } }
        compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeDown(durationMillis = 400) }
        compose.onNodeWithTag("lyrics_resume_sync").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(5_500)
        compose.waitForIdle()
        compose.onNodeWithTag("lyrics_resume_sync").assertDoesNotExist()
        compose.onNodeWithTag("lyrics_line_20").assertIsDisplayed().assertIsSelected()
    }

    @Test fun `next song with an instrumental intro resets to its first lyric before any line is active`() {
        var track by mutableLongStateOf(1)
        var active by mutableIntStateOf(50)
        compose.setContent { MaterialTheme { Box(Modifier.size(320.dp, 300.dp)) {
            SyncedLyricsList(track, lines, active, false, true, 24.sp, 10.dp, Color.White, {})
        } } }
        compose.onNodeWithTag("lyrics_line_50").assertIsDisplayed()
        compose.runOnIdle { track = 2; active = -1 }
        compose.onNodeWithTag("lyrics_line_0").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithTag("lyrics_line_50").assertDoesNotExist()
    }

}
