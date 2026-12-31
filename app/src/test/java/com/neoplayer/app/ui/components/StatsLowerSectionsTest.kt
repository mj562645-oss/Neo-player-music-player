package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.ui.screens.*
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w1000dp-h1000dp-mdpi")
class StatsLowerSectionsTest {
    @get:Rule val compose = createComposeRule()
    private fun event(id: Long = 1, title: String = "Song $id", album: String = "Album $id") =
        ListeningHistoryEntity(id, id, title, "Artist", album, "Rock", durationListenedMs = 120_000)
    @Composable private fun theme(dark: Boolean = true, content: @Composable () -> Unit) {
        NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true, palette = NeoPalettes.CobaltStudio)) { content() }
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun color(text: String): androidx.compose.ui.graphics.Color {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color
    }
    @Test fun `activity has six rounded slots and only nonzero peak is selected`() {
        compose.setContent { theme { Box(Modifier.width(400.dp)) { StatsActivityChart(listOf(0, 1, 2, 1, 4, 0), 4) } } }
        compose.onNodeWithText("When You Listen").assertIsDisplayed()
        compose.onNodeWithText("Most active: Evening").assertIsDisplayed()
        for (index in 0..5) {
            val node = compose.onNodeWithTag("stats_activity_bar_$index")
            if (index == 4) node.assertIsSelected() else node.assertIsNotSelected()
        }
        assertEquals(72f, bounds("stats_activity_bar_4").height, 1f)
    }
    @Test fun `album covers are 144 dp squares with open captions and a working expand action`() {
        val albums = statsAlbumSummaries((1L..7L).map { event(it) })
        var expands = 0; var plays = 0
        compose.setContent { theme { Box(Modifier.width(400.dp)) {
            StatsAlbumsShelf(albums, false, { expands++ }, { true }, { plays++ })
        } } }
        val first = bounds("stats_album_cover_1"); val second = bounds("stats_album_cover_2")
        assertEquals(144f, first.width, 1f); assertEquals(144f, first.height, 1f)
        assertEquals(12f, second.left - first.right, 1f)
        compose.onAllNodesWithText("Artist · 2m", useUnmergedTree = true).onFirst().assertExists() // one per visible album
        compose.onNodeWithTag("stats_albums_expand").performClick()
        compose.onNodeWithText("Album 1").performClick()
        compose.runOnIdle { assertEquals(1, expands); assertEquals(1, plays) }
    }
    @Test fun `genre rows expose measured fractions and six dp accent tracks`() {
        compose.setContent { theme(false) { Box(Modifier.width(400.dp)) {
            StatsGenresBreakdown(listOf(StatsGenreSummary("Rock", 4, 8, 0.8f), StatsGenreSummary("Jazz", 1, 2, 0.2f)))
        } } }
        compose.onNodeWithText("4 plays · 8m").assertIsDisplayed()
        compose.onNodeWithText("1 play · 2m").assertIsDisplayed()
        val progress = compose.onNodeWithTag("stats_genre_Rock").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0.8f, progress.current, 0f)
        compose.onNodeWithTag("stats_genre_Rock").assertHeightIsEqualTo(6.dp)
    }
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun `history rows share exact geometry and only current title has accent ink`() {
        var dark by mutableStateOf(true)
        compose.setContent { theme(dark) { Column(Modifier.width(400.dp)) {
            StatsPlaybackLogRow(event(1), 1)
            StatsPlaybackLogRow(event(2), 1)
        } } }
        val titleBounds = compose.onNodeWithText("Song 1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val captionBounds = compose.onAllNodesWithText("Artist · Album 1", useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
        assertEquals("row=${bounds("stats_log_1")}; art=${bounds("stats_log_art_1")}; title=$titleBounds; caption=$captionBounds", 58f, bounds("stats_log_1").height, 0.5f)
        compose.onNodeWithTag("stats_log_2").assertHeightIsEqualTo(58.dp)
        compose.onNodeWithTag("stats_log_art_1", useUnmergedTree = true).assertWidthIsEqualTo(44.dp).assertHeightIsEqualTo(44.dp)
        assertEquals(bounds("stats_log_1").left + 56f, bounds("stats_log_divider_1").left, 1f)
        assertEquals(NeoPalettes.CobaltStudio.accent, color("Song 1"))
        assertNotEquals(color("Song 1"), color("Song 2"))
        compose.runOnIdle { dark = false }
        assertEquals(com.neoplayer.app.ui.theme.contrastAccent(NeoPalettes.CobaltStudio.accent, com.neoplayer.app.ui.theme.NeoBases.lightBackground), color("Song 1"))
        assertNotEquals(color("Song 1"), color("Song 2"))
    }
    @Test fun `stats has no private aura and privacy note clears taller accessibility dock`() {
        val history = (1L..25L).map { event(it) }
        compose.setContent { theme { CompositionLocalProvider(LocalBottomBarHeight provides 240) {
            Box(Modifier.size(420.dp, 900.dp)) { StatsScreen(history, emptyList(), onBack = {}, onClearHistory = {}, onPlayTracks = { _, _ -> }) }
        } } }
        compose.onNodeWithTag("stats_top_aura").assertDoesNotExist()
        compose.onNodeWithTag("stats_feed").performScrollToNode(hasTestTag("stats_genres"))
        compose.onNodeWithTag("stats_top_aura").assertDoesNotExist()
        compose.onNodeWithTag("stats_feed").performScrollToNode(hasTestTag("stats_privacy_note"))
        assertTrue(bounds("stats_feed").bottom - bounds("stats_privacy_note").bottom >= 263f)
    }
    @Test fun `large font chart and genre metadata do not collide in narrow layouts`() {
        compose.setContent { theme(false) { CompositionLocalProvider(LocalDensity provides Density(1f, 1.8f)) {
            Column(Modifier.width(320.dp)) {
                StatsActivityChart(listOf(1, 0, 0, 0, 2, 0), 4)
                StatsGenresBreakdown(listOf(StatsGenreSummary("Alternative Rock", 2, 4, 1f)))
            }
        } } }
        val title = compose.onNodeWithText("When You Listen").fetchSemanticsNode().boundsInRoot
        val subtitle = compose.onNodeWithText("Most active: Evening").fetchSemanticsNode().boundsInRoot
        assertTrue(subtitle.top >= title.bottom)
        val name = compose.onNodeWithText("Alternative Rock").fetchSemanticsNode().boundsInRoot
        val total = compose.onNodeWithText("2 plays · 4m").fetchSemanticsNode().boundsInRoot
        assertTrue(total.top >= name.bottom)
    }
}
