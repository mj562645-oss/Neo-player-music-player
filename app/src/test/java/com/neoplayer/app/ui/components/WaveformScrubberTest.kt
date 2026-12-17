package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class WaveformScrubberTest {
    @get:Rule val compose = createComposeRule()
    @Composable private fun wave(duration: Long = 100_000L, playing: Boolean = false, seek: (Long) -> Unit = {}) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            WaveformScrubber("song", 10_000L, duration, playing, seek, Modifier.width(320.dp))
        }
    }
    @Test fun `tap jumps once to touched fraction`() {
        val seeks = mutableListOf<Long>()
        compose.setContent { wave(seek = { seeks += it }) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, seeks.size); assertEquals(50_000.0, seeks.single().toDouble(), 500.0) }
    }
    @Test fun `drag previews timestamps but seeks only once on release`() {
        val seeks = mutableListOf<Long>()
        compose.setContent { wave(seek = { seeks += it }) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput {
            down(center.copy(x = width * 0.25f)); moveTo(center.copy(x = width * 0.75f))
        }
        compose.runOnIdle { assertTrue(seeks.isEmpty()) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("1:15")
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, seeks.size); assertEquals(75_000.0, seeks.single().toDouble(), 500.0) }
    }
    @Test fun `cancelled drag restores live timestamp and does not seek`() {
        var seeks = 0
        compose.setContent { wave(seek = { seeks++ }) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { down(center); moveTo(centerRight); cancel() }
        compose.runOnIdle { assertEquals(0, seeks) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:10")
    }
    @Test fun `accessibility progress clamps endpoint and commits immediately`() {
        var sought = -1L
        compose.setContent { wave(seek = { sought = it }) }
        compose.onNodeWithTag("now_playing_seek_slider").performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(1.5f)) }
        compose.runOnIdle { assertEquals(100_000L, sought) }
    }
    @Test fun `unknown duration disables seeking and never divides by zero`() {
        var seeks = 0
        compose.setContent { wave(duration = 0L, seek = { seeks++ }) }
        compose.onNodeWithTag("now_playing_seek_slider").assertIsNotEnabled()
            .performSemanticsAction(SemanticsActions.SetProgress) { assertFalse(it(0.5f)) }
        compose.runOnIdle { assertEquals(0, seeks) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:00")
    }
    @Test fun `track change cancels old drag without seeking the replacement song`() {
        var key by mutableStateOf("one"); var seeks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            WaveformScrubber(key, 10_000, 100_000, false, { seeks++ })
        } }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { down(center); moveTo(centerRight) }
        compose.runOnIdle { key = "two" }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { up() }
        compose.runOnIdle { assertEquals(0, seeks) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:10")
    }
    @Test fun `playback appearance follows selected mode without resetting content`() {
        var dark by mutableStateOf(false); var ink = Color.Unspecified; var canvas = Color.Unspecified
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            AdaptiveArtworkTheme(null, "cover", followAppearance = true) {
                val scheme = MaterialTheme.colorScheme
                SideEffect { ink = scheme.onSurface; canvas = scheme.background }
                Text("Playback")
            }
        } }
        compose.runOnIdle { assertEquals(NeoLightTokens.ink, ink); assertEquals(Color(0xFFF8F8FA), canvas); dark = true }
        compose.runOnIdle { assertEquals(Color.White, ink); assertEquals(Color(0xFF0E0E12), canvas) }
    }
    @Test fun `fade is 155dp high and has no click action`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { DockBottomFade() } }
        compose.onNodeWithTag("dock_bottom_fade").assertHeightIsEqualTo(155.dp).assertHasNoClickAction()
    }
}
