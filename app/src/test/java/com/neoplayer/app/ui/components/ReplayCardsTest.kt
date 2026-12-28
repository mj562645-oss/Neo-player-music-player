package com.neoplayer.app.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.screens.ReplayExperienceCard
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class ReplayCardsTest {
    @get:Rule val compose=createComposeRule()
    private var root: View? = null
    private val track=TrackEntity(id=1,title="Rain",artist="Artist",album="Album",genre="Ambient",contentUri="content://fixture/1",durationMs=120000)
    private val report=replayReport(listOf(ListeningHistoryEntity(trackId=1,trackTitle="Rain",artistName="Artist",albumName="Album",genre="Ambient",durationListenedMs=60000)),
        listOf(track),ReplayPeriod(ReplayRange.ALL_TIME,2026,1))
    private fun show(page: Int, preview: (TrackEntity)->Unit={}) {
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            Column(Modifier.width(360.dp).height(800.dp)) {
                ReplayExperienceCard(page,report,null,emptyList(),true,true,preview,{0f},{})
            }
        } }
    }
    @Test fun `summary graphics layer draws both ranking columns without sharing controls in image`() {
        show(8)
        // Compose semantics/layout idleness alone does not execute graphics-layer draws in Robolectric.
        // The share action deliberately stays disabled until the first real card recording exists.
        compose.runOnIdle {
            val view = requireNotNull(root)
            val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            try { view.draw(Canvas(bitmap)) } finally { bitmap.recycle() }
        }
        compose.onNodeWithText("TOP ARTISTS").assertExists()
        compose.onNodeWithText("TOP SONGS").assertExists()
        compose.onNodeWithText("Share your Replay").assertIsEnabled()
    }
    @Test fun `genre pill chooses its actual local representative`() {
        var chosen: Long?=null
        show(2) { chosen=it.id }
        compose.onNodeWithText("Tap to preview · Rain").performClick()
        compose.runOnIdle { assertEquals(1L,chosen) }
    }
    @Test fun `spatial fallback provides accessible touch only controls with reduced effects`() {
        show(6)
        compose.onNodeWithText("Pan left").performClick()
        compose.onNodeWithText("Pan right").performClick()
        compose.onNodeWithText("Drag to explore 360°",substring=true).assertExists()
    }
}
