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
import com.neoplayer.app.ui.screens.HomeScreen
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1600dp-h1100dp-land-mdpi")
class UnifiedWideHomeTest {
    @get:Rule val compose = createComposeRule()
    private val tracks = (1..20).map { TrackEntity(it.toLong(), title = "Song $it", artist = "Artist $it", album = "Album $it",
        contentUri = "content://media/$it", isFavourite = it == 1, dateAdded = it.toLong(), lastPlayedAt = 100) }
    private val artists = (1..8).map { ArtistEntity(it.toLong(), "Artist $it", trackCount = 1) }
    private val albums = (1..8).map { AlbumEntity(it.toLong(), "Album $it", "Artist $it", trackCount = 1) }
    private val mixes = (1..4).map { NeoGeneratedMix("$it", "Neo mix $it", "BY NEO", "Your real local favourites", "Local", tracks.take(4)) }
    private val history = listOf(ListeningHistoryEntity(trackId = 1, trackTitle = "Song 1", artistName = "Artist 1",
        albumName = "Album 1", genre = "Rock", durationListenedMs = 240_000))
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    private val labels = listOf("Library", "Folders / Import", "Playing queue", "Equalizer", "Downloads", "Listening stats",
        "Music Radar", "Lyrics", "Scan media", "Settings", "About")
    @Composable private fun theme(content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalSongActions provides host, LocalWideGlass provides true) { content() }
        }
    }
    @Composable private fun drawer(calls: MutableList<String> = mutableListOf()) {
        NeoDrawerContent(tracks.first(), 20, 7, 12, ThemeMode.DARK, "library", {},
            { calls += "Library" }, { calls += "Folders / Import" }, { calls += "Playing queue" }, { calls += "Equalizer" },
            { calls += "Listening stats" }, { calls += "Downloads" }, { calls += "Music Radar" },
            { calls += "Lyrics" }, { calls += "Scan media" }, { calls += "Settings" }, { calls += "About" },
            { calls += it.name }, permanent = true, onOpenNowPlaying = { calls += "player" })
    }
    @Composable private fun home(wide: Boolean = true, onAction: (String) -> Unit = {}) {
        HomeScreen(tracks, albums, artists, listOf(PlaylistEntity(1, "Saved playlist")), tracks.take(1), tracks.take(12), tracks.take(12),
            history, mixes, false, PlaybackUiState(currentTrack = tracks.first(), isPlaying = true, durationMs = 100_000, positionMs = 20_000),
            {}, {}, { list, index -> onAction("play:${list[index].id}") }, { onAction("pause") }, { onAction("next") }, { onAction("like") },
            { onAction("player") }, { onAction("album") }, { onAction("artist") }, { onAction("playlist") },
            { onAction("songs") }, { onAction("albums") }, { onAction("artists") }, { onAction("playlists") }, { onAction("liked") },
            { onAction("recent") }, { onAction("stats") }, wideLayout = wide)
    }
    @Test fun `permanent sidebar uses drawer order real badges and bottom theme without a hamburger`() {
        compose.setContent { theme { Box(Modifier.size(1400.dp, 1000.dp)) {
            WideLibraryWorkspace(true, WideLibrarySection.HOME, "Home", LibrarySource.ALL, {}, {}, emptyList(), {}, {}, {},
                sidebar = { drawer() }, utilityHeader = { TopSearchHeader(12, true, {}, {}, {}, {}, showMenu = false) }, showSectionHeader = false) {
                Box(Modifier.fillMaxSize().testTag("main"))
            }
        } } }
        compose.onNodeWithTag("unified_wide_sidebar").assertWidthIsEqualTo(250.dp)
        var last = 0f
        labels.forEach { label ->
            val item = compose.onNodeWithTag("drawer_item_$label").performScrollTo().fetchSemanticsNode().boundsInRoot
            assertTrue(label, item.top > last); last = item.top
        }
        compose.onNodeWithTag("drawer_theme_switcher").assertIsDisplayed()
        compose.onNodeWithText("20", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("7", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("9+", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("open_drawer_button").assertDoesNotExist()
        compose.onNodeWithTag("top_search_bar").assertIsDisplayed()
    }
    @Test fun `all twelve sidebar actions dispatch the existing callbacks and card can collapse`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(250.dp, 1000.dp)) { drawer(calls) } } }
        compose.onNodeWithTag("drawer_now_playing").performClick()
        labels.forEach { compose.onNodeWithTag("drawer_item_$it").performScrollTo().performClick() }
        compose.onNodeWithTag("drawer_theme_LIGHT").assertDoesNotExist()
        compose.onNodeWithTag("drawer_theme_SYSTEM").assertDoesNotExist()
        compose.onNodeWithTag("drawer_theme_DARK").performClick()
        compose.runOnIdle { assertEquals(listOf("player") + labels + "DARK", calls) }
        compose.onNodeWithContentDescription("Collapse now playing card").performClick()
        compose.onNodeWithTag("drawer_now_playing").assertDoesNotExist()
        compose.onNodeWithTag("unified_wide_sidebar").assertIsDisplayed()
    }
    @Test fun `wide utility bar preserves search output and notification callbacks`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { TopSearchHeader(12, true, {}, { calls += "search" }, { calls += "cast" }, { calls += "radar" }, showMenu = false) } }
        compose.onNodeWithTag("top_search_bar").performClick()
        compose.onNodeWithContentDescription("Audio Output Device").performClick()
        compose.onNodeWithTag("radar_bell_button").performClick()
        compose.runOnIdle { assertEquals(listOf("search", "cast", "radar"), calls) }
    }
    @Test fun `wide hero and six real shortcuts split forty five fifty five without losing controls`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(1150.dp, 950.dp)) { home(onAction = { calls += it }) } } }
        compose.onNodeWithTag("home_wide_hero_split").assertIsDisplayed()
        val hero = compose.onNodeWithTag("home_live_hero").fetchSemanticsNode().boundsInRoot
        val quick = compose.onNodeWithTag("home_quick_access").fetchSemanticsNode().boundsInRoot
        assertTrue(hero.right < quick.left)
        assertEquals(0.45f, hero.width / (hero.width + quick.width), 0.02f)
        compose.onNodeWithTag("home_shortcut_Liked Songs").performClick()
        compose.onNodeWithTag("home_live_hero").performTouchInput { longClick() }
        compose.onNodeWithText("Pause").performClick()
        compose.onNodeWithTag("home_live_hero").performTouchInput { longClick() }
        compose.onNodeWithText("Like").performClick()
        compose.onNodeWithTag("home_live_hero").performTouchInput { longClick() }
        compose.onNodeWithText("Next").performClick()
        compose.runOnIdle { assertEquals(listOf("play:1", "pause", "like", "next"), calls) }
    }
    @Test fun `existing home sections keep real mixes artist cards and insights actions`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(1150.dp, 950.dp)) { home(onAction = { calls += it }) } } }
        listOf("Made For You · By Neo", "Jump back in", "Albums featuring songs you like", "Made For You", "Recommended Artists", "Rediscover", "Recently Added").forEach {
            compose.onNodeWithTag("home_feed").performScrollToNode(hasText(it))
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithTag("home_feed").performScrollToNode(hasTestTag("home_insights_card"))
        compose.onNodeWithTag("home_insights_card").performClick()
        compose.runOnIdle { assertEquals(listOf("stats"), calls) }
        compose.onNodeWithText("1 play this week · 0h 4m · Top: Artist 1 (Rock)").assertExists()
    }
    @Test fun `wide neo shelf fits four columns and artist shelf fits six circular portraits`() {
        compose.setContent { theme { Box(Modifier.size(1150.dp, 950.dp)) { home() } } }
        compose.onNodeWithTag("home_feed").performScrollToNode(hasTestTag("home_neo_mix_1"))
        val first = compose.onNodeWithTag("home_neo_mix_1").fetchSemanticsNode().boundsInRoot
        val fourth = compose.onNodeWithTag("home_neo_mix_4").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, fourth.top, 1f)
        assertTrue(fourth.right <= 1150f)
        compose.onNodeWithTag("home_feed").performScrollToNode(hasTestTag("home_artist_1"))
        compose.onNodeWithTag("home_artist_6").assertIsDisplayed()
    }
    @Test fun `large fonts and short panes stack hero without breaking shortcut grid or theme footer`() {
        compose.setContent { theme {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.8f)) {
                Row(Modifier.size(1050.dp, 650.dp)) {
                    drawer()
                    Box(Modifier.weight(1f)) { home() }
                }
            }
        } }
        compose.onNodeWithTag("home_wide_hero_split").assertDoesNotExist()
        compose.onNodeWithTag("home_live_hero").assertExists()
        compose.onNodeWithTag("drawer_theme_switcher").assertIsDisplayed()
        compose.onNodeWithTag("drawer_item_Settings").performScrollTo().assertIsDisplayed()
    }
    @Test fun `portrait home keeps editorial menu and featured carousel`() {
        compose.setContent { theme { Column(Modifier.size(400.dp, 950.dp)) {
            Box(Modifier.weight(1f)) { home(wide = false) }
        } } }
        compose.onNodeWithTag("open_drawer_button").assertIsDisplayed()
        compose.onNodeWithTag("home_wide_hero_split").assertDoesNotExist()
        compose.onNodeWithTag("home_featured_carousel").assertExists()
    }
}
