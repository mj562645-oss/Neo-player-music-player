package com.neoplayer.app.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class BrowseBackgroundRenderTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var root: View
    private val sentinel = Color(0xFF283D59)

    @Composable private fun Host(content: @Composable () -> Unit) {
        val view = LocalView.current
        SideEffect { root = view }
        NeoPlayerTheme(NeoThemeConfig(reducedMotion = true)) {
            Box(Modifier.size(400.dp, 700.dp).background(sentinel).testTag("root")) { content() }
        }
    }

    private fun capture(): PixelMap {
        val bounds = compose.onNodeWithTag("root").fetchSemanticsNode().boundsInRoot
        var result: PixelMap? = null
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            val crop = Bitmap.createBitmap(bitmap, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
            result = crop.asImageBitmap().toPixelMap()
            if (crop !== bitmap) crop.recycle()
            bitmap.recycle()
        }
        return result!!
    }

    private fun assertColor(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, 0.02f)
        assertEquals(expected.green, actual.green, 0.02f)
        assertEquals(expected.blue, actual.blue, 0.02f)
    }

    @Test fun `hero fades its own pixels away so the shared background survives`() {
        compose.setContent { Host {
            Box(Modifier.fillMaxSize().browseHeroFade().background(Color.Red))
        } }
        val pixels = capture()
        assertColor(Color.Red, pixels[200, 40])
        assertColor(sentinel, pixels[200, 699])
    }

    @Test fun `collection retains shell ink and reveals shell backdrop below its hero`() {
        compose.setContent { Host {
            AdaptiveCollectionContent("Album", "Artist", null, false, null, emptyList(), null,
                onBack = {}, onPlay = {}, onShuffle = {}, onFollow = null, onRefresh = null,
                onAdd = {}, onRelease = {}, onRename = null, onDelete = null, onCover = null,
                onSearch = null,
                row = { _, _ -> })
        } }
        // Empty lower content must not become an independently artwork-coloured canvas.
        assertColor(sentinel, capture()[5, 690])
        compose.onNodeWithTag("collection_play").assertExists()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithText("Album", useUnmergedTree = true).performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
        ) { it(layouts) }
        assertEquals(Color.White, layouts.single().layoutInput.style.color)
    }

    @Test fun `library overview reveals the same shell backdrop at its lower edge`() {
        compose.setContent { Host {
            LibraryOverviewScreen(emptyList(), emptySet(), false, {}, {}, {}, {}, {}, {})
        } }
        assertColor(sentinel, capture()[5, 690])
    }

    @Test fun `browse canvas ignores playback local artwork colors`() {
        var playbackLocal by mutableStateOf(false)
        val colors = ArtworkColors.playback(ChameleonSwatches(-1, -1, -1, -1), false)
        compose.setContent { Host {
            CompositionLocalProvider(LocalArtworkColors provides if (playbackLocal) colors else null) {
                BrowseBackground(Modifier.fillMaxSize())
            }
        } }
        val before = capture()
        compose.runOnIdle { playbackLocal = true }
        compose.mainClock.advanceTimeBy(1000)
        val after = capture()
        for (x in listOf(10, 200, 390)) for (y in listOf(10, 350, 690)) {
            assertColor(before[x, y], after[x, y])
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `browse modal keeps Home artwork seed and shell foreground`() {
        var seed: String? = null
        var ink = Color.Unspecified
        compose.setContent { Host {
            CompositionLocalProvider(LocalBrowseArtwork provides "home-seed") {
                BrowseBottomSheet({}, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    val observedSeed = LocalBrowseArtwork.current
                    val observedInk = LocalContentColor.current
                    SideEffect { seed = observedSeed; ink = observedInk }
                    Text("Browse modal", Modifier.height(160.dp))
                }
            }
        } }
        compose.onNodeWithText("Browse modal").assertIsDisplayed()
        compose.runOnIdle { assertEquals("home-seed", seed); assertEquals(Color.White, ink) }
    }
}
