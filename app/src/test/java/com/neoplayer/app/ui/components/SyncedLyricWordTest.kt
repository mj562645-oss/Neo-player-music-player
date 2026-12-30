package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.LyricLine
import com.neoplayer.app.data.media.LyricWord
import com.neoplayer.app.data.media.LrcParser
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SyncedLyricWordTest {
    @get:Rule val compose = createComposeRule()
    private fun layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("word").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }
    @Test fun `only active word has white tiered glow and a gradient brush`() {
        var position by mutableLongStateOf(1500)
        compose.setContent { MaterialTheme {
            SyncedLyricWord(LyricWord("Hello", 1000, 2000), { position }, true, TextStyle(fontSize = 30.sp),
                Color.White, Color.Gray, false, Modifier.testTag("word"))
        } }
        val active = layout().layoutInput.style
        assertNotNull(active.brush); assertEquals(18f, active.shadow!!.blurRadius, 0f)
        assertEquals(Color.White.copy(alpha = 0.55f), active.shadow!!.color)
        compose.runOnIdle { position = 2500 }
        assertNull(layout().layoutInput.style.shadow)
        compose.runOnIdle { position = 500 }
        assertNull(layout().layoutInput.style.shadow)
    }
    @Test fun `reduced effects keeps wiping but disables word glow`() {
        compose.setContent { MaterialTheme {
            SyncedLyricWord(LyricWord("Hello", 1000, 2000), { 1500 }, true, TextStyle(fontSize = 30.sp),
                Color.Black, Color.Gray, true, Modifier.testTag("word"), lightTheme = true)
        } }
        assertNotNull(layout().layoutInput.style.brush)
        assertNull(layout().layoutInput.style.shadow)
        compose.onNodeWithText("Hello").assertIsDisplayed()
    }
    @Test fun `duet words align to the right of the full width row`() {
        val line = LyricLine(1000, 3000, listOf(LyricWord("Reply", 1000, 3000)), true)
        compose.setContent { MaterialTheme {
            Box(Modifier.width(320.dp)) {
                SyncedLyricWords(line, { 1500 }, true, TextStyle(fontSize = 24.sp), Color.White,
                    Color.Gray, true, false, Modifier.testTag("duet"))
            }
        } }
        val row = compose.onNodeWithTag("duet").getUnclippedBoundsInRoot()
        val word = compose.onNodeWithText("Reply", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(row.right.value, word.right.value, 1f)
        assertTrue(word.left > row.left)
    }
    @Test fun `flow row wraps whole words instead of overflowing`() {
        val line = LyricLine(0, 3000, listOf(LyricWord("Hello ", 0, 1000), LyricWord("world", 1000, 3000)))
        compose.setContent { MaterialTheme {
            Box(Modifier.width(90.dp)) {
                SyncedLyricWords(line, { 1500 }, true, TextStyle(fontSize = 26.sp), Color.White,
                    Color.Gray, true, false)
            }
        } }
        val first = compose.onNodeWithText("Hello ", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val second = compose.onNodeWithText("world", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Whole-word wrap: first=$first second=$second", second.top > first.top)
    }
    @Test fun `ordinary lrc does not start the high frequency reader`() {
        var reads = 0
        val lines = LrcParser.parse("[00:01.00]Standard line")
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalLyricPlaybackReader provides { _ -> reads++; null }) {
                SyncedLyricsList(1, lines, 0, false, true, 24.sp, 12.dp, Color.White, {}, positionMs = 1500)
            }
        } }
        compose.onNodeWithTag("lyrics_line_0").assertIsSelected()
        compose.runOnIdle { assertEquals(0, reads) }
    }
}
