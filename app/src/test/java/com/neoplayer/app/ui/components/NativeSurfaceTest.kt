package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.material3.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.TagEditRequest
import com.neoplayer.app.ui.screens.TrackMetadataSheet
import com.neoplayer.app.ui.stats.replayLabel
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class,qualifiers="w411dp-h891dp-mdpi")
class NativeSurfaceTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `appearance selector updates the whole root without restart`() {
        val modeState = androidx.compose.runtime.mutableStateOf(com.neoplayer.app.ui.theme.ThemeMode.SYSTEM)
        var background=androidx.compose.ui.graphics.Color.Unspecified
        compose.setContent {
            NeoPlayerTheme(NeoThemeConfig(darkTheme=com.neoplayer.app.ui.theme.resolveDarkTheme(modeState.value,false), reducedMotion=true)) {
                background=com.neoplayer.app.ui.theme.LocalNeoColors.current.background
                ThemeModeSetting(modeState.value, { modeState.value=it })
            }
        }
        compose.onNodeWithTag("theme_mode_light").performClick()
        compose.runOnIdle { assertEquals(androidx.compose.ui.graphics.Color(0xFFF2F2F7),background) }
        compose.onNodeWithTag("theme_mode_dark").performClick()
        compose.runOnIdle { assertEquals(androidx.compose.ui.graphics.Color(0xFF0E0E12),background) }
        compose.onNodeWithTag("theme_mode_system").performClick()
        compose.runOnIdle { assertEquals(androidx.compose.ui.graphics.Color(0xFFF2F2F7),background) }
    }
    @Test fun `native alert cancellation cannot dispatch confirmation`() {
        var removed=false;var cancelled=false
        compose.setContent { MaterialTheme {
            NativeAlertDialog({cancelled=true},{TextButton({removed=true}) {Text("Delete")}},
                dismissButton={TextButton({cancelled=true}) {Text("Cancel")}},title={Text("Delete file?")},text={Text("Cannot be undone")})
        } }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle {assertTrue(cancelled);assertFalse(removed)}
    }
    @Test fun `native alert confirms exactly once only after explicit tap`() {
        var calls=0
        compose.setContent { MaterialTheme { NativeAlertDialog({}, {TextButton({calls++}) {Text("Confirm")}},title={Text("Review")}) } }
        compose.runOnIdle {assertEquals(0,calls)}
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle {assertEquals(1,calls)}
    }
    @Test fun `display sorting keeps articles and puts numeric symbol names last`() {
        val raw=listOf("21 Savage","The Box","a_lot","!Bang","Beta - SongsLover.com")
        assertEquals(listOf("a_lot","Beta - SongsLover.com","The Box","!Bang","21 Savage"),raw.sortedWith(displayNameComparator()))
        assertEquals("T",displayLetter("The Box"));assertEquals("#",displayLetter("21 Savage"))
    }
    @Test fun `display cleanup does not remove meaningful live or remix labels`() {
        assertEquals("Song (Live)",replayLabel("Song_(Live) - SongsLover.com (256k) [Official Video]"))
        assertEquals("Song (Remix)",replayLabel("Song (Remix) (Lyrics)"))
    }
    @Test fun `tag studio saves actual editable values through unchanged save owner`() {
        var saved: TagEditRequest?=null
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            TrackMetadataSheet(TrackEntity(1,title="Original",artist="Artist",album="Album",contentUri="content://media/1"),
                false,null,false,initialTabIndex=1,onDismiss={},onSave={saved=it},onRequestEnrich={},onApplyEnrichDiff={},onDismissDiff={},onUndo={})
        } }
        compose.onNodeWithText("Original").performTextReplacement("Edited")
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle {assertEquals("Edited",saved?.title);assertEquals(1L,saved?.trackId);assertEquals(true,saved?.renameFile)}
    }
    @Test fun `output popover device and footer dispatch system settings only on tap`() {
        var settings=0
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            AudioOutputPopover(listOf("Phone Speaker","Bluetooth · TWS"),{}, {settings++})
        } }
        compose.onNodeWithText("Audio Output Devices").assertDoesNotExist()
        compose.runOnIdle {assertEquals(0,settings)}
        compose.onNodeWithText("Bluetooth · TWS").performClick()
        compose.runOnIdle {assertEquals(1,settings)}
        compose.onNodeWithText("Bluetooth Settings…").performClick()
        compose.runOnIdle {assertEquals(2,settings)}
    }
    @Test fun `scrubber segment switches modes without dismissing its parent`() {
        val mode=androidx.compose.runtime.mutableStateOf(com.neoplayer.app.ui.theme.ScrubberStyle.CLASSIC)
        compose.setContent { NeoPlayerTheme(NeoThemeConfig(reducedMotion=true)) {
            ScrubberSegment(mode.value) {mode.value=it}
        } }
        compose.onNodeWithText("Waveform").performClick()
        compose.runOnIdle {assertEquals(com.neoplayer.app.ui.theme.ScrubberStyle.WAVEFORM,mode.value)}
        compose.onNodeWithTag("scrubber_style_waveform").assertIsSelected()
        compose.onNodeWithText("Capsule").performClick()
        compose.runOnIdle {assertEquals(com.neoplayer.app.ui.theme.ScrubberStyle.CLASSIC,mode.value)}
    }
}
