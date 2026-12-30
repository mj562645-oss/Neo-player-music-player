package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class SelectionSpecUiTest {
    @get:Rule val compose=createComposeRule()
    private val song=TrackEntity(1,title="<b>Song</b>",artist="Artist",album="Album",contentUri="content://media/1")
    @Test fun `selection header toggles all none and done without dispatching playback`() {
        var selection by mutableStateOf(SongSelection().begin(listOf(1,2),1))
        var done=false
        compose.setContent { MaterialTheme { SongSelectionHeader(selection,{selection=selection.all()},{selection=selection.none()},{done=true}) } }
        compose.onNodeWithText("1 Selected").assertExists()
        compose.onNodeWithText("Select All").performClick()
        compose.onNodeWithText("2 Selected").assertExists()
        compose.onNodeWithText("Deselect All").performClick()
        compose.onNodeWithText("0 Selected").assertExists()
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertTrue(done) }
    }
    @Test fun `selection dock has five actions and favourite dispatch is explicit`() {
        var favourites=0
        compose.setContent { MaterialTheme { SongSelectionDock(true,false,{},{},{favourites++},{},{}) } }
        listOf("Play Next","Playlist","Favorite","Delete","More").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Favorite").performClick()
        compose.runOnIdle { assertEquals(1,favourites) }
    }
    @Test fun `empty dock prevents all bulk dispatch`() {
        var calls=0
        compose.setContent { MaterialTheme { SongSelectionDock(false,false,{calls++},{calls++},{calls++},{calls++},{calls++}) } }
        listOf("Play Next","Playlist","Favorite","Delete","More").forEach { compose.onNodeWithText(it).assertIsNotEnabled() }
        compose.runOnIdle { assertEquals(0,calls) }
    }
    @Test fun `bulk More hides single track tools and duplicate dock actions`() {
        val keys=listOf("play","next","playlist","favourite","delete","queue","artist","album","edit","fix","lyrics_share","share","remove","playback")
        compose.setContent { MaterialTheme { EssentialSongOptionsSheet(listOf(song,song.copy(id=2)),keys.map { SongSheetAction(it,it){} },{}) } }
        compose.onNodeWithText("2 Songs Selected").assertExists()
        listOf("artist","album","edit","fix","lyrics_share","next","playlist","favourite","delete").forEach { compose.onNodeWithTag("song_action_$it").assertDoesNotExist() }
        compose.onNodeWithTag("song_action_queue").assertExists()
    }
    @Test fun `essential action dismisses before dispatch and sanitizes title`() {
        val events=mutableListOf<String>()
        compose.setContent { MaterialTheme { EssentialSongOptionsSheet(listOf(song),listOf(SongSheetAction("queue","Add to Queue"){events+="queue"}),{events+="dismiss"}) } }
        compose.onNodeWithText("Song").assertExists()
        compose.onNodeWithTag("song_action_queue").performClick()
        compose.runOnIdle { assertEquals(listOf("dismiss","queue"),events) }
    }
}
