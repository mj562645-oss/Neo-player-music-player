package com.neoplayer.app.ui.screens

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import com.neoplayer.app.ui.components.LocalSongActions
import com.neoplayer.app.ui.components.SongActionHost
import com.neoplayer.app.data.media.SongSelection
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
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class ProfilePlaylistUiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `welcome accessible tap transitions to profile setup`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { ProfileWelcome() } }
        compose.onNodeWithText("Feel the Music").assertIsDisplayed()
        compose.onNodeWithText("Live the Moment").assertIsDisplayed()
        compose.onNodeWithTag("welcome_continue").performClick()
        compose.onNodeWithTag("profile_setup").assertIsDisplayed()
        compose.onNodeWithTag("profile_save").assertIsNotEnabled()
        compose.onNodeWithTag("profile_name").performTextInput("Neo Listener")
        compose.onNodeWithTag("profile_handle").assertTextContains("neolistener")
    }
    @Test fun `playlist plus replaces action pills and executes import`() {
        var imported = false
        val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalSongActions provides host) {
                PlaylistsContent(emptyList(), emptyList(), emptyList(), onCreatePlaylist = {},
                    onImportM3uPlaylist = { imported = true }, onOpenPlaylist = {}, onPlaySmartTracks = {})
            }
        } }
        compose.onNodeWithText("Import .M3U / File").assertDoesNotExist()
        compose.onNodeWithText("Refresh Neo Vibes").assertDoesNotExist()
        compose.onNodeWithTag("playlist_add_menu").performClick()
        compose.onNodeWithText("Smart Mood/Vibe Playlist").assertIsDisplayed()
        compose.onNodeWithText("Import .M3U / File").performClick()
        compose.runOnIdle { assertTrue(imported) }
    }
}
