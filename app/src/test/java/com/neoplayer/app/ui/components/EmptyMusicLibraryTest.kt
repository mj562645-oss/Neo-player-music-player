package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.screens.HomeScreen
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class EmptyMusicLibraryTest {
    @get:Rule val compose = createComposeRule()
    @Test fun `dark empty home centers the stack above measured dock without old glass copy`() {
        var scanned = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalBottomBarHeight provides 160) { Box(Modifier.size(400.dp, 800.dp)) {
                HomeScreen(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
                    isScanning = false, onScanDevice = { scanned++ }, onPickSafFiles = {}, onPlayTracks = { _, _ -> },
                    onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {}, onNavigateSongs = {}, onNavigateAlbums = {},
                    onNavigateArtists = {}, onNavigatePlaylists = {}, onNavigateFavourites = {}, onOpenStats = {}, showEditorialHeader = false)
            } }
        } }
        compose.onNodeWithText("No Music in Library").assertIsDisplayed()
        compose.onNodeWithText("No songs here yet").assertDoesNotExist()
        compose.onNodeWithText("Pick Audio").assertDoesNotExist()
        val symbol = compose.onNodeWithTag("empty_music_symbol").fetchSemanticsNode().boundsInRoot
        val primary = compose.onNodeWithTag("empty_scan_button").fetchSemanticsNode().boundsInRoot
        val secondary = compose.onNodeWithTag("empty_import_button").fetchSemanticsNode().boundsInRoot
        assertEquals(200f, symbol.center.x, 1f); assertEquals(primary.center.x, secondary.center.x, 1f)
        assertEquals(320f, (symbol.top + secondary.bottom) / 2f, 3f)
        assertTrue(secondary.top > primary.bottom)
        compose.onNodeWithTag("empty_scan_button").assertHeightIsEqualTo(44.dp).performClick()
        compose.runOnIdle { assertEquals(1, scanned) }
    }
    @Test fun `light empty state keeps single column actions and opens manual picker`() {
        var picked = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            EmptyMusicLibrary(false, {}, { picked++ })
        } }
        compose.onNodeWithText("Music you add or download from your device will appear here.").assertIsDisplayed()
        compose.onNodeWithText("Scan for Music").assertIsDisplayed()
        compose.onNodeWithText("Choose Audio Files…").performClick()
        compose.runOnIdle { assertEquals(1, picked) }
    }
    @Test fun `active scan has inline status prevents duplicate scans and preserves picker`() {
        var scans = 0; var picks = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { EmptyMusicLibrary(true, { scans++ }, { picks++ }) } }
        compose.onNodeWithText("Scanning…").assertIsDisplayed()
        compose.onNodeWithTag("empty_scan_button").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithTag("empty_import_button").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(0, scans); assertEquals(1, picks) }
    }
    @Test fun `short landscape with large text scrolls to a single line manual action`() {
        var picked = false
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                Box(Modifier.size(400.dp, 220.dp)) { EmptyMusicLibrary(false, {}, { picked = true }) }
            }
        } }
        compose.onNodeWithTag("empty_import_button").performScrollTo().performClick()
        compose.onNodeWithText("Choose Audio Files…", useUnmergedTree = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(action(results)); assertEquals(1, results.single().lineCount)
        }
        compose.runOnIdle { assertTrue(picked) }
    }
    @Test fun `scan completion and appearance switching retain working callbacks`() {
        var scanning by mutableStateOf(true); var dark by mutableStateOf(true); var scans = 0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, palette = NeoPalettes.CobaltStudio, reducedMotion = true)) {
            EmptyMusicLibrary(scanning, { scans++ }, {})
        } }
        compose.onNodeWithTag("empty_scan_button").assertIsNotEnabled()
        compose.runOnIdle { scanning = false; dark = false }
        compose.onNodeWithText("Scanning…").assertDoesNotExist()
        compose.onNodeWithText("Scan for Music").performClick()
        compose.runOnIdle { assertEquals(1, scans) }
    }
}
