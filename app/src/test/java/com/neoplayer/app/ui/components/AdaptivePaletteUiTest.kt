package com.neoplayer.app.ui.components

import com.neoplayer.app.ui.theme.*

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
class AdaptivePaletteUiTest {
    @get:Rule val compose = createComposeRule()
    private fun render(content: @Composable () -> Unit) {
        var compositions = 0
        try { compose.setContent { SideEffect { compositions++ }; content() } }
        catch (error: Throwable) {
            throw AssertionError("Composition failed after $compositions compositions; pending=${Recomposer.runningRecomposers.value.map { it.hasPendingWork }}; ${error.message}", error)
        }
    }
    private fun cover(name: String, color: Int): String {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "$name.png")
        val image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
        return file.toURI().toString()
    }
    @Test fun `explicit light renders white browse with charcoal ink`() {
        var background = Color.Unspecified
        var ink = Color.Unspecified
        render { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            val scheme = MaterialTheme.colorScheme
            SideEffect { background = scheme.background; ink = scheme.autoInk }
            Text("Light library")
        } }
        compose.onNodeWithText("Light library").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Color.White, background); assertEquals(NeoLightTokens.ink, ink) }
    }
    @Test fun `artwork palette changes polarity on track change without changing browse theme`() {
        val bright = cover("pastel", 0xFFFFF5DA.toInt())
        val rich = cover("rich", 0xFF6E1438.toInt())
        val decoded = kotlinx.coroutines.runBlocking {
            DominantColorExtractor.extractChameleonFromUri(ApplicationProvider.getApplicationContext<Application>(), bright, bright)
        }
        assertTrue("Decoded pastel cover must be bright: $decoded", decoded.brightArtwork)
        var uri by mutableStateOf(bright)
        var artwork: ArtworkColors? = null
        var ink = Color.Unspecified
        var browse = Color.Unspecified
        render { NeoPlayerTheme(NeoThemeConfig(darkTheme = false, reducedMotion = true)) {
            val browseColor = MaterialTheme.colorScheme.background
            SideEffect { browse = browseColor }
            AdaptiveArtworkTheme(uri, uri) {
                val colors = LocalArtworkColors.current
                val foreground = MaterialTheme.colorScheme.autoInk
                SideEffect { artwork = colors; ink = foreground }
                Text("Adaptive player")
            }
        } }
        try { compose.waitUntil(15_000) { artwork?.bright == true } }
        catch (error: Throwable) { throw AssertionError("Pastel URI did not become bright: palette=$artwork ink=$ink browse=$browse", error) }
        compose.runOnIdle { assertEquals(NeoLightTokens.ink, ink); assertEquals(Color.White, browse); uri = rich }
        try { compose.waitUntil(15_000) { artwork?.bright == false && ink == Color.White } }
        catch (error: Throwable) { throw AssertionError("Rich URI did not switch polarity: palette=$artwork ink=$ink browse=$browse", error) }
        compose.runOnIdle { assertEquals(Color.White, browse) }
    }
    @Test fun `palette changes do not reset composition owned playback interaction state`() {
        var light by mutableStateOf(false)
        var count = -1
        render { NeoPlayerTheme(NeoThemeConfig(darkTheme = !light, reducedMotion = true)) {
            var saved by remember { mutableIntStateOf(4) }
            val currentSaved = saved
            SideEffect { count = currentSaved }
            androidx.compose.material3.TextButton(onClick = { saved++ }) { Text("Advance") }
        } }
        compose.onNodeWithText("Advance").performClick()
        compose.runOnIdle { light = true }
        compose.runOnIdle { assertEquals(5, count) }
    }
}
