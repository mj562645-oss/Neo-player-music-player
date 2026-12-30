package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.ui.screens.ReplayScreen
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReplayDashboardTest {
    @get:Rule val compose = createComposeRule()
    private val host = SongActionHost(SongSelection(), { _, _, _, _ -> }, {}, { _, _, _, _ -> }, { _, _ -> }, {})
    private val track = TrackEntity(1, title = "My song", artist = "My artist", album = "My album", contentUri = "content://media/1", durationMs = 120000)
    private fun show(plays: Int, millis: Long = 60000, save: (suspend (String, List<Long>) -> Boolean)? = null) {
        val history = List(plays) { ListeningHistoryEntity(id = it.toLong(), trackId = 1, trackTitle = track.title, artistName = track.artist, albumName = track.album, genre = "Pop", durationListenedMs = millis) }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalSongActions provides host) {
                ReplayScreen(history, listOf(track), onBack = {}, onClearHistory = {}, onPlayTracks = { _, _ -> }, onPauseLibrary = { { _: Boolean -> } }, onSaveReplayPlaylist = save)
            }
        } }
    }
    @Test fun `ranked replay snapshot can be saved without starting playback`() {
        var savedName: String? = null
        var savedIds = emptyList<Long>()
        show(15, 120000) { name, ids -> savedName = name; savedIds = ids; true }
        compose.onNodeWithTag("replay_dashboard_list").performScrollToNode(hasTestTag("replay_save_playlist"))
        compose.onNodeWithTag("replay_save_playlist").performScrollTo().performClick()
        compose.onNodeWithText("Saved to Playlists").assertExists()
        compose.runOnIdle {
            org.junit.Assert.assertEquals("Top Songs of ${java.time.LocalDate.now().year}", savedName)
            org.junit.Assert.assertEquals(listOf(1L), savedIds)
        }
    }
    @Test fun `low data reports show both milestones and hide reel hero`() {
        show(9)
        compose.onNodeWithText("9 / 15 qualifying plays • 9 / 30 minutes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("replay_hero").assertDoesNotExist()
        compose.onNodeWithTag("replay_launch").assertDoesNotExist()
    }
    @Test fun `fifteen plays and thirty minutes unlock the updated reel`() {
        show(15, 120000)
        compose.onNodeWithTag("replay_launch").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("replay_unlock_progress").assertDoesNotExist()
    }
    @Test fun `month controls and all time period remain usable in empty state`() {
        show(0)
        compose.onNode(hasText("Jan") and hasClickAction()).performClick().assertIsSelected()
        compose.onNodeWithText("${java.time.LocalDate.now().year} ⌄").performClick()
        compose.onNodeWithText("All Time").performClick()
        compose.onNodeWithText("All Time ⌄").assertIsDisplayed()
        compose.onNodeWithText("0 / 15 qualifying plays • 0 / 30 minutes").performScrollTo().assertIsDisplayed()
    }
}
