package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.ui.screens.ReplayListeningRhythm
import com.neoplayer.app.ui.stats.ReplayRhythmPoint
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class ReplayRhythmUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `borderless rhythm responds to touch and accessible scrubbing`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            ReplayListeningRhythm(listOf(ReplayRhythmPoint("Jan",12),ReplayRhythmPoint("Feb",24),ReplayRhythmPoint("Mar",8)))
        } }
        compose.onNodeWithText("Feb · 24 minutes").assertExists()
        compose.onNodeWithTag("replay_rhythm").performTouchInput { click(centerRight) }
        compose.onNodeWithText("Mar · 8 minutes").assertExists()
        compose.onNodeWithTag("replay_rhythm").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.onNodeWithText("Jan · 12 minutes").assertExists()
    }
}
