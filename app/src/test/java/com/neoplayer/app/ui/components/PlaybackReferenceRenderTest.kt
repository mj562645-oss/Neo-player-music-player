package com.neoplayer.app.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pixel checks on the actual compositor, not just formulas asserting their own constants. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class PlaybackReferenceRenderTest {
    @get:Rule val compose = createComposeRule()
    private val colors = ArtworkColors.playback(ChameleonSwatches(-1, -1, -1, -1), true)
    private lateinit var root: View
    @Composable private fun CaptureRoot(content: @Composable () -> Unit) {
        val view = LocalView.current
        SideEffect { root = view }
        content()
    }
    // PixelCopy-based captureToImage waits for a real Window frame callback unavailable on
    // Robolectric SDK 36. Draw the actual Compose root through native Canvas instead.
    private fun capture(tag: String): androidx.compose.ui.graphics.PixelMap {
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        var pixels: androidx.compose.ui.graphics.PixelMap? = null
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            val crop = Bitmap.createBitmap(bitmap, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
            pixels = crop.asImageBitmap().toPixelMap()
            if (crop !== bitmap) crop.recycle()
            bitmap.recycle()
        }
        return pixels!!
    }
    @Test fun `white art is shaded once with a continuous near black bottom not a pale veil`() {
        compose.setContent { CaptureRoot {
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("art"), colors) {
                Box(Modifier.fillMaxSize().background(Color.White))
            }
        } }
        val pixels = capture("art")
        val middle = pixels[100, 160]; val bottom = pixels[100, 398]
        assertTrue("middle=$middle", middle.red in 0.20f..0.46f)
        assertTrue("bottom=$bottom", bottom.red < 0.06f)
        // A bounded difference between adjacent rows rules out an opaque cutoff plate.
        for (y in 1 until pixels.height) assertTrue(kotlin.math.abs(pixels[100, y].red - pixels[100, y - 1].red) < 0.02f)
    }
    @Test fun `distinct cover colors and edges survive the production shade`() {
        compose.setContent { CaptureRoot {
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("art"), colors) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.Red, size = Size(size.width / 2f, size.height))
                    drawRect(Color.Blue, topLeft = Offset(size.width / 2f, 0f), size = Size(size.width / 2f, size.height))
                }
            }
        } }
        val pixels = capture("art")
        // The new upper-art dissolve adds sampled ambient mesh; source edges must still
        // be distinguishable, rather than retaining the obsolete full-window source RGB.
        assertTrue(pixels[99, 160].red - pixels[99, 160].blue > 0.12f)
        assertTrue(pixels[100, 160].blue - pixels[100, 160].red > 0.12f)
        assertTrue(pixels[99, 300].red < .15f)
        assertTrue(pixels[100, 300].blue < .15f)
    }
    @Test fun `reference glass is translucent over dark artwork even with light library selected`() {
        compose.setContent { CaptureRoot {
            NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
                CompositionLocalProvider(LocalArtworkColors provides colors) {
                    Box(Modifier.size(100.dp).background(Color(0xFF302438))) {
                        Box(Modifier.size(80.dp).liquidGlass(CircleShape).testTag("glass"))
                    }
                }
            }
        } }
        val center = capture("glass")[40, 40]
        assertTrue("glass=$center", center.red < 0.40f && center.green < 0.40f && center.blue < 0.45f)
        assertTrue(center.blue > center.green) // the underlying purple is still present
    }
    @Test fun `waveform pixels stay static while playing and paused but still show progress changes`() {
        var playing by mutableStateOf(true)
        var position by mutableStateOf(25_000L)
        var seeks = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { CaptureRoot {
            NeoPlayerTheme(NeoThemeConfig(reducedMotion = false)) {
                Box(Modifier.width(320.dp)) { WaveformScrubber("static", position, 100_000, playing, { seeks++ }) }
            }
        } }
        compose.mainClock.advanceTimeBy(500)
        val first = capture("now_playing_seek_slider")
        compose.mainClock.advanceTimeBy(300)
        val second = capture("now_playing_seek_slider")
        fun differs(a: androidx.compose.ui.graphics.PixelMap, b: androidx.compose.ui.graphics.PixelMap): Boolean =
            (0 until a.width).any { x -> (0 until a.height).any { y -> a[x, y] != b[x, y] } }
        assertFalse("playing must not animate bars", differs(first, second))
        compose.runOnIdle { playing = false }
        compose.mainClock.advanceTimeBy(600)
        val paused = capture("now_playing_seek_slider")
        compose.mainClock.advanceTimeBy(300)
        assertFalse("paused bars must stay static", differs(paused, capture("now_playing_seek_slider")))
        assertFalse("play-pause must not change geometry", differs(first, paused))
        compose.runOnIdle { position = 75_000L }
        compose.mainClock.advanceTimeBy(100)
        assertTrue("progress colour must still advance", differs(paused, capture("now_playing_seek_slider")))
        compose.runOnIdle { assertEquals(0, seeks) }
    }

    @Test fun `lyric dock preserves the underlying artwork colors without a dark replacement`() {
        compose.setContent { CaptureRoot {
            Box(Modifier.size(200.dp, 400.dp).background(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Red, Color.Blue))).testTag("scrim_pixels")) {
                LyricsControlScrim(Modifier.fillMaxSize())
            }
        } }
        val pixels = capture("scrim_pixels")
        assertTrue(pixels[100, 0].red > .98f)
        assertTrue(pixels[100, 80].red in .77f.. .83f)
        assertTrue(pixels[100, 300].blue in .72f.. .78f)
        assertTrue(pixels[100, 300].red in .22f.. .28f)
    }
    @Test fun `transparent lyric dock never leaves an edge fade or dark plate`() {
        compose.setContent { CaptureRoot {
            Box(Modifier.size(200.dp, 400.dp).background(Color.White).testTag("scrim_pixels")) {
                LyricsControlScrim(Modifier.fillMaxSize())
            }
        } }
        val pixels = capture("scrim_pixels")
        assertTrue(pixels[100, 180].red > 0.99f)
        assertTrue(pixels[100, 398].red > .99f)
    }

}
