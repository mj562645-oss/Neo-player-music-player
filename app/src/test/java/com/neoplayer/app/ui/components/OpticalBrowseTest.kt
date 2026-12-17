package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.screens.*
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1200dp-h1100dp-land-mdpi")
class OpticalBrowseTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(1, title = "Real Song", artist = "Real Artist", album = "Real Album", durationMs = 240_000, contentUri = "content://media/1")
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    private val collection = WideLibraryCollection("album:Real Album", "Real Album", "Real Artist", listOf(track))
    @Composable private fun theme(content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { CompositionLocalProvider(LocalSongActions provides host) { content() } }
    }
    @Composable private fun title() { BrowseEditorialHeader("Home", "1 song · 1 album · 1 artist", false, false, 12, {}, {}, {}) }
    @Composable private fun utility() { TopSearchHeader(12, false, {}, {}, {}, {}, showMenu = true, showNotifications = false, includeStatusBarInsets = false) }
    private fun rect(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    @Test fun `portrait header order is utility title navigation divider content without duplicate buttons`() {
        compose.setContent { theme { Column(Modifier.size(400.dp, 900.dp)) {
            utility(); title(); EditorialHomeCategories(WideLibrarySection.HOME, {})
            HorizontalDivider(); Text("Featured for You", Modifier.testTag("featured"))
        } } }
        assertTrue(rect("top_search_bar").bottom <= rect("browse_editorial_header").top)
        assertTrue(rect("browse_editorial_header").bottom <= rect("home_navigation_strip").top)
        assertTrue(rect("home_navigation_strip").bottom < rect("featured").top)
        compose.onAllNodesWithTag("browse_menu_button").assertCountEquals(1)
        compose.onAllNodesWithTag("browse_alerts_button").assertCountEquals(1)
        compose.onNodeWithTag("open_drawer_button").assertIsDisplayed()
        compose.onNodeWithTag("radar_bell_button").assertIsDisplayed()
        assertTrue(rect("open_drawer_button").right < rect("top_search_bar").left)
        assertTrue(rect("library_more_button").top >= rect("browse_editorial_header").top)
        assertTrue(rect("library_more_button").right <= rect("radar_bell_button").left)
    }
    @Test fun `wide shell places display title above destinations with same source of header ownership`() {
        var selectedSource: LibrarySource? = null
        compose.setContent { theme { Box(Modifier.size(1100.dp, 900.dp)) {
            WideLibraryWorkspace(true, WideLibrarySection.HOME, "Home", LibrarySource.ALL, { selectedSource = it }, {}, emptyList(), {}, {}, {},
                sidebar = { Box(Modifier.width(250.dp)) }, utilityHeader = { utility() }, editorialHeader = { title() }, showSectionHeader = false, showCompactSourceMenu = true) {
                Text("Real feed", Modifier.testTag("featured"))
            }
        } } }
        assertTrue(rect("top_search_bar").bottom <= rect("browse_editorial_header").top)
        assertTrue(rect("browse_editorial_header").bottom <= rect("wide_library_categories").top)
        assertTrue(rect("wide_library_categories").bottom < rect("featured").top)
        val sourceMenu = rect("wide_library_source_menu")
        val workspace = rect("wide_library_workspace")
        assertEquals(16f, workspace.right - sourceMenu.right, 0.5f)
        compose.onNodeWithTag("wide_library_source_menu").performClick()
        compose.onNodeWithTag("wide_library_source_STREAMING").performClick()
        compose.runOnIdle { assertEquals(LibrarySource.STREAMING, selectedSource) }
    }
    @Test fun `overview presents real pinned collections and category actions on open canvas`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(400.dp, 1000.dp)) {
            LibraryOverviewScreen(listOf(collection), setOf(collection.key), false, {}, { calls += it.key }, { calls += it.name }, {}, {}, {})
        } } }
        compose.onNodeWithTag("library_pin_0").performClick()
        compose.onNodeWithTag("library_category_TRACKS").performClick()
        compose.runOnIdle { assertEquals(listOf(collection.key, "TRACKS"), calls) }
        compose.onNodeWithTag("library_overview_feed").performScrollToNode(hasText("Recently Added"))
        compose.onNodeWithText("Recently Added").assertIsDisplayed()
    }
    @Test fun `overview pin editor updates existing preference owner rather than inventing items`() {
        var pin = ""
        compose.setContent { theme { Box(Modifier.size(400.dp, 900.dp)) {
            LibraryOverviewScreen(listOf(collection), emptySet(), false, { pin = it }, {}, {}, {}, {}, {})
        } } }
        compose.onNodeWithTag("library_edit_pins").performClick()
        compose.onNode(hasText("Real Album") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals(collection.key, pin) }
    }
    @Test fun `library actions are hidden in options not bulky rows and still invoke real callbacks`() {
        var scans = 0
        compose.setContent { theme { Box(Modifier.size(400.dp, 900.dp)) {
            LibraryScreen(LibraryTab.SONGS, listOf(track), emptyList(), emptyList(), emptyList(), emptyList(), currentTrackId = null,
                isScanning = false, onSelectTab = {}, onScanDevice = { scans++ }, onPickSafFiles = {}, onPlayTracks = { _, _ -> },
                onToggleFavourite = { _, _ -> }, onPlayNext = {}, onAddToPlaylist = {}, onEditMetadata = {}, onEnrichTrack = {},
                onEnrichBatch = {}, onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {}, onCreatePlaylist = {})
        } } }
        compose.onNodeWithText("Rescan Music Library").assertDoesNotExist()
        compose.onNodeWithText("Fix All Songs").assertDoesNotExist()
        compose.onNodeWithText("Favourites").assertDoesNotExist()
        compose.onNodeWithTag("library_open_tracklist").assertExists()
        compose.onNodeWithTag("library_more_button").performClick()
        compose.onNodeWithTag("library_scan_button").performClick()
        compose.runOnIdle { assertEquals(1, scans) }
    }
    @Test fun `bold four destination dock keeps radio library and detached search distinct`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(400.dp, 850.dp)) {
            PortraitEditorialDock(PlaybackUiState(currentTrack = track), true, DockTab.HOME, { calls += it.name }, {}, {}, {}, {},
                onRadio = { calls += "radio" }, onLibrary = { calls += "library" }, librarySelected = true, onStats = { calls += "stats" })
        } } }
        compose.onNodeWithTag("nav_tab_library").assertIsSelected().performClick()
        compose.onNodeWithTag("nav_tab_radar").assertIsNotSelected().performClick()
        compose.onNodeWithTag("nav_tab_stats").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(listOf("library", "radio", "stats"), calls) }
        assertEquals(54f, rect("mini_player_bar").height, 1f)
        assertEquals(58f, rect("bottom_navigation_pill").height, 1f)
        assertEquals(58f, rect("dock_search_button").width, 1f)
    }
    @Test fun `title options own scan import sorting and grid with no extra content menu or missing file notice`() {
        var scans = 0
        var imports = 0
        var fixes = 0
        val options = BrowseOptionsState()
        compose.setContent { theme { Column(Modifier.size(400.dp, 900.dp)) {
            TopSearchHeader(0, false, {}, {}, {}, {}, showNotifications = false)
            BrowseEditorialHeader("Tracks", "1 song", false, false, 0, {}, {}, {}, options = {
                BrowseOptionsMenu(options, { scans++ }, { imports++ }, { fixes++ })
            })
            Box(Modifier.weight(1f)) {
                LibraryScreen(LibraryTab.SONGS, listOf(track), emptyList(), emptyList(), emptyList(), emptyList(), currentTrackId = null,
                    isScanning = false, onSelectTab = {}, onScanDevice = { scans++ }, onPickSafFiles = { imports++ }, onPlayTracks = { _, _ -> },
                    onToggleFavourite = { _, _ -> }, onPlayNext = {}, onAddToPlaylist = {}, onEditMetadata = {}, onEnrichTrack = {},
                    onEnrichBatch = {}, onAutoFixAllSongs = { fixes++ }, onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {},
                    onCreatePlaylist = {}, libraryNotice = "1 unavailable file(s) hidden", optionsState = options)
            }
        } } }
        compose.onAllNodesWithTag("library_more_button").assertCountEquals(1)
        compose.onNodeWithTag("library_sync_notice").assertDoesNotExist()
        compose.onNodeWithText("1 unavailable file(s) hidden").assertDoesNotExist()
        compose.onNodeWithTag("library_more_button").performClick()
        compose.onNodeWithTag("library_scan_button").performClick()
        compose.onNodeWithTag("library_more_button").performClick()
        compose.onNodeWithTag("library_pick_saf_button").performClick()
        compose.onNodeWithTag("library_more_button").performClick()
        compose.onNodeWithTag("library_autofix_all_button").performClick()
        compose.onNodeWithTag("library_more_button").performClick()
        compose.onNodeWithText("Sort: Title").performClick()
        compose.runOnIdle {
            assertEquals(1, scans); assertEquals(1, imports); assertEquals(1, fixes)
            assertEquals(com.neoplayer.app.ui.viewmodel.SortField.TITLE, options.sortField)
        }
    }

    @Test fun `borderless generated card keeps save and explanation behind long press`() {
        var plays = 0
        var saves = 0
        val mix = com.neoplayer.app.data.media.NeoGeneratedMix("fixture", "Real Mix", "BY NEO", "Real library description",
            "Local", listOf(track), mapOf(track.id to listOf("A real listening reason")))
        compose.setContent { theme { NeoMixMediaCard(mix, Modifier.width(196.dp).testTag("mix_card"),
            onSave = { saves++ }, onPlay = { plays++ }) } }
        compose.onNodeWithText("BY NEO").assertIsDisplayed()
        compose.onNodeWithText("Save Mix to Playlists").assertDoesNotExist()
        compose.onNodeWithTag("mix_card").performClick()
        compose.onNodeWithTag("mix_card").performTouchInput { longClick() }
        compose.onNodeWithText("Save Mix to Playlists").performClick()
        compose.runOnIdle { assertEquals(1, plays); assertEquals(1, saves) }
        compose.onNodeWithTag("mix_card").performTouchInput { longClick() }
        compose.onNodeWithText("About this mix").performClick()
        compose.onNodeWithText("A real listening reason", substring = true).assertIsDisplayed()
    }

    @Test fun `all browse titles keep sixteen dp open canvas alignment expanded and collapsed`() {
        var page by mutableStateOf("Home")
        var collapsed by mutableStateOf(false)
        var width by mutableStateOf(400.dp)
        var options = 0
        var alerts = 0
        compose.setContent { theme {
            CompositionLocalProvider(LocalWideGlass provides true) {
                Box(Modifier.width(width).testTag("header_canvas")) {
                    BrowseEditorialHeader(page, "Real library counts", collapsed, false, 0,
                        { options++ }, { alerts++ }, {})
                }
            }
        } }
        for (viewport in listOf(400.dp, 1000.dp)) {
            for (title in listOf("Home", "Tracks", "Albums", "Artists", "Playlists", "Folders")) {
                for (compact in listOf(false, true)) {
                    compose.runOnIdle { page = title; collapsed = compact; width = viewport }
                    val canvas = rect("header_canvas")
                    val heading = compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot
                    val bell = rect("radar_bell_button")
                    assertEquals(16f, heading.left - canvas.left, 0.5f)
                    assertEquals(16f, canvas.right - bell.right, 0.5f)
                    compose.onNodeWithTag("library_more_button").performClick()
                    compose.onNodeWithTag("radar_bell_button").performClick()
                }
            }
        }
        compose.runOnIdle { assertEquals(24, options); assertEquals(24, alerts) }
    }

    @Config(qualifiers = "w400dp-h800dp-notnight-mdpi")
    @Test fun `device light appearance still renders the obsidian dark color scheme`() {
        var background = androidx.compose.ui.graphics.Color.Unspecified
        var ink = androidx.compose.ui.graphics.Color.Unspecified
        var dark = false
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            val scheme = MaterialTheme.colorScheme
            val config = LocalNeoTheme.current
            SideEffect { background = scheme.background; ink = scheme.onBackground; dark = config.isDark }
            Text("Dark only")
        } }
        compose.runOnIdle {
            assertTrue(dark)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF0E0E12), background)
            assertEquals(androidx.compose.ui.graphics.Color.White, ink)
        }
    }

}
