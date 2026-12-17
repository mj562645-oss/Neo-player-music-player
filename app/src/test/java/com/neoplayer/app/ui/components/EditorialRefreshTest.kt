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
    @Test fun `settings hero has inline edit quick photo and real local counts`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalListenerProfile provides LocalProfile("Neo Listener", "neolistener")) { SettingsProfileHeader(45, 12) }
        } }
        compose.onNodeWithText("Neo Listener").assertIsDisplayed()
        compose.onNodeWithText("45 in library · 12 playlists").assertIsDisplayed()
        compose.onNodeWithContentDescription("Quick photo swap").assertIsDisplayed()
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
        compose.runOnIdle { assertEquals(NeoPalettes.CobaltStudio.accent, light); assertEquals(light, detail); palette = NeoPalettes.EmeraldHiFi }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(NeoPalettes.EmeraldHiFi.accent, light); assertEquals(light, detail) }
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
}
