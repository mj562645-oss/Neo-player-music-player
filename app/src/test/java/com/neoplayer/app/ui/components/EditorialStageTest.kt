package com.neoplayer.app.ui.components

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.stage.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorialStageTest {
    @get:Rule val compose=createComposeRule()
    private fun poster(hook: EditorialPreviewHook = object : EditorialPreviewHook {
        override fun previewMonth(index: Int) = Unit
        override fun stop() = Unit
    }) {
        val image=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
        compose.setContent { MaterialTheme {
            EditorialReplayPoster("Your Neo Replay","42 min","All-Time",AdaptiveElementBackdrop(image),
                ReplayLinerNotes(firstPlayed="2026-01-15"),listOf(.2f,1f),hook,
                Modifier.width(390.dp).height(844.dp),reduceEffects=true,monthLabels=listOf("2025-12","2026-01"))
        } }
    }
    @Test fun `liner flip shows retained fact and unavailable facts without guessing`() {
        poster()
        compose.onNodeWithText("Flip to liner notes").performClick()
        compose.onNodeWithText("LINER NOTES").assertExists()
        compose.onNodeWithText("FIRST PLAYED\n2026-01-15\n").assertExists()
        compose.onNodeWithText("BPM\nNot available\n").assertExists()
        compose.onNodeWithText("Show poster").performClick()
        compose.onNodeWithText("Your Neo Replay").assertExists()
    }
    @Test fun `chronological month button calls its exact preview index`() {
        var selected=-1
        poster(object : EditorialPreviewHook {
            override fun previewMonth(index: Int) { selected=index }
            override fun stop() = Unit
        })
        compose.onNodeWithText("2026-01").performClick()
        compose.runOnIdle { assertEquals(1,selected) }
    }
    @Test fun `room suggestions cover seven conservative presets`() {
        assertEquals(7,NeoStagePreset.all.distinct().size)
        assertEquals(NeoStagePreset.Underpass,NeoStagePreset.suggest("UK DRILL"))
        assertEquals(NeoStagePreset.Penthouse,NeoStagePreset.suggest("R&B"))
        assertEquals(NeoStagePreset.Bunker,NeoStagePreset.suggest("techno"))
        assertEquals(NeoStagePreset.Garage,NeoStagePreset.suggest("indie rock"))
        assertEquals(NeoStagePreset.Rooftop,NeoStagePreset.suggest("synthwave"))
        assertEquals(NeoStagePreset.Symphony,NeoStagePreset.suggest("cinematic"))
        assertEquals(NeoStagePreset.Lounge,NeoStagePreset.suggest("unknown"))
        assertTrue(NeoStagePreset.all.all { it.bass in 0..1000 && it.reverb.toInt() in 0..6 })
    }
}
