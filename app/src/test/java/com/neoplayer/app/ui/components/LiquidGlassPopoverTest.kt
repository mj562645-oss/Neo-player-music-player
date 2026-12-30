package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class LiquidGlassPopoverTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `popover dismisses before dispatching a real action`() {
        var dismissed=false;var called=false
        compose.setContent { MaterialTheme { Box {
            LiquidGlassPopover(true,{dismissed=true},listOf(GlassMenuAction("Favorite",NeoActionIcons.Star) {assertTrue(dismissed);called=true}),
                listOf(GlassMenuAction("Delete",NeoActionIcons.Trash,true) {assertTrue(dismissed);called=true}))
        } } }
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertTrue(called) }
    }
    @Test fun `closed popover exposes no actions`() {
        compose.setContent { MaterialTheme { LiquidGlassPopover(false,{},emptyList(),listOf(GlassMenuAction("Delete",NeoActionIcons.Trash,true) { fail() })) } }
        compose.onNodeWithText("Delete").assertDoesNotExist()
    }
    @Test fun `scrim threshold is strict and does not activate for invalid or dark samples`() {
        assertFalse(needsEditorialScrim(.72));assertTrue(needsEditorialScrim(.721));assertFalse(needsEditorialScrim(0.0));assertFalse(needsEditorialScrim(Double.NaN))
    }
}
