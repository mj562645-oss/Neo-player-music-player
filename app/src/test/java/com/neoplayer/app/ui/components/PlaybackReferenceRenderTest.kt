package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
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
    private val colors = ArtworkColors.playback(ChameleonSwatches(-1, -1, -1, -1), false)
    @Test fun `white art is shaded once with a continuous near black bottom not a pale veil`() {
        compose.setContent {
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("art"), colors) {
                Box(Modifier.fillMaxSize().background(Color.White))
            }
        }
        val pixels = compose.onNodeWithTag("art").captureToImage().toPixelMap()
        val middle = pixels[100, 160]; val bottom = pixels[100, 398]
        assertTrue("middle=$middle", middle.red in 0.40f..0.46f)
        assertTrue("bottom=$bottom", bottom.red < 0.06f)
        // A bounded difference between adjacent rows rules out an opaque cutoff plate.
        for (y in 1 until pixels.height) assertTrue(kotlin.math.abs(pixels[100, y].red - pixels[100, y - 1].red) < 0.02f)
    }
    @Test fun `distinct cover colors and edges survive the production shade`() {
        compose.setContent {
            ArtworkBackdropLayers(Modifier.size(200.dp, 400.dp).testTag("art"), colors) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.Red, size = Size(size.width / 2f, size.height))
                    drawRect(Color.Blue, topLeft = Offset(size.width / 2f, 0f), size = Size(size.width / 2f, size.height))
                }
            }
        }
        val pixels = compose.onNodeWithTag("art").captureToImage().toPixelMap()
        assertTrue(pixels[99, 160].red > 0.40f); assertTrue(pixels[99, 160].blue < 0.01f)
        assertTrue(pixels[100, 160].blue > 0.40f); assertTrue(pixels[100, 160].red < 0.01f)
    }
    @Test fun `reference glass is translucent over dark artwork even with light library selected`() {
        compose.setContent {
            NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
                CompositionLocalProvider(LocalArtworkColors provides colors) {
                    Box(Modifier.size(100.dp).background(Color(0xFF302438))) {
                        Box(Modifier.size(80.dp).liquidGlass(CircleShape).testTag("glass"))
                    }
                }
            }
        }
        val center = compose.onNodeWithTag("glass").captureToImage().toPixelMap()[40, 40]
        assertTrue("glass=$center", center.red < 0.40f && center.green < 0.40f && center.blue < 0.45f)
        assertTrue(center.blue > center.green) // the underlying purple is still present
    }
}
