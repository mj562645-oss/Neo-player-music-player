package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class NeoRecapChromeTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `intro exposes one close and subtle get started but no start pill mute or share`() {
        var next=0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            Box(Modifier.fillMaxSize()) {
                NeoRecapTopChrome("Neo Recap ’26",0,0f,{})
                NeoRecapBottomChrome(true,true,true,{next++},{})
            }
        } }
        compose.onNodeWithText("Start").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mute Recap").assertDoesNotExist()
        compose.onNodeWithContentDescription("Unmute Recap").assertDoesNotExist()
        compose.onNodeWithContentDescription("Share Recap").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Close Recap").assertCountEquals(1)
        compose.onNodeWithText("Get Started").performClick()
        compose.runOnIdle { assertEquals(1,next) }
    }
    @Test fun `stat chrome shares directly without redirecting to summary`() {
        var share=0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            Box(Modifier.fillMaxSize()) {
                NeoRecapTopChrome("Neo Recap",2,.5f,{})
                NeoRecapBottomChrome(false,true,true,{}, {share++})
            }
        } }
        compose.onNodeWithText("Get Started").assertDoesNotExist()
        compose.onNodeWithContentDescription("Share Recap").performClick()
        compose.runOnIdle { assertEquals(1,share) }
    }
}
