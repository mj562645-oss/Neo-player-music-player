package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.ui.screens.SearchScreen
import com.neoplayer.app.ui.theme.LocalBottomBarHeight
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SearchInsetsTest {
    @get:Rule val compose = createComposeRule()
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    private val insets = WindowInsets(top = 32.dp, bottom = 24.dp)

    @Composable private fun search() {
        SearchScreen(tracks = emptyList(), albums = emptyList(), artists = emptyList(), playlists = emptyList(),
            recentSearches = (1..40).map { "Recent query $it" }, currentTrackId = null,
            onBack = {}, onRecordSearch = {}, onClearHistory = {}, onPlayTracks = { _, _ -> },
            onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {}, onToggleFavourite = { _, _ -> },
            onPlayNext = {}, onAddToPlaylist = {}, onEditMetadata = {}, onEnrichTrack = {}, onDeleteTrack = {},
            contentWindowInsets = insets)
    }

    @Test fun `search reserves top and bottom system insets when no shell header exists`() {
        var density = 1f
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalSongActions provides host) {
            density = LocalDensity.current.density
            Box(Modifier.size(320.dp, 600.dp).testTag("frame")) { search() }
        } } }
        val frame = compose.onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
        val content = compose.onNodeWithTag("search_safe_content").fetchSemanticsNode().boundsInRoot
        assertEquals(32f * density, content.top - frame.top, 1f)
        assertEquals(24f * density, frame.bottom - content.bottom, 1f)
        compose.onNodeWithTag("search_input_field").assertIsDisplayed()
    }

    @Test fun `shell covered insets are consumed rather than padded twice`() {
        var density = 1f
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalSongActions provides host) {
            density = LocalDensity.current.density
            Box(Modifier.size(320.dp, 600.dp).testTag("frame")) {
                val covered = PaddingValues(top = 32.dp, bottom = 24.dp)
                Box(Modifier.fillMaxSize().padding(covered).consumeWindowInsets(covered)) { search() }
            }
        } } }
        val frame = compose.onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
        val content = compose.onNodeWithTag("search_safe_content").fetchSemanticsNode().boundsInRoot
        assertEquals(32f * density, content.top - frame.top, 1f)
        assertEquals(24f * density, frame.bottom - content.bottom, 1f)
    }

    @Test fun `last search card can scroll above the measured floating dock`() {
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalSongActions provides host, LocalBottomBarHeight provides 120) {
            Box(Modifier.size(320.dp, 600.dp)) { search() }
        } } }
        compose.onNodeWithTag("search_results").performScrollToNode(hasTestTag("search_catalogue_info"))
        compose.onNodeWithTag("search_results").performTouchInput { swipeUp() }
        val list = compose.onNodeWithTag("search_results").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithTag("search_catalogue_info").fetchSemanticsNode().boundsInRoot
        assertTrue("Last card must clear the actual dock height", list.bottom - footer.bottom >= 119f)
    }
}
