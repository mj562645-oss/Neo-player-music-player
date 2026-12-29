package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class ReplayStoryNavigationTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `start next and previous use the same ViewModel state`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository())
        compose.setContent {
            com.neoplayer.app.ui.theme.NeoPlayerTheme(com.neoplayer.app.ui.theme.NeoThemeConfig(reducedMotion=true)) {
                ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
            }
        }
        compose.onNodeWithText("Start").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ReplaySlide.TOTAL,vm.uiState.value.slide) }
        compose.onNodeWithText("Next").performClick()
        compose.runOnIdle { assertEquals(ReplaySlide.ARTIST,vm.uiState.value.slide) }
        compose.onNodeWithText("Previous").performClick()
        compose.runOnIdle { assertEquals(ReplaySlide.TOTAL,vm.uiState.value.slide) }
    }
}
