package com.neoplayer.app.ui.replaystory

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReplayArtworkUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `large text announces final minutes and exposes transparency control`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository()).apply { start() }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {
                ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
            }
        } }
        compose.onNodeWithContentDescription("48213 minutes").assertExists()
        compose.onNodeWithText("Appearance").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close Replay").assertExists()
    }
    @Test @Config(qualifiers="w1000dp-h700dp-land")
    fun `wide window adds a persistent ranked list without a second player`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository())
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(darkTheme=false,reducedMotion=true)) {
            ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
        } }
        compose.onNodeWithText("Your most-played soundtrack").assertExists()
        compose.onNodeWithContentDescription("Close Replay").assertExists()
    }
    @Test fun `local artwork is decoded and really determines the backdrop hue`() {
        val context=androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>()
        val file=java.io.File(context.cacheDir,"replay-artwork-fixture.png")
        val bitmap=android.graphics.Bitmap.createBitmap(16,16,android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(200,70,30))
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
        val result=java.util.concurrent.atomic.AtomicReference<ReplayBackdrop>()
        try {
            compose.setContent {
                val backdrop=rememberReplayBackdrop(file.toURI().toString())
                androidx.compose.runtime.SideEffect { result.set(backdrop) }
                androidx.compose.material3.Text(if(backdrop.bitmap!=null) "Artwork loaded" else "Loading artwork")
            }
            compose.waitUntil(15000) {
                // Coil resumes on Android Main after IO; also drain Robolectric's paused looper,
                // rather than advancing only Compose's virtual frame clock.
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                result.get()?.let { it.bitmap!=null || it.imageError!=null } == true
            }
            compose.runOnIdle {
                val backdrop=result.get()
                org.junit.Assert.assertNull("Artwork decoder: ${backdrop.imageError}",backdrop.imageError)
                org.junit.Assert.assertNotNull(backdrop.blurred)
                val color=backdrop.colors.first()
                org.junit.Assert.assertTrue("Warm local artwork must not use the blue placeholder",color.red>color.blue)
            }
        } finally { file.delete() }
    }

    @Test fun `finale contains compact artist song and album summary with export controls`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository()).apply { repeat(10) { next() } }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
        } }
        compose.onNodeWithContentDescription("48213 minutes").assertExists()
        compose.onNodeWithText("TOP ARTIST").assertExists()
        compose.onNodeWithText("TOP SONG").assertExists()
        compose.onNodeWithText("TOP ALBUM").assertExists()
        compose.onNodeWithContentDescription("Share Replay").assertIsDisplayed()
        compose.onNodeWithText("Save to gallery").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers="w390dp-h1000dp")
    fun `ranked album shelf can scroll to the third album at large font scale`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository()).apply { repeat(4) { next() } }
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {
                ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
            }
        } }
        compose.onNodeWithText("#3 · City Lights 3").performScrollTo().assertIsDisplayed()
    }

}
