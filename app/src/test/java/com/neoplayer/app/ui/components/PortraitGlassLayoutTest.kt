package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.*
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
@Config(sdk = [36], application = Application::class, qualifiers = "w500dp-h1000dp-port-mdpi")
class PortraitGlassLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(1, title = "Real song", artist = "Real artist", album = "Real album", contentUri = "content://media/1")
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    @Composable private fun theme(content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalWideGlass provides true, LocalSongActions provides host) { content() }
        }
    }
    @Composable private fun shelf(onClick: (Int) -> Unit = {}) {
        PortraitMediaShelf(portrait = true, tag = "grid") {
            items((1..6).toList(), key = { it }) { index ->
                Box(Modifier.width(LocalEditorialCardWidth.current!!).height(120.dp).testTag("card_$index").clickable { onClick(index) }) { Text("Song $index") }
            }
        }
    }
    @Test fun `portrait media shelf has two equal columns with preserved item order and click ownership`() {
        var played = 0
        compose.setContent { theme { Box(Modifier.size(400.dp, 800.dp)) { shelf { played = it } } } }
        val a = compose.onNodeWithTag("card_1").fetchSemanticsNode().boundsInRoot
        val b = compose.onNodeWithTag("card_2").fetchSemanticsNode().boundsInRoot
        val c = compose.onNodeWithTag("card_3").fetchSemanticsNode().boundsInRoot
        assertEquals(a.width, b.width, 1f); assertEquals(a.top, b.top, 1f)
        assertEquals(14f, b.left - a.right, 1f); assertTrue(c.top > a.bottom)
        compose.onNodeWithTag("card_6").performClick()
        compose.runOnIdle { assertEquals(6, played) }
    }
    @Test fun `large text reduces portrait grid to one readable column`() {
        compose.setContent { theme { CompositionLocalProvider(LocalDensity provides Density(1f, 1.8f)) {
            Box(Modifier.size(380.dp, 950.dp)) { shelf() }
        } } }
        val a = compose.onNodeWithTag("card_1").fetchSemanticsNode().boundsInRoot
        val b = compose.onNodeWithTag("card_2").fetchSemanticsNode().boundsInRoot
        assertEquals(a.left, b.left, 1f); assertTrue(b.top > a.bottom)
    }
    @Test fun `portrait drawer shares ordered navigation and active theme while close retains drawer semantics`() {
        var closed = false
        compose.setContent { theme {
            ModalNavigationDrawer(drawerState = rememberDrawerState(DrawerValue.Open), drawerContent = {
                NeoDrawerContent(track, 23, 7, 12, ThemeMode.DARK, "library", { closed = true }, {}, {}, {}, {}, {},
                    onNavigateRadar = {}, onOpenLyrics = {}, onScanMedia = {}, onNavigateSettings = {}, onShowAbout = {}, onSelectThemeMode = {})
            }) { Text("Library behind scrim") }
        } }
        compose.onNodeWithTag("portrait_glass_drawer").assertIsDisplayed()
        compose.onNodeWithTag("drawer_theme_DARK").assertDoesNotExist()
        compose.onNodeWithTag("drawer_theme_LIGHT").assertDoesNotExist()
        compose.onNodeWithTag("drawer_theme_SYSTEM").assertDoesNotExist()
        compose.onNodeWithTag("drawer_item_Library").assertExists()
        compose.onNodeWithText("23", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("9+", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Close Menu").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }
    @Test fun `portrait floating capsules have exactly eight dp gap and preserve queue and playback actions`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(400.dp, 850.dp)) {
            UnifiedFloatingBottomDock(PlaybackUiState(currentTrack = track), true, DockTab.HOME,
                onSelectTab = {}, onOpenNowPlaying = { calls += "player" }, onTogglePlayPause = { calls += "play" },
                onPrevious = {}, onNext = {}, onToggleLike = {}, onCycleRepeat = {}, onOpenQueue = { calls += "queue" })
        } } }
        val mini = compose.onNodeWithTag("mini_player_bar").fetchSemanticsNode().boundsInRoot
        val nav = compose.onNodeWithTag("bottom_navigation_pill").fetchSemanticsNode().boundsInRoot
        assertEquals(8f, nav.top - mini.bottom, 1f)
        compose.onNodeWithTag("mini_play_pause_button").performClick()
        compose.onNodeWithContentDescription("Playing Queue").performClick()
        compose.runOnIdle { assertEquals(listOf("play", "queue"), calls) }
    }
    @Test fun `portrait home final banner clears measured dual capsules rather than a fixed guess`() {
        val rows = (1..12).map { track.copy(id = it.toLong(), title = "Song $it", dateAdded = it.toLong()) }
        compose.setContent { theme { CompositionLocalProvider(LocalBottomBarHeight provides 230) { Box(Modifier.size(400.dp, 850.dp)) {
            HomeScreen(rows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
                isScanning = false, onScanDevice = {}, onPickSafFiles = {}, onPlayTracks = { _, _ -> },
                onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {}, onNavigateSongs = {}, onNavigateAlbums = {},
                onNavigateArtists = {}, onNavigatePlaylists = {}, onNavigateFavourites = {}, onOpenStats = {})
        } } } }
        compose.onNodeWithTag("home_feed").performScrollToNode(hasTestTag("home_insights_card"))
        compose.onNodeWithTag("home_feed").performTouchInput { swipeUp() }
        val feed = compose.onNodeWithTag("home_feed").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("home_insights_card").fetchSemanticsNode().boundsInRoot
        assertTrue(feed.bottom - card.bottom >= 230f)
    }
    @Test fun `portrait library album grid has two columns and retains album navigation`() {
        var opened = ""
        val albums = (1..4).map { AlbumEntity(it.toLong(), "Album $it", "Artist $it", trackCount = 1) }
        compose.setContent { theme { Box(Modifier.size(400.dp, 950.dp)) {
            LibraryScreen(initialTab = LibraryTab.ALBUMS, tracks = listOf(track), albums = albums, artists = emptyList(),
                playlists = emptyList(), favourites = emptyList(), currentTrackId = null, isScanning = false,
                onSelectTab = {}, onScanDevice = {}, onPickSafFiles = {}, onPlayTracks = { _, _ -> },
                onToggleFavourite = { _, _ -> }, onPlayNext = {}, onAddToPlaylist = {}, onEditMetadata = {},
                onEnrichTrack = {}, onEnrichBatch = {}, onOpenAlbum = { opened = it.title }, onOpenArtist = {},
                onOpenPlaylist = {}, onCreatePlaylist = {})
        } } }
        val first = compose.onNodeWithTag("album_grid_Album 1-Artist 1").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("album_grid_Album 2-Artist 2").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, second.top, 1f)
        assertTrue(second.left > first.right)
        compose.onNodeWithTag("album_grid_Album 2-Artist 2").performClick()
        compose.runOnIdle { assertEquals("Album 2", opened) }
    }

}
