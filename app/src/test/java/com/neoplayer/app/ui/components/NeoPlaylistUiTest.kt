package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.ui.screens.CreatePlaylistDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class NeoPlaylistUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun `offline preview passes prompt without creating playlist`() {
        var requested="";var created=false
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->created=true}, onPreview={requested=it}) } }
        compose.onNodeWithTag("neo_playlist_prompt").performTextInput("happy favourites")
        compose.onNodeWithTag("neo_playlist_preview").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("happy favourites",requested);assertFalse(created) }
        compose.onNodeWithTag("neo_playlist_save_preview").assertDoesNotExist()
    }
    @Test fun `empty preview explains no matches and has no save action`() {
        val mix=NeoGeneratedMix("preview","Your Offline Playlist","OFFLINE","No cloud model","Local",emptyList())
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->}, preview=mix) } }
        compose.onNodeWithTag("neo_playlist_preview").performScrollTo().performClick()
        compose.onNodeWithTag("neo_preview_count").performScrollTo().assertTextContains("0 matches",substring=true)
        compose.onNodeWithTag("neo_preview_count").assertTextContains("Offline rules",substring=true)
        compose.onNodeWithTag("neo_playlist_save_preview").assertDoesNotExist()
    }
    @Test fun `generated playlist requires explicit save and passes exact preview tracks`() {
        val song=TrackEntity(id=1,title="Song",artist="Artist",album="Album",contentUri="content://fixture/1")
        val mix=NeoGeneratedMix("preview","Your Offline Playlist","OFFLINE","No cloud model","Local",listOf(song),mapOf(1L to listOf("You marked this favourite")))
        var saved: NeoGeneratedMix?=null
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->}, preview=mix,onSavePreview={saved=it}) } }
        compose.onNodeWithTag("neo_playlist_preview").performScrollTo().performClick()
        compose.runOnIdle { assertNull(saved) }
        compose.onNodeWithTag("neo_playlist_save_preview").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(1L),saved!!.tracks.map { it.id }) }
    }
    @Test fun `preview identifies whether results came from Neo-int or offline rules`() {
        val song=TrackEntity(id=1,title="Song",artist="Artist",album="Album",contentUri="content://fixture/1")
        val connected=NeoGeneratedMix("remote","Connected Mix","NEO-INT","Connected","Prompt",listOf(song))
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->},preview=connected) } }
        compose.onNodeWithTag("neo_playlist_preview").performScrollTo().performClick()
        compose.onNodeWithTag("neo_preview_count").performScrollTo().assertTextContains("Connected Neo-int",substring=true)
    }
    @Config(qualifiers="w320dp-h480dp")
    @Test fun `loading disables duplicate preview and never exposes save`() {
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->},previewLoading=true) } }
        compose.onNodeWithTag("neo_preview_loading").assertExists()
        compose.onNodeWithTag("neo_playlist_preview").assertIsNotEnabled()
        compose.onNodeWithTag("neo_playlist_save_preview").assertDoesNotExist()
    }
    @Test fun `error is shown separately from zero matches and editing invalidates old request`() {
        var edits=0
        compose.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->},previewError="Fixture unavailable",onPromptChanged={edits++}) } }
        compose.onNodeWithTag("neo_preview_error").assertTextEquals("Fixture unavailable")
        compose.onNodeWithTag("neo_playlist_prompt").performTextInput("focus")
        compose.runOnIdle { assertTrue(edits>0) }
        compose.onNodeWithTag("neo_playlist_save_preview").assertDoesNotExist()
    }
    @Config(qualifiers="w840dp-h1000dp")
    @Test fun `tablet dark large font builder remains scrollable with explicit save`() {
        val song=TrackEntity(id=1,title="Song",artist="Artist",album="Album",contentUri="content://fixture/1")
        val mix=NeoGeneratedMix("p","Preview","OFFLINE","Offline","Local",listOf(song))
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f,1.5f)) {
                MaterialTheme(colorScheme=androidx.compose.material3.darkColorScheme()) { CreatePlaylistDialog({}, {_,_,_->},preview=mix) }
            }
        }
        compose.onNodeWithTag("neo_playlist_preview").performScrollTo().performClick()
        compose.onNodeWithTag("neo_playlist_save_preview").performScrollTo().assertIsDisplayed()
    }

    @Test fun `draft prompt restores without automatically regenerating or saving`() {
        var requests=0
        val restoration=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restoration.setContent { MaterialTheme { CreatePlaylistDialog({}, {_,_,_->},onPreview={requests++}) } }
        compose.onNodeWithTag("neo_playlist_prompt").performTextInput("genre:Jazz;")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("neo_playlist_prompt").assertTextContains("genre:Jazz;")
        compose.runOnIdle { assertEquals(0,requests) }
    }

}
