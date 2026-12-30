package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.ui.screens.SearchBrowseSection
import com.neoplayer.app.ui.screens.SearchScreen
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w700dp-h1100dp-mdpi")
class SearchCardPlaybackTest {
    @get:Rule val compose = createComposeRule()
    private val tracks = listOf(
        TrackEntity(1, title = "Older", artist = "Artist", album = "Album", genre = "Pop", dateAdded = 10, playCount = 10, contentUri = "content://media/1"),
        TrackEntity(2, title = "Newest", artist = "Artist", album = "Album", genre = "Pop", dateAdded = 30, playCount = 0, contentUri = "content://media/2"),
        TrackEntity(3, title = "Most played", artist = "Artist", album = "Album", genre = "Pop", dateAdded = 20, playCount = 20, contentUri = "content://media/3")
    )
    private val calls = mutableListOf<Pair<List<Long>, Int>>()
    private val play: (List<TrackEntity>, Int) -> Unit = { queue, index -> calls += queue.map { it.id } to index }
    @Composable private fun browse(items: List<TrackEntity> = tracks) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            Box(Modifier.width(600.dp)) {
                SearchBrowseSection(items, emptyList(), emptyList(), emptyList(), {}, {}, {}, {}, {}, {}, {}, onPlayTracks = play)
            }
        }
    }
    @Test fun `recent artwork and caption taps play the selected song exactly once with displayed queue order`() {
        compose.setContent { browse() }
        compose.onNodeWithTag("search_recent_card_2_artwork", useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(listOf(2L, 3L, 1L) to 0), calls) }
        compose.onNodeWithText("Newest").performClick()
        compose.runOnIdle { assertEquals(2, calls.size); assertEquals(listOf(2L, 3L, 1L) to 0, calls.last()) }
    }
    @Test fun `repeat cards use the repeat shelf queue and correct selected index`() {
        compose.setContent { browse() }
        compose.onNodeWithTag("search_repeat_card_1").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(3L, 1L) to 1), calls) }
    }
    @Test fun `unavailable or excluded songs do not become dead playback cards or queue entries`() {
        compose.setContent { browse(tracks + listOf(
            tracks.first().copy(id = 4, title = "Missing", availability = "MISSING", dateAdded = 100, playCount = 100),
            tracks.first().copy(id = 5, title = "Excluded", isExcluded = true, dateAdded = 90, playCount = 90)
        )) }
        compose.onNodeWithTag("search_recent_card_4").assertDoesNotExist()
        compose.onNodeWithTag("search_repeat_card_5").assertDoesNotExist()
        compose.onNodeWithTag("search_recent_card_2").performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(2L, 3L, 1L) to 0), calls) }
    }
    @Test fun `search screen wires browse song cards to its real playback callback`() {
        val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalSongActions provides host) {
                Box(Modifier.size(600.dp, 1000.dp)) {
                    SearchScreen(tracks, emptyList(), emptyList(), emptyList(), emptyList(), currentTrackId = null,
                        onBack = {}, onRecordSearch = {}, onClearHistory = {}, onPlayTracks = play,
                        onOpenAlbum = {}, onOpenArtist = {}, onOpenPlaylist = {}, onToggleFavourite = { _, _ -> },
                        onPlayNext = {}, onAddToPlaylist = {}, onEditMetadata = {}, onEnrichTrack = {}, onDeleteTrack = {},
                        contentWindowInsets = WindowInsets(0))
                }
            }
        } }
        compose.onNodeWithTag("search_recent_card_2").performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(2L, 3L, 1L) to 0), calls) }
    }
}
