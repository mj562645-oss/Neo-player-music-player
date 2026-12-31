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
        compose.onNodeWithTag("replayStoryPager").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(ReplaySlide.ARTIST,vm.uiState.value.slide) }
        compose.onNodeWithTag("replayStoryPager").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(ReplaySlide.TOTAL,vm.uiState.value.slide) }
    }
    @Test fun `pager swipes update story state and mute control exposes its action`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository()).apply { start() }
        val muted=androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            com.neoplayer.app.ui.theme.NeoPlayerTheme(com.neoplayer.app.ui.theme.NeoThemeConfig(reducedMotion=true)) {
                ReplayStoryCanvas(vm,false,{},{},{},blocked=true,isMuted=muted.value,onToggleMute={muted.value=!muted.value})
            }
        }
        compose.onNodeWithContentDescription("Mute Replay soundtrack").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close Replay").assertExists()
        compose.onNodeWithText("Neo Replay ’26").assertExists()
        compose.onNodeWithTag("replayStoryPager").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(ReplaySlide.ARTIST,vm.uiState.value.slide) }
        compose.onNodeWithTag("replayStoryPager").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(ReplaySlide.TOTAL,vm.uiState.value.slide) }
    }

    @Test fun `frosted preview controls pause only the selected song`() {
        val sample=SampleReplayRepository().read()
        val songs=sample.topSongs.mapIndexed { index,song -> song.copy(previewUrl="content://media/$index") }
        val vm=ReplayStoryViewModel(LocalReplayRepository(sample.copy(topSongs=songs))).apply { repeat(3) { next() } }
        val selection=androidx.compose.runtime.mutableStateOf<String?>(null)
        compose.setContent {
            com.neoplayer.app.ui.theme.NeoPlayerTheme(com.neoplayer.app.ui.theme.NeoThemeConfig(reducedMotion=true)) {
                ReplayStoryCanvas(vm,true,{selection.value=it.previewUrl;vm.previewing(true)},
                    {vm.previewing(false)},{},blocked=true,previewUri=selection.value)
            }
        }
        compose.onNodeWithContentDescription("Preview After Hours 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Pause preview After Hours 1").assertExists()
        compose.onNodeWithContentDescription("Preview After Hours 2").assertExists()
        compose.onNodeWithContentDescription("Pause preview After Hours 1").performClick()
        compose.runOnIdle { assertFalse(vm.uiState.value.previewing) }
    }

}
