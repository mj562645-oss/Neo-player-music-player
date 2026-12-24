package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.*
import com.neoplayer.app.ui.screens.CollectionDetailScreen
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1200dp-h900dp-land-mdpi")
class WideLibraryUiTest {
    @get:Rule val compose = createComposeRule()
    private val local = TrackEntity(1, title = "Local song", artist = "Artist", album = "Local album", contentUri = "content://media/1", relativePath = "Music/Live/", mediaVolume = "device")
    private val stream = local.copy(id = -2, title = "Stream song", album = "Stream album", contentUri = "https://audio.example.test/stream")
    private val host = SongActionHost(com.neoplayer.app.data.media.SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})

    @Composable private fun theme(content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) { CompositionLocalProvider(LocalSongActions provides host) { content() } }
    }
    @Composable private fun content(section: WideLibrarySection, source: LibrarySource = LibrarySource.ALL,
        onPlay: (List<TrackEntity>, Int) -> Unit = { _, _ -> }, onPin: (String) -> Unit = {}, pins: Set<String> = emptySet(),
        rows: List<TrackEntity> = listOf(local, stream), open: String? = null, onFavourite: (Long, Boolean) -> Unit = { _, _ -> }) {
        val tracks = rows.filter(source::accepts)
        val playlists = libraryPlaylists(listOf(PlaylistEntity(1, "Playlist")), listOf(PlaylistMemberRow(1, 1)), rows, source)
        CompositionLocalProvider(LocalWideLibrary provides true) {
            WideLibraryContent(section, tracks, playlists, emptyList(), null, pins, open, {}, {}, onPin, onPlay, onFavourite, {}, {}, source)
        }
    }
    @Test fun `workspace reserves fixed sidebar and main pane with sticky source switcher`() {
        compose.setContent { theme { Box(Modifier.size(1100.dp, 700.dp)) {
            WideLibraryWorkspace(true, WideLibrarySection.HOME, "Home", LibrarySource.ALL, {}, {}, emptyList(), {}, {}, {}) { Text("Main content") }
        } } }
        compose.onNodeWithTag("wide_library_sidebar").assertWidthIsEqualTo(240.dp)
        compose.onNodeWithTag("wide_library_source_ALL").assertIsSelected()
        compose.onNodeWithTag("wide_library_main").assertIsDisplayed()
        compose.onNodeWithText("Main content").assertIsDisplayed()
    }
    @Test fun `sidebar search navigation quick access and tools remain functional`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(1100.dp, 700.dp)) {
            WideLibraryWorkspace(true, WideLibrarySection.TRACKS, "Tracks", LibrarySource.ALL, {}, { calls += it.name },
                listOf(WideLibraryCollection("folder:device:Music/Live", "Live", "Local Files", listOf(local))),
                { calls += it.key }, { calls += "search" }, { calls += "tools" }) { }
        } } }
        compose.onNodeWithTag("wide_library_nav_TRACKS").assertIsSelected()
        compose.onNodeWithTag("wide_library_nav_ALBUMS").performClick()
        compose.onNodeWithTag("wide_library_search").performClick()
        compose.onNodeWithTag("wide_library_pinned_folder:device:Music/Live").performClick()
        compose.onNodeWithTag("wide_library_more").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("ALBUMS", "search", "folder:device:Music/Live", "tools"), calls) }
    }
    @Test fun `source switch filters real cards immediately without stale local albums`() {
        var source by mutableStateOf(LibrarySource.ALL)
        compose.setContent { theme { Box(Modifier.size(1100.dp, 700.dp)) {
            WideLibraryWorkspace(true, WideLibrarySection.ALBUMS, "Albums", source, { source = it }, {}, emptyList(), {}, {}, {}) {
                content(WideLibrarySection.ALBUMS, source)
            }
        } } }
        compose.onAllNodesWithText("Local album")[0].assertIsDisplayed()
        compose.onAllNodesWithText("Stream album")[0].assertIsDisplayed()
        compose.onNodeWithTag("wide_library_source_STREAMING").performClick()
        compose.onNodeWithText("Local album").assertDoesNotExist()
        compose.onAllNodesWithText("Stream album")[0].assertIsDisplayed()
        compose.onNodeWithTag("wide_library_source_LOCAL").performClick()
        compose.onNodeWithText("Stream album").assertDoesNotExist()
        compose.onAllNodesWithText("Local album")[0].assertIsDisplayed()
    }
    @Test fun `playlist pin actions identify the actual collection and can unpin`() {
        var pins by mutableStateOf(emptySet<String>())
        compose.setContent { theme { Box(Modifier.size(800.dp, 650.dp)) {
            content(WideLibrarySection.PLAYLISTS, pins = pins, onPin = { pins = if (it in pins) pins - it else pins + it })
        } } }
        compose.onNodeWithText("Pin Playlist").assertDoesNotExist()
        compose.onNodeWithTag("wide_library_card_playlist:1").performTouchInput { longClick() }
        compose.onNodeWithText("Pin Playlist").performClick()
        compose.runOnIdle { assertEquals(setOf("playlist:1"), pins) }
        compose.onNodeWithTag("wide_library_card_playlist:1").performTouchInput { longClick() }
        compose.onNodeWithText("Unpin Playlist").performClick()
        compose.runOnIdle { assertTrue(pins.isEmpty()) }
    }
    @Test fun `hybrid rows seek selected row in the exact visible queue and label sources`() {
        var played = emptyList<Long>(); var index = -1
        compose.setContent { theme { Box(Modifier.size(800.dp, 600.dp)) {
            content(WideLibrarySection.TRACKS, onPlay = { list, i -> played = list.map { it.id }; index = i })
        } } }
        compose.onNodeWithText("Artist · Local album").assertIsDisplayed()
        compose.onNodeWithContentDescription("Local Files · MP3").assertIsDisplayed()
        compose.onNodeWithTag("wide_stream_row_-2").performClick()
        compose.runOnIdle { assertEquals(listOf(1L, -2L), played); assertEquals(1, index) }
        compose.onNodeWithContentDescription("Song actions for Stream song").assertDoesNotExist()
        compose.onNodeWithTag("track_row_1").performClick()
        compose.runOnIdle { assertEquals(0, index) }
    }
    @Test fun `empty streaming mode explains available scope and offers real catalogue search`() {
        compose.setContent { theme { Box(Modifier.size(800.dp, 600.dp)) {
            content(WideLibrarySection.TRACKS, LibrarySource.STREAMING, rows = listOf(local))
        } } }
        compose.onNodeWithText("No known streaming entries in this view yet.").assertIsDisplayed()
        compose.onNodeWithText("Search licensed online catalogues").assertIsDisplayed()
        compose.onNodeWithTag("track_row_1").assertDoesNotExist()
    }
    @Test fun `last track clears measured floating mini player height`() {
        val rows = (1..150).map { local.copy(id = it.toLong(), title = "Song $it") }
        compose.setContent { theme { CompositionLocalProvider(LocalBottomBarHeight provides 160) { Box(Modifier.size(800.dp, 650.dp)) {
            content(WideLibrarySection.TRACKS, rows = rows)
        } } } }
        compose.onNodeWithTag("wide_library_tracks").performScrollToNode(hasTestTag("track_row_150"))
        compose.onNodeWithTag("wide_library_tracks").performTouchInput { swipeUp() }
        val list = compose.onNodeWithTag("wide_library_tracks").fetchSemanticsNode().boundsInRoot
        val row = compose.onNodeWithTag("track_row_150").fetchSemanticsNode().boundsInRoot
        assertTrue("Last row must clear actual dock height", list.bottom - row.bottom >= 160f)
        compose.onAllNodesWithTag("track_row_1").assertCountEquals(0)
    }
    @Test fun `mini player uses existing transport quick actions seeking and expansion callbacks`() {
        val calls = mutableListOf<String>()
        var seekMs = -1L
        compose.setContent { theme { Box(Modifier.size(1150.dp, 500.dp)) {
            WideMiniPlayer(
                state = PlaybackUiState(currentTrack = local, durationMs = 1000, positionMs = 500),
                onPlay = { calls += "play" }, onPrevious = { calls += "previous" },
                onNext = { calls += "next" }, onShuffle = { calls += "shuffle" },
                onRepeat = { calls += "repeat" }, onLyrics = { calls += "lyrics" },
                onQueue = { calls += "queue" }, onEqualizer = { calls += "equalizer" },
                onMore = { calls += "more" }, onSeek = { seekMs = it }, onExpand = { calls += "expand" }
            )
        } } }
        listOf("play_pause", "previous", "next", "shuffle", "repeat", "more", "lyrics", "queue", "equalizer", "expand").forEach {
            compose.onNodeWithTag("wide_mini_$it").performClick()
        }
        // Use the merged tree intentionally: the scrubber must remain separately accessible
        // inside the tappable capsule, not merely discoverable with useUnmergedTree.
        compose.onNodeWithTag("wide_mini_seek").assertIsDisplayed()
            .assertContentDescriptionEquals("Playback position")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.3f) }
        compose.runOnIdle {
            assertEquals(listOf("play", "previous", "next", "shuffle", "repeat", "more", "lyrics", "queue", "equalizer", "expand"), calls)
            assertEquals(300L, seekMs)
        }
        compose.onNodeWithTag("wide_mini_play_pause").assertHeightIsAtLeast(44.dp)
        compose.onNodeWithTag("wide_mini_player").assertWidthIsEqualTo(720.dp)
    }
    @Test fun `compact tablet player stacks metadata without losing transport and utility actions`() {
        val calls = mutableListOf<String>()
        compose.setContent { theme { Box(Modifier.size(600.dp, 500.dp)) {
            WideMiniPlayer(state = PlaybackUiState(currentTrack = stream),
                onPlay = { calls += "play" }, onPrevious = {}, onNext = {}, onShuffle = {}, onRepeat = {},
                onLyrics = { calls += "lyrics" }, onQueue = { calls += "queue" },
                onEqualizer = { calls += "equalizer" }, onMore = { calls += "more" }, onSeek = {}, onExpand = {})
        } } }
        listOf("play_pause", "lyrics", "queue", "equalizer", "more").forEach {
            compose.onNodeWithTag("wide_mini_$it").assertIsDisplayed().performClick()
        }
        compose.onNodeWithText("Stream song").assertIsDisplayed()
        compose.onNodeWithTag("wide_mini_player").assertHeightIsAtLeast(100.dp)
        compose.runOnIdle { assertEquals(listOf("play", "lyrics", "queue", "equalizer", "more"), calls) }
    }
    @Test fun `narrow fallback adds no sidebar while empty mini adds no dead controls`() {
        compose.setContent { theme {
            WideLibraryWorkspace(false, WideLibrarySection.HOME, "Home", LibrarySource.ALL, {}, {}, emptyList(), {}, {}, {}) {
                Text("Phone library")
            }
            WideMiniPlayer(state = PlaybackUiState(), onPlay = {}, onPrevious = {}, onNext = {},
                onShuffle = {}, onRepeat = {}, onLyrics = {}, onQueue = {}, onEqualizer = {},
                onMore = {}, onSeek = {}, onExpand = {})
        } }
        compose.onNodeWithTag("wide_library_workspace").assertDoesNotExist()
        compose.onNodeWithTag("wide_mini_player").assertDoesNotExist()
        compose.onNodeWithText("Phone library").assertIsDisplayed()
    }
    @Test fun `wide favourite passes current flag to the shared toggle owner`() {
        var flag: Boolean? = null
        compose.setContent { theme { Box(Modifier.size(800.dp, 600.dp)) {
            content(WideLibrarySection.TRACKS, rows = listOf(local.copy(isFavourite = true)), onFavourite = { _, current -> flag = current })
        } } }
        compose.onNodeWithContentDescription("Liked").performClick()
        compose.runOnIdle { assertEquals(true, flag) }
    }
    @Test fun `local artist filter hides remote loading search and refresh affordances`() {
        compose.setContent { theme { CompositionLocalProvider(LocalWideLibrary provides true) {
            CollectionDetailScreen(title = "Artist", subtitle = "Artist", artworkUri = null,
                isCircularArtwork = true, allowRemoteArtistContent = false, tracks = listOf(local), currentTrackId = null,
                isLoadingArtistProfile = true, onBack = {}, onPlayAll = { _, _ -> }, onShuffleAll = {},
                onRefreshArtistProfile = {}, onToggleFavourite = { _, _ -> }, onPlayNext = {}, onAddToPlaylist = {},
                onEditMetadata = {}, onEnrichTrack = {}, onDeleteTrack = {})
        } } }
        compose.onNodeWithContentDescription("Sync Artist Portrait & Discography").assertDoesNotExist()
        compose.onNodeWithText("Search Artist tracks across licensed catalogues...").assertDoesNotExist()
        compose.onNodeWithTag("track_row_1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1 tracks · Local Files").assertIsDisplayed()
    }

}
