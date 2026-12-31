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
    private val colors = LightPlaybackStyle.colors(swatches)
    private lateinit var root: View

    private fun textStyle(tag: String): androidx.compose.ui.text.TextStyle {
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
        return result.single().layoutInput.style
    }

    @Test fun `playback follows appearance consistently without a separate lyrics palette`() {
        var dark by mutableStateOf(false)
        var observed: ArtworkColors? = null
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            AdaptiveArtworkTheme(null, "cover", swatches.primaryArgb, swatches.secondaryArgb,
                followAppearance = true) {
                val palette = LocalArtworkColors.current
                SideEffect { observed = palette }
                androidx.compose.material3.Text("Palette")
            }
        } }
        compose.runOnIdle { assertFalse(observed!!.bright); assertFalse(observed!!.foreground!!.deepInk); dark = true }
        compose.runOnIdle { assertEquals(PlaybackForeground.reference(), observed!!.foreground); dark = false }
        compose.runOnIdle { assertFalse(observed!!.bright); assertFalse(observed!!.foreground!!.deepInk) }
    }

    @Test fun `active lyric is heavy and upcoming is semibold with shared ink and seek intact`() {
        val lines = LrcParser.parse("[00:00.00]Already sung\n[00:01.00]Active line\n[00:02.00]Upcoming line")
        var sought = -1L
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            CompositionLocalProvider(LocalPlaybackForeground provides colors.foreground, LocalArtworkColors provides colors) {
                Box(Modifier.size(400.dp, 700.dp).background(LightPlaybackStyle.frost)) {
                    SyncedLyricsList(1, lines, 1, false, true, 30.sp, 18.dp, colors.ink,
                        { sought = it }, centerActive = true)
                }
            }
        } }
        compose.onNodeWithTag("lyrics_line_1").assertIsSelected()
        assertNull(textStyle("lyrics_line_1").shadow)
        assertNull(textStyle("lyrics_line_2").shadow)
        assertEquals(FontWeight.Bold, textStyle("lyrics_line_1").fontWeight)
        assertEquals(FontWeight.Bold, textStyle("lyrics_line_2").fontWeight)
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
        assertEquals(colors.ink.copy(alpha=.52f), textStyle("now_playing_seek_slider_elapsed").color)
        val remaining = textStyle("now_playing_seek_slider_remaining").color
        assertEquals(colors.foreground!!.remaining, remaining)
        assertEquals(.52f,remaining.alpha,.003f)
    }

    @Test fun `light lyrics and ordinary player share foreground and restore dark mode on appearance change`() {
        var mode by mutableStateOf(true)
        var dark by mutableStateOf(false)
        val track = com.neoplayer.app.data.local.TrackEntity(1, title = "Song", artist = "Artist", album = "Album",
            contentUri = "content://media/1", dominantColorArgb = swatches.primaryArgb,
            secondaryColorArgb = swatches.secondaryArgb)
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = true)) {
            com.neoplayer.app.ui.screens.NowPlayingScreen(
                playbackState = com.neoplayer.app.playback.PlaybackUiState(currentTrack = track, positionMs = 1500,
                    durationMs = 10000), showRemainingTime = true, artworkMode = ArtworkMode.ALBUM_COVER,
                onToggleArtworkMode = {}, onDismiss = {}, onTogglePlayPause = {}, onPrevious = {}, onNext = {},
                onSeekTo = {}, onToggleShuffle = {}, onCycleRepeat = {}, onToggleLike = {}, onVolumeChange = {},
                onOpenLyrics = {}, onOpenEqualizer = {}, onOpenQueue = {}, onOpenTrackOptions = {},
                onOpenEditMetadata = {}, onOpenAudioOutput = {}, lyricsMode = mode,
                lyrics = com.neoplayer.app.data.local.LyricsEntity(1, syncedLrc = "[00:01.00]Active line"))
        } }
        compose.onNodeWithTag("now_playing_artwork_shade").assertExists()
        val active = textStyle("lyrics_line_0").color
        assertEquals(Color.White,active)
        assertEquals(active.copy(alpha=.72f), textStyle("now_playing_seek_slider_elapsed").color)
        compose.runOnIdle { mode = false }
        compose.onNodeWithTag("now_playing_artwork_shade").assertExists()
        assertEquals(active.copy(alpha=.72f), textStyle("now_playing_seek_slider_elapsed").color)
        val tags = listOf("now_playing_artwork", "now_playing_track_header", "now_playing_controls", "now_playing_seek_slider")
        val lightBounds = tags.associateWith { compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        compose.runOnIdle { dark = true }
        for (tag in tags) {
            val before=lightBounds.getValue(tag)
            val after=compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            // The requested 22sp/16sp Light typography replaces 23sp/14sp Dark typography;
            // allow baseline rounding, not a stage jump or changed horizontal geometry.
            assertEquals(before.left,after.left,.01f);assertEquals(before.right,after.right,.01f)
            assertTrue("Top moved for $tag: $before -> $after",kotlin.math.abs(before.top-after.top)<=2f)
            assertTrue("Bottom moved for $tag: $before -> $after",kotlin.math.abs(before.bottom-after.bottom)<=2f)
        }
        compose.onNodeWithTag("light_playback_artwork_shade").assertDoesNotExist()
        compose.onNodeWithTag("now_playing_artwork_shade").assertExists()
    }

    @Test fun `light artwork keeps source edges and has a continuous brighter control zone`() {
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("cover"), colors) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.Red, size = androidx.compose.ui.geometry.Size(size.width / 2f, size.height))
                    drawRect(Color.Blue, topLeft = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width / 2f, size.height))
                }
            }
        }
        val bounds = compose.onNodeWithTag("cover").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            fun pixel(x: Int, y: Int) = Color(bitmap.getPixel(bounds.left.toInt() + x, bounds.top.toInt() + y))
            val left = pixel(99, 160); val right = pixel(100, 160)
            assertTrue(left.red - left.blue > 0.06f)
            assertTrue(right.blue - right.red > 0.06f)
            assertTrue(pixel(100, 398).green > pixel(100, 160).green)
            for (y in 1 until 400) assertTrue(kotlin.math.abs(pixel(100, y).green - pixel(100, y - 1).green) < 0.02f)
            bitmap.recycle()
        }
    }

    @Test fun `actual light gradient protects ink over a black cover`() {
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
                assertTrue(background.red > 0.69f && background.green > 0.69f && background.blue > 0.69f)
                assertTrue(LightPlaybackStyle.contrast(colors.ink, background) >= 7)
            }
            bitmap.recycle()
        }
    }
}
