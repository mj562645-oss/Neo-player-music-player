package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReplayArtworkUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `large text announces final minutes and exposes transparency control`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository()).apply { start() }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {
                ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
            }
        } }
        compose.onNodeWithContentDescription("48213 minutes").assertExists()
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithText("Reduce transparency").assertExists()
    }
    @Test @Config(qualifiers="w1000dp-h700dp-land")
    fun `wide window adds a persistent ranked list without a second player`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository())
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme=false,reducedMotion=true)) {
            ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
        } }
        compose.onNodeWithText("Your most-played soundtrack").assertExists()
        compose.onNodeWithText("Close").assertExists()
    }
}
