package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.*
import com.neoplayer.app.data.media.NeoGeneratedMix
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
@Config(sdk = [36], application = Application::class, qualifiers = "w1000dp-h1000dp-port-mdpi")
class EditorialScreensTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(1, title = "Measured Song", artist = "Measured Artist", album = "Album", contentUri = "content://media/1")
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    private val event = ListeningHistoryEntity(1, 1, track.title, track.artist, track.album, "Rock", durationListenedMs = 240_000)
    @Composable private fun theme(content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { CompositionLocalProvider(LocalSongActions provides host) { content() } }
    }
    @Composable private fun home(history: List<ListeningHistoryEntity> = emptyList()) {
        val tracks = (1..14).map { track.copy(id = it.toLong(), title = "Song $it") }
        HomeScreen(tracks, emptyList(), emptyList(), emptyList(), tracks.take(1), tracks, tracks, history,
            listOf(NeoGeneratedMix("mix", "True Local Mix", "LOCAL", "Real local songs", "Local Files", tracks.take(4))), false,
            onScanDevice = {}, onPickSafFiles = {}, onPlayTracks = { _, _ -> }, onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {},
            onNavigateSongs = {}, onNavigateAlbums = {}, onNavigateArtists = {}, onNavigatePlaylists = {}, onNavigateFavourites = {}, onOpenStats = {})
    }
    @Test fun `home removes greeting status and category capsule and scroll collapses only editorial title`() {
        compose.setContent { theme { Box(Modifier.size(400.dp, 900.dp)) { home() } } }
        compose.onNodeWithText("Home").assertIsDisplayed()
        compose.onNodeWithText("All").assertDoesNotExist()
        compose.onNodeWithTag("home_filter_ALL").assertDoesNotExist()
        compose.onNodeWithText("Chameleon Glass Active", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("open_drawer_button").assertIsDisplayed()
        val expanded = compose.onNodeWithTag("home_editorial_header").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("home_feed").performScrollToIndex(3)
        val compact = compose.onNodeWithTag("home_editorial_header").fetchSemanticsNode().boundsInRoot
        assertTrue(compact.height < expanded.height)
        compose.onNodeWithTag("home_editorial_title").assertIsDisplayed()
    }
    @Test fun `featured real mix card is sixty two percent wide and three by four tall`() {
        compose.setContent { theme { Box(Modifier.size(400.dp, 900.dp)) { home() } } }
        val card = compose.onNodeWithTag("featured_artwork_mix", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(248f, card.width, 1f)
        assertEquals(0.75f, card.width / card.height, 0.01f)
        compose.onNodeWithText("BY NEO").assertIsDisplayed()
    }
    @Test fun `wide editorial header retains live and no portrait action clutter`() {
        var live = 0
        compose.setContent { theme { EditorialHomeHeader(false, true, true, { live++ }, {}, {}, 9) } }
        compose.onNodeWithTag("home_live_pill").performClick()
        compose.runOnIdle { assertEquals(1, live) }
        compose.onNodeWithTag("open_drawer_button").assertDoesNotExist()
        compose.onNodeWithText("Spinning", substring = true).assertDoesNotExist()
    }
    @Test fun `new portrait dock keeps exact geometry shared playback callbacks and animated detached search`() {
        val calls = mutableListOf<String>()
        var showDock by mutableStateOf(true)
        compose.setContent { theme { Box(Modifier.size(400.dp, 850.dp)) {
            if (showDock) PortraitEditorialDock(PlaybackUiState(currentTrack = track), true, DockTab.HOME, { calls += it.name }, {},
                { calls += "play" }, { calls += "next" }, { calls += "search" }, onLibrary = { calls += "library" })
        } } }
        val mini = compose.onNodeWithTag("mini_player_bar").fetchSemanticsNode().boundsInRoot
        val nav = compose.onNodeWithTag("bottom_navigation_pill").fetchSemanticsNode().boundsInRoot
        val search = compose.onNodeWithTag("dock_search_button").fetchSemanticsNode().boundsInRoot
        assertEquals(52f, mini.height, 1f); assertEquals(56f, nav.height, 1f)
        assertEquals(8f, nav.top - mini.bottom, 1f); assertEquals(10f, search.left - nav.right, 1f)
        compose.onNodeWithTag("mini_play_pause_button").performClick()
        compose.onNodeWithTag("mini_next_button").performClick()
        compose.onNodeWithTag("nav_tab_library").performClick()
        compose.onNodeWithTag("dock_search_button").performClick()
        compose.onNodeWithTag("dock_expanded_search").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("play", "next", "library", "search"), calls); showDock = false }
        compose.onNodeWithTag("dock_expanded_search").assertDoesNotExist()
        compose.runOnIdle { showDock = true }
        compose.onNodeWithTag("dock_search_button").assertIsDisplayed()
        compose.onNodeWithTag("dock_expanded_search").assertDoesNotExist()
    }
    @Test fun `portrait utility preserves search output bell and destination navigation without duplicate actions`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Column(Modifier.width(400.dp)) {
            TopSearchHeader(3, false, {}, { calls += "search" }, { calls += "output" }, {},
                showMenu = false, showNotifications = false, includeStatusBarInsets = false)
            EditorialHomeHeader(false, false, false, {}, { calls += "menu" }, { calls += "bell" }, 3)
            EditorialHomeCategories(WideLibrarySection.HOME) { calls += it.name }
        } } }
        compose.onAllNodesWithTag("open_drawer_button").assertCountEquals(1)
        compose.onAllNodesWithTag("radar_bell_button").assertCountEquals(1)
        compose.onNodeWithTag("top_search_bar").performClick()
        compose.onNodeWithContentDescription("Audio Output Device").performClick()
        compose.onNodeWithTag("open_drawer_button").performClick()
        compose.onNodeWithTag("radar_bell_button").performClick()
        compose.onNodeWithTag("home_navigation_strip").performScrollToNode(hasTestTag("home_destination_FOLDERS"))
        compose.onNodeWithTag("home_destination_FOLDERS").performClick()
        compose.runOnIdle { assertEquals(listOf("search", "output", "menu", "bell", "FOLDERS"), calls) }
    }
    @Test fun `empty stats is a clean accurate headline with no fake ranks and reset requires confirmation`() {
        var resets = 0
        compose.setContent { theme { Box(Modifier.size(400.dp, 900.dp)) { StatsScreen(emptyList(), emptyList(), onBack = {}, onClearHistory = { resets++ }, onPlayTracks = { _, _ -> }) } } }
        compose.onNodeWithText("You listened for 0h 0m this week.").assertIsDisplayed()
        compose.onNodeWithTag("stats_empty").assertExists()
        compose.onNodeWithText("Total Time").assertDoesNotExist()
        compose.onNodeWithTag("stats_reset_button").performClick()
        compose.runOnIdle { assertEquals(0, resets) }
        compose.onNodeWithTag("stats_confirm_reset").performClick()
        compose.runOnIdle { assertEquals(1, resets) }
    }
    @Test fun `stats uses real measured minutes ranked artists songs and working time periods`() {
        val old = event.copy(id = 2, durationListenedMs = 120_000, playedAt = System.currentTimeMillis() - 12L * 86_400_000L)
        compose.setContent { theme { Box(Modifier.size(400.dp, 950.dp)) { StatsScreen(listOf(event, old), listOf(track), onBack = {}, onClearHistory = {}, onPlayTracks = { _, _ -> }) } } }
        compose.onNodeWithText("You listened for 0h 4m this week.").assertExists()
        compose.onNodeWithTag("stats_period_MONTHLY").performClick()
        compose.onNodeWithText("You listened for 0h 6m this month.").assertExists()
        compose.onNodeWithTag("stats_feed").performScrollToNode(hasText("Your Top Artists ›"))
        compose.onNodeWithText("Measured Artist").assertExists()
        compose.onNodeWithTag("stats_feed").performScrollToNode(hasText("Your Top Songs ›"))
        compose.onNodeWithText("Measured Song").assertExists()
    }
    @Test fun `home weekly banner excludes older listening history`() {
        val old = event.copy(id = 2, durationListenedMs = 120_000, playedAt = System.currentTimeMillis() - 12L * 86_400_000L)
        compose.setContent { theme { Box(Modifier.size(400.dp, 950.dp)) { home(listOf(event, old)) } } }
        compose.onNodeWithTag("home_feed").performScrollToNode(hasTestTag("home_insights_card"))
        compose.onNodeWithText("1 play this week · 0h 4m", substring = true).assertExists()
    }
    @Test fun `large font activity chart keeps heading and peak metadata on separate lines`() {
        compose.setContent { theme { CompositionLocalProvider(LocalDensity provides Density(1f, 1.8f)) { Box(Modifier.size(400.dp, 950.dp)) {
            StatsScreen(listOf(event), listOf(track), onBack = {}, onClearHistory = {}, onPlayTracks = { _, _ -> })
        } } } }
        compose.onNodeWithTag("stats_feed").performScrollToNode(hasTestTag("stats_activity"))
        val title = compose.onNodeWithText("When You Listen").fetchSemanticsNode().boundsInRoot
        val peak = compose.onNodeWithText("Most active:", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue(peak.top >= title.bottom)
    }
}
