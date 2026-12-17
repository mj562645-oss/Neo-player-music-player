package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w500dp-h1000dp-port-mdpi")
class MiniPlayerSwipeTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(1, title = "Song", artist = "Artist", album = "Album", contentUri = "content://fixture/1")
    private val calls = mutableListOf<String>()
    private var buzzes = 0
    @Composable private fun dock(editorial: Boolean = true) {
        UnifiedFloatingBottomDock(PlaybackUiState(currentTrack = track), true, DockTab.HOME,
            onSelectTab = {}, onOpenNowPlaying = { calls += "open" }, onTogglePlayPause = { calls += "play" },
            onPrevious = { calls += "previous" }, onNext = { calls += "next" }, onToggleLike = {},
            onCycleRepeat = {}, onOpenQueue = {}, editorial = editorial)
    }
    @Composable private fun theme(reduced: Boolean = false, content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = reduced)) {
            CompositionLocalProvider(LocalHapticFeedback provides object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { buzzes++ }
            }) { content() }
        }
    }
    private fun swipe(left: Boolean) = compose.onNodeWithTag("mini_player_bar").performTouchInput {
        // Stay over metadata, away from transport tap targets.
        swipe(Offset(if (left) 240f else 60f, centerY), Offset(if (left) 60f else 240f, centerY), 250)
    }
    @Test fun `both dock variants swipe left next and right previous once with haptics and no open`() {
        var editorial by mutableStateOf(true)
        compose.setContent { theme { Box(Modifier.width(400.dp)) { dock(editorial) } } }
        for (variant in listOf(true, false)) {
            compose.runOnIdle { editorial = variant }
            swipe(true); swipe(false)
        }
        compose.runOnIdle {
            assertEquals(listOf("next", "previous", "next", "previous"), calls)
            assertEquals(4, buzzes)
        }
    }
    @Test fun `taps still open the full player and transport buttons do not trigger a swipe`() {
        compose.setContent { theme { Box(Modifier.width(400.dp)) { dock() } } }
        compose.onNodeWithTag("mini_player_bar").performTouchInput { click(Offset(120f, centerY)) }
        compose.onNodeWithTag("mini_play_pause_button").performClick()
        compose.onNodeWithTag("mini_next_button").performClick()
        compose.runOnIdle { assertEquals(listOf("open", "play", "next"), calls); assertEquals(0, buzzes) }
    }
    @Test fun `short drag and cancelled swipe neither skip nor expand`() {
        compose.setContent { theme { Box(Modifier.width(400.dp)) { dock() } } }
        compose.onNodeWithTag("mini_player_bar").performTouchInput {
            down(Offset(180f, centerY)); moveBy(Offset(-32f, 0f)); up()
        }
        compose.onNodeWithTag("mini_player_bar").performTouchInput {
            down(Offset(240f, centerY)); moveBy(Offset(-140f, 0f)); cancel()
        }
        compose.runOnIdle { assertTrue(calls.isEmpty()); assertEquals(0, buzzes) }
    }
    @Test fun `vertical gestures remain available to scrolling ancestor and never skip tracks`() {
        lateinit var scrollState: androidx.compose.foundation.ScrollState
        compose.setContent { theme {
            val scroll = rememberScrollState()
            SideEffect { scrollState = scroll }
            Column(Modifier.size(400.dp, 800.dp).verticalScroll(scroll)) {
                dock()
                Spacer(Modifier.height(2000.dp))
            }
        } }
        compose.onNodeWithTag("mini_player_bar").performTouchInput {
            swipe(Offset(120f, bottom - 4f), Offset(120f, 2f), 250)
        }
        compose.runOnIdle { assertTrue(calls.isEmpty()); assertEquals(0, buzzes); assertTrue("Vertical swipe should scroll the ancestor", scrollState.value > 0) }
    }
    @Test fun `reduced motion preserves both swipe actions without automatic playback or opening`() {
        compose.setContent { theme(reduced = true) { Box(Modifier.width(400.dp)) { dock() } } }
        swipe(true); swipe(false)
        compose.runOnIdle { assertEquals(listOf("next", "previous"), calls); assertEquals(2, buzzes) }
    }
}
