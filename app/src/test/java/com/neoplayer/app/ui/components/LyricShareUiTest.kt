package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.media.LrcParser
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class,qualifiers="w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricShareUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `selection dialog keeps four consecutive lines and cancel does not seek`() {
        var closed=false
        compose.setContent { MaterialTheme { LyricShareDialog(TrackEntity(1,title="Song",artist="Artist",album="Album",contentUri="content://media/1"),
            LyricsEntity(1,syncedLrc="[00:01]One\n[00:02]Two\n[00:03]Three\n[00:04]Four\n[00:05]Five"),0,{closed=true}) } }
        for(index in 1..3) compose.onNodeWithTag("lyric_share_line_$index").performScrollTo().performClick()
        compose.onNodeWithText("4 / 4 lines").assertExists()
        compose.onNodeWithTag("lyric_share_line_4").performScrollTo().performClick()
        compose.onNodeWithText("4 / 4 lines").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }
    @Test fun `long press enters lyric sharing without issuing a seek`() {
        var selected=-1;var sought=false
        compose.setContent { MaterialTheme {
            androidx.compose.runtime.CompositionLocalProvider(LocalLyricShareRequest provides { id,index -> assertEquals(1L,id);selected=index }) {
                SyncedLyricsList(1,LrcParser.parse("[00:01]First\n[00:02]Second"),0,false,true,24.sp,12.dp,Color.White,{sought=true})
            }
        } }
        compose.onNodeWithTag("lyrics_line_0").performScrollTo().performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(0,selected);assertFalse(sought) }
    }
}
