package com.neoplayer.app.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class LightLyricsUiTest {
    @get:Rule val compose = createComposeRule()
    private val swatches = ChameleonSwatches(0xFFCE2770.toInt(), 0xFF235EE0.toInt(), -1, -1)
    private val colors = LightLyricsStyle.colors(swatches)
    private lateinit var root: View

    private fun textStyle(tag: String): androidx.compose.ui.text.TextStyle {
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
        return result.single().layoutInput.style
    }

    @Test fun `light lyrics opts in while ordinary player and dark lyrics retain the dark reference`() {
        var dark by mutableStateOf(false)
        var lyrics by mutableStateOf(true)
        var observed: ArtworkColors? = null
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            AdaptiveArtworkTheme(null, "cover", swatches.primaryArgb, swatches.secondaryArgb,
                followAppearance = true, lightLyrics = lyrics) {
                val palette = LocalArtworkColors.current
                SideEffect { observed = palette }
                androidx.compose.material3.Text("Palette")
            }
        } }
        compose.runOnIdle { assertTrue(observed!!.bright); assertTrue(observed!!.foreground!!.deepInk); lyrics = false }
        compose.runOnIdle { assertEquals(PlaybackForeground.reference(), observed!!.foreground); lyrics = true; dark = true }
        compose.runOnIdle { assertEquals(PlaybackForeground.reference(), observed!!.foreground) }
    }

    @Test fun `active lyric is heavy and upcoming is semibold with shared ink and seek intact`() {
        val lines = LrcParser.parse("[00:00.00]Already sung\n[00:01.00]Active line\n[00:02.00]Upcoming line")
        var sought = -1L
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            CompositionLocalProvider(LocalPlaybackForeground provides colors.foreground, LocalArtworkColors provides colors) {
                Box(Modifier.size(400.dp, 700.dp).background(LightLyricsStyle.frost)) {
                    SyncedLyricsList(1, lines, 1, false, true, 30.sp, 18.dp, colors.ink,
                        { sought = it }, centerActive = true)
                }
            }
        } }
        compose.onNodeWithTag("lyrics_line_1").assertIsSelected()
        assertEquals(FontWeight.ExtraBold, textStyle("lyrics_line_1").fontWeight)
        assertEquals(FontWeight.SemiBold, textStyle("lyrics_line_2").fontWeight)
        assertEquals(colors.ink, textStyle("lyrics_line_1").color)
        assertEquals(colors.ink, textStyle("lyrics_line_2").color)
        compose.onNodeWithTag("lyrics_line_2").performClick()
        compose.runOnIdle { assertEquals(2000L, sought) }
    }

    @Test fun `elapsed uses solid primary ink and remaining uses contrast bounded tint`() {
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            CompositionLocalProvider(LocalPlaybackForeground provides colors.foreground) {
                WaveformScrubber("light", 1000, 10000, true, {})
            }
        } }
        assertEquals(colors.ink, textStyle("now_playing_seek_slider_elapsed").color)
        val remaining = textStyle("now_playing_seek_slider_remaining").color
        assertEquals(colors.foreground!!.remaining, remaining)
        assertTrue(LightLyricsStyle.contrast(remaining) >= 4.5)
    }

    @Test fun `real light lyrics route shares active lyric ink with transport scrubber and restores normal player`() {
        var mode by mutableStateOf(true)
        val track = com.neoplayer.app.data.local.TrackEntity(1, title = "Song", artist = "Artist", album = "Album",
            contentUri = "content://media/1", dominantColorArgb = swatches.primaryArgb,
            secondaryColorArgb = swatches.secondaryArgb)
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            com.neoplayer.app.ui.screens.NowPlayingScreen(
                playbackState = com.neoplayer.app.playback.PlaybackUiState(currentTrack = track, positionMs = 1500,
                    durationMs = 10000), showRemainingTime = true, artworkMode = ArtworkMode.ALBUM_COVER,
                onToggleArtworkMode = {}, onDismiss = {}, onTogglePlayPause = {}, onPrevious = {}, onNext = {},
                onSeekTo = {}, onToggleShuffle = {}, onCycleRepeat = {}, onToggleLike = {}, onVolumeChange = {},
                onOpenLyrics = {}, onOpenEqualizer = {}, onOpenQueue = {}, onOpenTrackOptions = {},
                onOpenEditMetadata = {}, onOpenAudioOutput = {}, lyricsMode = mode,
                lyrics = com.neoplayer.app.data.local.LyricsEntity(1, syncedLrc = "[00:01.00]Active line"))
        } }
        compose.onNodeWithTag("light_lyrics_artwork_frost").assertExists()
        val active = textStyle("lyrics_line_0").color
        assertTrue(LightLyricsStyle.contrast(active) >= 7)
        assertEquals(active, textStyle("now_playing_seek_slider_elapsed").color)
        compose.runOnIdle { mode = false }
        compose.onNodeWithTag("light_lyrics_artwork_frost").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_artwork_shade").assertExists()
    }

    @Test fun `actual frost compositor protects ink over a black cover`() {
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("frost"), colors) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
        }
        val bounds = compose.onNodeWithTag("frost").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            for (y in listOf(10, 200, 390)) {
                val background = Color(bitmap.getPixel(bounds.left.toInt() + 100, bounds.top.toInt() + y))
                assertTrue(background.red > 0.90f && background.green > 0.90f && background.blue > 0.90f)
                assertTrue(LightLyricsStyle.contrast(colors.ink, background) >= 7)
            }
            bitmap.recycle()
        }
    }
}
