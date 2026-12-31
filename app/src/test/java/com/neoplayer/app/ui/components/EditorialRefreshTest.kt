package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.*
import com.neoplayer.app.ui.screens.*
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class EditorialRefreshTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `settings hero has compact edit tappable avatar and real local counts`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalListenerProfile provides LocalProfile("Neo Listener", "neolistener")) { SettingsProfileHeader(45, 12) }
        } }
        compose.onNodeWithText("Neo Listener").assertIsDisplayed()
        compose.onNodeWithText("45 in library · 12 playlists").assertIsDisplayed()
        compose.onNodeWithContentDescription("Change profile photo").assertIsDisplayed()
        compose.onNodeWithTag("profile_edit").performClick()
        compose.onNodeWithTag("profile_setup").assertIsDisplayed()
    }
    @Test fun `selected palette propagates through light theme and artwork scope`() {
        var palette by mutableStateOf(NeoPalettes.CobaltStudio)
        var light = Color.Unspecified; var detail = Color.Unspecified
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, palette = palette, reducedMotion = true)) {
            val global = MaterialTheme.colorScheme.primary
            SideEffect { light = global }
            AdaptiveArtworkTheme(null, "album", systemBars = false) {
                val local = LocalNeoTheme.current.activeAccent
                SideEffect { detail = local }
                Text("Player")
            }
        } }
        compose.runOnIdle { assertEquals(com.neoplayer.app.ui.theme.contrastAccent(NeoPalettes.CobaltStudio.accent, com.neoplayer.app.ui.theme.NeoBases.lightBackground), light); assertEquals(NeoPalettes.CobaltStudio.accent, detail); palette = NeoPalettes.EmeraldHiFi }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(com.neoplayer.app.ui.theme.contrastAccent(NeoPalettes.EmeraldHiFi.accent, com.neoplayer.app.ui.theme.NeoBases.lightBackground), light); assertEquals(NeoPalettes.EmeraldHiFi.accent, detail) }
    }
    @Test fun `radar text action and region selector preserve callbacks`() {
        var synced = false; var region = "US"
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            DiscoverScreen(emptyList(), emptyList(), emptyList(), region, false, { region = it }, { synced = true }, { _, _ -> }, {}, {}, {})
        } }
        compose.onNodeWithText("Sync Radar").performClick()
        compose.onNodeWithText("United States (US)").performClick()
        compose.onNodeWithText("Zimbabwe (ZW)").performClick()
        compose.runOnIdle { assertTrue(synced); assertEquals("ZW", region) }
    }
    @Test fun `artist portrait is unboxed and opens artist`() {
        var opened = false
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { EditorialArtistPortrait("Artist", null, "9 songs · 2 albums") { opened = true } } }
        compose.onNodeWithTag("artist_portrait_Artist").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }
    @Test fun `detail wand snapshots only displayed local track IDs and reports result`() {
        var target = emptyList<Long>()
        val song = TrackEntity(id = 7, title = "Song", artist = "Artist", album = "Album", contentUri = "content://media/7")
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            AdaptiveCollectionContent("Album", "Artist", null, false, null, listOf(song, song.copy(id = -1)), null,
                {}, {}, {}, null, null, {}, {}, null, null, null, null,
                onFix = { ids, progress -> target = ids; progress(ids.size, ids.size); "Fixed 1 of 1 tracks" }, row = { _, track -> Text(track.title) })
        } }
        compose.onNodeWithContentDescription("Fix this collection").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf(7L), target) }
        compose.onNodeWithTag("collection_fix_status").assertTextContains("Fixed 1 of 1 tracks")
    }
    @Test fun `featured album opens the same album collection`() {
        var selected = ""
        val album = WideLibraryCollection("album:one", "Album One", "Artist One", emptyList())
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { FeaturedAlbumsShelf(listOf(album)) { selected = it.key } } }
        compose.onNodeWithText("Album One").performClick()
        compose.runOnIdle { assertEquals(album.key, selected) }
    }

}
