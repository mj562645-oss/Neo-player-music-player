package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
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
class RecapMotionComponentsTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `artist front contains image and name only while back reveals real listening stats`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            RecapArtistFlipCard("My artist",null,listOf("Listening time" to "42 minutes","Total plays" to "19"),
                Modifier.width(300.dp).height(400.dp),paused=true)
        } }
        compose.onNodeWithText("My artist").assertExists()
        compose.onNodeWithText("42 minutes",useUnmergedTree=true).assertDoesNotExist()
        compose.onNodeWithTag("recap_artist_flip").performClick()
        compose.onNodeWithText("42 minutes",useUnmergedTree=true).assertExists()
        compose.onNodeWithText("Total plays",useUnmergedTree=true).assertExists()
        compose.onNodeWithTag("recap_artist_flip").performClick()
        compose.onNodeWithText("42 minutes",useUnmergedTree=true).assertDoesNotExist()
    }
    @Test fun `genre wheel selection chooses its own local representative`() {
        val track=TrackEntity(8,title="Local jazz",artist="A",album="B",contentUri="content://media/8")
        var chosen: RecapGenrePick?=null
        val picks=listOf(RecapGenrePick("Ambient",60,null),RecapGenrePick("Jazz",40,track))
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            RecapGenreWheel(picks,null,true,Modifier.fillMaxWidth()) { chosen=it }
        } }
        compose.onNodeWithText("Jazz").performClick()
        compose.runOnIdle { assertEquals(8L,chosen?.track?.id) }
        compose.onNodeWithText("40% · Local jazz").assertExists()
    }
    @Test fun `wheel bounds and drift wrapping remain finite for empty and long running input`() {
        assertEquals(0,recapWheelIndex(0,1,0))
        assertEquals(0,recapWheelIndex(0,-1,5))
        assertEquals(4,recapWheelIndex(4,1,5))
        for(column in 0..4) for(phase in listOf(0f,.5f,1f,10000f)) {
            val offset=recapDriftOffset(phase,column)
            assertTrue(offset>=0f && offset<1f)
        }
        assertEquals(3200L,NeoRecapSlide.FIND_ARTIST.durationMs())
        assertEquals(12000L,NeoRecapSlide.ARTIST.durationMs())
    }
}
