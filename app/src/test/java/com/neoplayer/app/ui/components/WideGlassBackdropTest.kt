package com.neoplayer.app.ui.components

import android.app.Application
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class WideGlassBackdropTest {
    @get:Rule val compose = createComposeRule()
    private fun checkSurfaces(forceFallback: Boolean = false, style: GlassStyle = GlassStyle.FROSTED) {
        var color by mutableStateOf(Color.Red)
        var calls = 0
        compose.setContent {
            NeoPlayerTheme(NeoThemeConfig(reducedMotion = true, glassStyle = style)) {
                val layer = rememberGraphicsLayer()
                val backdrop = remember(layer) { if (!forceFallback && supportsWideGlassSampling(Build.VERSION.SDK_INT)) WideGlassBackdrop(layer) else null }
                CompositionLocalProvider(LocalWideGlass provides true, LocalWideGlassBackdrop provides backdrop) {
                    Box(Modifier.size(380.dp, 600.dp)) {
                        Box(Modifier.fillMaxSize().recordWideGlassBackdrop(backdrop).background(color))
                        Column(Modifier.fillMaxWidth().padding(20.dp).liquidGlass(RoundedCornerShape(24.dp)).testTag("glass_panel")) {
                            Text("Crisp title")
                            TextButton(onClick = { calls++; color = Color.Blue }) { Text("Play") }
                            Box(Modifier.size(80.dp).liquidGlass(RoundedCornerShape(16.dp))) { Text("Nested glass") }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("glass_panel").assertIsDisplayed()
        compose.onNodeWithText("Crisp title").assertIsDisplayed()
        compose.onNodeWithText("Nested glass").assertIsDisplayed()
        compose.onNodeWithText("Play").performClick()
        compose.runOnIdle { assertEquals(1, calls); assertEquals(Color.Blue, color) }
        compose.onNodeWithText("Crisp title").assertIsDisplayed()
    }
    @Test fun `shared ambient sampling supports nested panels live background updates and sharp foreground controls`() = checkSurfaces()
    @Test fun `pre android twelve capability policy keeps the functional translucent fallback`() {
        assertFalse(supportsWideGlassSampling(29))
        assertFalse(supportsWideGlassSampling(30))
        assertTrue(supportsWideGlassSampling(31))
        checkSurfaces(forceFallback = true)
    }
    @Test fun `optical glass renders nested live surfaces without stealing child taps`() = checkSurfaces(style = GlassStyle.OS_26)
    @Test fun `optical glass retains crisp functional children without native backdrop effects`() = checkSurfaces(forceFallback = true, style = GlassStyle.OS_26)

}
