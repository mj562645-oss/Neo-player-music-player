package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.testTag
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
            val (start, span) = scrubberSpan(width.toFloat(), 1f, ScrubberStyle.WAVEFORM)
            down(center.copy(x = start + span * 0.25f)); moveTo(center.copy(x = start + span * 0.75f))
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
    @Test fun `playback follows light and dark appearance without resetting content`() {
        var dark by mutableStateOf(false); var ink = Color.Unspecified; var canvas = Color.Unspecified
        var foreground: PlaybackForeground? = null
        var shellLight=false
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            AdaptiveArtworkTheme(null, "cover", followAppearance = true) {
                val scheme = MaterialTheme.colorScheme
                val tokens = LocalPlaybackForeground.current
                val shell=LocalPlaybackShellLight.current
                SideEffect { ink = scheme.onSurface; canvas = scheme.background; foreground = tokens;shellLight=shell }
                Text("Playback")
            }
        } }
        compose.runOnIdle { assertEquals(foreground!!.primary, ink); assertFalse(foreground!!.deepInk);assertTrue(shellLight); dark = true }
        compose.runOnIdle { assertEquals(foreground!!.primary, ink); assertFalse(foreground!!.deepInk);assertFalse(shellLight); assertEquals(PlaybackReferenceStyle.canvas, canvas) }
    }
    @Test fun `playback foreground stays local and nested collection restores parent tokens on exit`() {
        var showDetail by mutableStateOf(false)
        var playback: PlaybackForeground? = null; var inside: PlaybackForeground? = null
        var browse: PlaybackForeground? = null; var ink = Color.Unspecified
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            val outside = LocalPlaybackForeground.current
            SideEffect { browse = outside }
            AdaptiveArtworkTheme(null, "playback", followAppearance = true) {
                val tokens = LocalPlaybackForeground.current
                val color = MaterialTheme.colorScheme.onSurface
                SideEffect { playback = tokens; ink = color }
                if (showDetail) AdaptiveArtworkTheme(null, "collection", systemBars = false) {
                    val detail = LocalPlaybackForeground.current
                    SideEffect { inside = detail }
                    Text("Detail")
                } else Text("Player")
            }
        } }
        compose.runOnIdle { assertNull(browse); assertNotNull(playback); assertEquals(playback!!.primary, ink); showDetail = true }
        compose.runOnIdle { assertNull(inside); assertNotNull(playback); showDetail = false }
        compose.onNodeWithText("Player").assertIsDisplayed()
        compose.runOnIdle { assertEquals(playback!!.primary, ink) }
    }
    @Test fun `album changes retain neutral reference ink without seeking or resetting scrubber state`() {
        var cover by mutableStateOf(0xFFCC2244.toInt()); var primary = Color.Unspecified
        var metadata = Color.Unspecified; var seeks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            AdaptiveArtworkTheme(null, cover.toString(), hintPrimary = cover, hintSecondary = cover, followAppearance = true) {
                val tokens = LocalPlaybackForeground.current!!
                val scheme = MaterialTheme.colorScheme
                SideEffect { primary = scheme.onSurface; metadata = scheme.onSurfaceVariant; assertEquals(tokens.metadata, metadata) }
                PlaybackScrubber("same-song", 10_000, 100_000, false, { seeks++ })
            }
        } }
        compose.waitForIdle()
        val first = primary
        compose.runOnIdle { cover = 0xFF2266DD.toInt() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(first, primary); assertEquals(0, seeks); assertEquals(0.72f, metadata.alpha, 0.005f) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:10")
    }
    @Test fun `soft transport press releases once and cancellation never triggers playback`() {
        var dark by mutableStateOf(true); var clicks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            AdaptiveArtworkTheme(null, "cover", followAppearance = true) {
                Box(Modifier.size(48.dp).testTag("transport_press").playbackTransportClick { clicks++ })
            }
        } }
        compose.onNodeWithTag("transport_press").performTouchInput { down(center); cancel() }
        compose.runOnIdle { assertEquals(0, clicks) }
        compose.onNodeWithTag("transport_press").performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, clicks); dark = false }
        compose.onNodeWithTag("transport_press").performTouchInput { click() }
        compose.runOnIdle { assertEquals(2, clicks) }
    }
    @Test fun `classic is the playback default and keeps release-only seeking`() {
        val seeks = mutableListOf<Long>()
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            PlaybackScrubber("song", 10_000, 100_000, false, { seeks += it }, Modifier.width(320.dp))
        } }
        compose.onNodeWithContentDescription("Song position").assertExists()
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { down(center); moveTo(centerRight) }
        compose.runOnIdle { assertTrue(seeks.isEmpty()) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(100_000L), seeks) }
    }
    @Test fun `switching style preserves bounds timestamps and position without seeking`() {
        var style by mutableStateOf(ScrubberStyle.CLASSIC); var seeks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true, scrubberStyle = style)) {
            Column { PlaybackScrubber("song", 10_000, 100_000, false, { seeks++ }, Modifier.width(320.dp))
                Text("Controls", Modifier.testTag("controls")) }
        } }
        val seekBounds = compose.onNodeWithTag("now_playing_seek_slider").fetchSemanticsNode().boundsInRoot
        val controlBounds = compose.onNodeWithTag("controls").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { style = ScrubberStyle.WAVEFORM }
        compose.onNodeWithContentDescription("Song position waveform").assertExists()
        assertEquals(seekBounds, compose.onNodeWithTag("now_playing_seek_slider").fetchSemanticsNode().boundsInRoot)
        assertEquals(controlBounds, compose.onNodeWithTag("controls").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:10")
        compose.onNodeWithTag("now_playing_seek_slider_remaining").assertTextEquals("-1:30")
        compose.runOnIdle { assertEquals(0, seeks) }
    }
    @Test fun `switch during drag cancels preview instead of seeking new style`() {
        var style by mutableStateOf(ScrubberStyle.CLASSIC); var seeks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true, scrubberStyle = style)) {
            PlaybackScrubber("song", 10_000, 100_000, false, { seeks++ })
        } }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { down(center); moveTo(centerRight) }
        compose.runOnIdle { style = ScrubberStyle.WAVEFORM }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { up() }
        compose.runOnIdle { assertEquals(0, seeks) }
        compose.onNodeWithTag("now_playing_seek_slider_elapsed").assertTextEquals("0:10")
    }
    @Test fun `both preference choices send explicit style values`() {
        var selected by mutableStateOf(ScrubberStyle.CLASSIC)
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { ScrubberStyleSetting(selected) { selected = it } } }
        compose.onNodeWithTag("scrubber_style_classic").assertIsSelected()
        compose.onNodeWithTag("scrubber_style_waveform").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(ScrubberStyle.WAVEFORM, selected) }
        compose.onNodeWithTag("scrubber_style_classic").performClick().assertIsSelected()
    }
    @Test fun `fade is 155dp high and has no click action`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { DockBottomFade() } }
        compose.onNodeWithTag("dock_bottom_fade").assertHeightIsEqualTo(155.dp).assertHasNoClickAction()
    }
    @Test fun `enlarged waveform spans the timestamp edges and endpoints still seek exactly`() {
        val seeks = mutableListOf<Long>()
        compose.setContent { wave(seek = { seeks += it }) }
        compose.onNodeWithTag("now_playing_seek_slider").assertHeightIsEqualTo(64.dp)
        val wave = compose.onNodeWithTag("now_playing_seek_slider").fetchSemanticsNode().boundsInRoot
        val elapsed = compose.onNodeWithTag("now_playing_seek_slider_elapsed").fetchSemanticsNode().boundsInRoot
        val remaining = compose.onNodeWithTag("now_playing_seek_slider_remaining").fetchSemanticsNode().boundsInRoot
        val (start, span) = scrubberSpan(wave.width, 1f, ScrubberStyle.WAVEFORM)
        assertEquals(elapsed.left, wave.left + start, 1f)
        assertEquals(remaining.right, wave.left + start + span, 1f)
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { click(androidx.compose.ui.geometry.Offset(start, center.y)) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { click(androidx.compose.ui.geometry.Offset(start + span, center.y)) }
        compose.runOnIdle { assertEquals(listOf(0L, 100_000L), seeks) }
    }

    @Test fun `waveform contracts to highlighted inset while timestamps and seeking stay aligned`() {
        val seeks = mutableListOf<Long>()
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            Box(Modifier.width(400.dp).padding(horizontal = 40.dp)) {
                Column(Modifier.fillMaxWidth().testTag("control_column")) {
                    WaveformScrubber("expanded", 10_000, 100_000, false, { seeks += it }, Modifier.padding(horizontal = WaveformSideInset))
                    Box(Modifier.fillMaxWidth().height(10.dp).testTag("unchanged_control"))
                }
            }
        } }
        val column = compose.onNodeWithTag("control_column").fetchSemanticsNode().boundsInRoot
        val wave = compose.onNodeWithTag("now_playing_seek_slider").fetchSemanticsNode().boundsInRoot
        val other = compose.onNodeWithTag("unchanged_control").fetchSemanticsNode().boundsInRoot
        assertEquals(column.left + 16f, wave.left, 1f)
        assertEquals(column.right - 16f, wave.right, 1f)
        assertEquals(column.width - 32f, wave.width, 1f)
        assertEquals(column.left, other.left, 1f); assertEquals(column.right, other.right, 1f)
        val (start, span) = scrubberSpan(wave.width, 1f, ScrubberStyle.WAVEFORM)
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { click(androidx.compose.ui.geometry.Offset(start, center.y)) }
        compose.onNodeWithTag("now_playing_seek_slider").performTouchInput { click(androidx.compose.ui.geometry.Offset(start + span, center.y)) }
        compose.runOnIdle { assertEquals(listOf(0L, 100_000L), seeks) }
    }

}
