package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.screens.CreatePlaylistScreen
import com.neoplayer.app.ui.screens.playlistPickerTracks
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CreatePlaylistScreenTest {
    @get:Rule val compose = createComposeRule()
    private val tracks = listOf(
        TrackEntity(id=1, title="Rain", artist="First", album="Night", contentUri="content://1"),
        TrackEntity(id=2, title="Sun", artist="Second", album="Day", contentUri="content://2"))
    @Test fun `normal creation requires a name and selected songs`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CreatePlaylistScreen(tracks, emptyList(), {}, { _, _, _ -> true })
        } }
        compose.onNodeWithTag("create_playlist_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("playlist_name").performTextInput("My songs")
        compose.onNodeWithTag("create_playlist_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("playlist_pick_1").performClick().assertIsOn()
        compose.onNodeWithTag("create_playlist_confirm").assertIsEnabled()
    }
    @Test fun `search preserves selections and creates only selected ids in selection order`() {
        var ids = emptyList<Long>(); var name = ""; var dismissed = false
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CreatePlaylistScreen(tracks, listOf(2), { dismissed=true }, { n, _, selection -> name=n; ids=selection; true })
        } }
        compose.onNodeWithTag("playlist_name").performTextInput("Two songs")
        compose.onNodeWithTag("playlist_song_search").performTextInput("rain")
        compose.onNodeWithTag("playlist_pick_1").performClick()
        compose.onNodeWithTag("create_playlist_confirm").performClick()
        compose.runOnIdle { assertEquals(listOf(2L,1L),ids); assertEquals("Two songs",name); assertTrue(dismissed) }
    }
    @Test fun `failed save retains the selection for retry`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CreatePlaylistScreen(tracks, listOf(1), {}, { _, _, _ -> false })
        } }
        compose.onNodeWithTag("playlist_name").performTextInput("Keep")
        compose.onNodeWithTag("create_playlist_confirm").performClick()
        compose.onNodeWithTag("playlist_pick_1").assertIsOn()
        compose.onNodeWithTag("create_playlist_confirm").assertIsEnabled()
    }
    @Test fun `search is multi field case insensitive and excludes unavailable tracks`() {
        assertEquals(listOf(1L),playlistPickerTracks(tracks,"FIRST night").map { it.id })
        assertTrue(playlistPickerTracks(tracks.map { it.copy(isExcluded=true) },"").isEmpty())
        assertTrue(playlistPickerTracks(tracks.map { it.copy(availability="MISSING") },"").isEmpty())
    }
}
