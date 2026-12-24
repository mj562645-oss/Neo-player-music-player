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
    private fun show(plays: Int) {
        val history = List(plays) { ListeningHistoryEntity(id = it.toLong(), trackId = 1, trackTitle = track.title, artistName = track.artist, albumName = track.album, genre = "Pop", durationListenedMs = 60000) }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            CompositionLocalProvider(LocalSongActions provides host) {
                ReplayScreen(history, listOf(track), onBack = {}, onClearHistory = {}, onPlayTracks = { _, _ -> }, onPauseLibrary = { { _: Boolean -> } })
            }
        } }
    }
    @Test fun `low data reports show live threshold and disabled reel`() {
        show(9)
        compose.onNodeWithText("9 of 10 qualifying plays").assertIsDisplayed()
        compose.onNodeWithTag("replay_launch").performScrollTo().assertIsNotEnabled()
    }
    @Test fun `ten plays unlock reel without inventing global listener rank`() {
        show(10)
        compose.onNodeWithTag("replay_launch").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Keep Listening to Unlock Your Replay").assertDoesNotExist()
    }
    @Test fun `month controls and all time period remain usable in empty state`() {
        show(0)
        compose.onNodeWithText("Months").performClick()
        compose.onNodeWithText("Jan").performClick().assertIsSelected()
        compose.onNodeWithText("All-Time").performClick().assertIsSelected()
        compose.onNodeWithText("0 of 10 qualifying plays").assertIsDisplayed()
    }
}
