package com.neoplayer.app.ui.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.neoplayer.app.ui.navigation.NeoRoute
import androidx.compose.ui.test.junit4.createComposeRule
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class SongActionsUiTest {
    @get:Rule val compose = createComposeRule()
    private val song=TrackEntity(id=1,title="Song",artist="Artist",album="Album",contentUri="content://fixture/1")
    private fun row(host: SongActionHost, play: () -> Unit = {}) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalSongActions provides host) {
                    TrackListRow(song,onClick=play,onToggleFavourite={},onPlayNext={},onAddToPlaylist={},onEditMetadata={},onEnrich={},onDelete={},collectionTracks=listOf(song,song.copy(id=2)))
                }
            }
        }
    }
    private fun host(selection: SongSelection = SongSelection(),open: (Long,List<Long>,Long?,String)->Unit = {_,_,_,_->},toggle:(Long)->Unit={},
        begin:(Long,List<Long>,Long?,String)->Unit={_,_,_,_->}) =
        SongActionHost(selection,open,toggle,begin,{_,_->},{})

    @Test fun `row long press selects immediately with collection and never plays`() {
        var opened=0L;var ids=emptyList<Long>();var played=false
        row(host(begin={id,source,_,_->opened=id;ids=source}),play={played=true})
        compose.onNodeWithTag("track_row_1").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1L,opened);assertEquals(listOf(1L,2L),ids);assertFalse(played) }
    }
    @Test fun `row overflow opens the same action host`() {
        var opened=false;row(host(open={_,_,_,_->opened=true}))
        compose.onNodeWithContentDescription("Song actions for Song").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }
    @Test fun `selection row taps toggle selection rather than playing`() {
        var toggled=0L;var played=false
        row(host(SongSelection().begin(listOf(1,2),1),toggle={toggled=it}),play={played=true})
        compose.onNodeWithTag("track_row_1").performClick()
        compose.runOnIdle { assertEquals(1L,toggled);assertFalse(played) }
    }
    @Test fun `toolbar all and none update counts and disable empty actions`() {
        var selection by mutableStateOf(SongSelection().begin(listOf(1,2,3),1))
        var queued=false
        compose.setContent {
            MaterialTheme { SongSelectionToolbar(selection,{selection=selection.all()},{selection=selection.none()},{},
                {},{}, {queued=true},{},{},{}) }
        }
        compose.onNodeWithTag("song_select_all").performClick()
        compose.onNodeWithText("3 / 3 selected").assertExists()
        compose.onNodeWithTag("song_deselect_all").performClick()
        compose.onNodeWithText("0 / 3 selected").assertExists()
        compose.onNodeWithText("Add to queue").assertIsNotEnabled()
        compose.runOnIdle { assertFalse(queued) }
    }
    @Test fun `sheet invokes dismiss before an explicit action`() {
        val events=mutableListOf<String>()
        compose.setContent { MaterialTheme { SongActionSheet(song,listOf(SongSheetAction("share","Share audio"){events+="share"}),{events+="dismiss"}) } }
        compose.onNodeWithTag("song_action_share").performClick()
        compose.runOnIdle { assertEquals(listOf("dismiss","share"),events) }
    }
    @Test fun `unavailable sheet never exposes stale destructive actions`() {
        compose.setContent { MaterialTheme { SongActionSheet(null,listOf(SongSheetAction("delete","Delete",true){}),{}) } }
        compose.onNodeWithText("Song is no longer available").assertExists()
        compose.onNodeWithTag("song_action_delete").assertDoesNotExist()
    }
    @Test fun `file operation cancel does not perform remove or delete`() {
        var removed=false;var deleted=false;var dismissed=false
        compose.setContent { MaterialTheme { FileOperationDialog(2,listOf("One","Two"),{removed=true},{deleted=true},null,{dismissed=true}) } }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(dismissed);assertFalse(removed);assertFalse(deleted) }
    }
    @Test fun `selection saver restores a small reference not an actionable partial selection`() {
        val initial=SongSelection().begin(listOf(3,1,2),2,9,"playlist").toggle(3)
        val saved=with(SongSelectionSaver) {
            with(object: androidx.compose.runtime.saveable.SaverScope { override fun canBeSaved(value: Any)=true }) { save(initial) }
        }
        val restored=SongSelectionSaver.restore(saved!!)!!
        assertEquals(initial.checkpointKey,restored.restoreReference)
        assertFalse(restored.active);assertTrue(restored.sourceIds.isEmpty())
    }
    @Test fun `collection long press browses all songs without starting playback`() {
        var browsed=emptyList<Long>();var played=false
        val actions=SongActionHost(SongSelection(),{_,_,_,_->},{},{_,_,_,_->},{_,_->},{},browse={_,ids->browsed=ids})
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalSongActions provides actions) {
            androidx.compose.foundation.layout.Box(Modifier.testTag("mix").collectionActions("Mix",listOf(3,1,3)) { played=true }) {
                androidx.compose.material3.Text("Local mix")
            }
        } } }
        compose.onNodeWithTag("mix").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(listOf(3L,1L),browsed);assertFalse(played) }
    }
    @Test fun `local collection navigation roundtrips only snapshot reference`() {
        compose.setContent {
            val nav=rememberNavController()
            NavHost(nav,startDestination=NeoRoute.HomeRoute) {
                composable<NeoRoute.HomeRoute> {
                    androidx.compose.material3.TextButton(onClick={nav.navigate(NeoRoute.SongCollectionRoute("Mix","fixture-snapshot"))}) {
                        androidx.compose.material3.Text("Browse mix")
                    }
                }
                composable<NeoRoute.SongCollectionRoute> { entry ->
                    val route=entry.toRoute<NeoRoute.SongCollectionRoute>()
                    androidx.compose.material3.Text("${route.title}: ${route.snapshotId}")
                }
            }
        }
        compose.onNodeWithText("Browse mix").performClick()
        compose.onNodeWithText("Mix: fixture-snapshot").assertExists()
    }

    @Test fun `hundred thousand selected IDs never enter saved state bundle`() {
        val selection=SongSelection().begin((1L..100_000).toList(),1).all()
        val saved=with(SongSelectionSaver) {
            with(object: androidx.compose.runtime.saveable.SaverScope { override fun canBeSaved(value: Any)=true }) { save(selection) }
        }!! as List<*>
        assertEquals(1,saved.size);assertEquals(selection.checkpointKey,saved[0])
        val bundle=android.os.Bundle().apply { putString("selection",saved[0] as String) }
        val parcel=android.os.Parcel.obtain()
        try { parcel.writeBundle(bundle);assertTrue(parcel.dataSize()<1024) } finally { parcel.recycle() }
    }

    @Test fun `row source IDs materialize only when opening actions not on composition or play`() {
        var reads=0;var played=0;var opened=emptyList<Long>()
        val actions=SongActionHost(SongSelection(),{_,_,_,_->},{},{_,ids,_,_->opened=ids},{_,_->},{})
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalSongActions provides actions) {
            androidx.compose.material3.Text("Deferred source",modifier=Modifier.testTag("deferred")
                .songActions(1,{ reads++;listOf(3,1,2) }) { played++ })
        } } }
        compose.runOnIdle { assertEquals(0,reads) }
        compose.onNodeWithTag("deferred").performClick()
        compose.runOnIdle { assertEquals(1,played);assertEquals(0,reads) }
        compose.onNodeWithTag("deferred").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1,reads);assertEquals(listOf(3L,1L,2L),opened) }
    }

    private val menuKeys = listOf("play", "next", "queue", "playlist", "radio", "why_neo", "artist_radio", "album_radio",
        "artist", "album", "edit", "fix", "favourite", "share", "select", "select_all", "playlist_remove", "remove", "delete", "playback")

    @Test fun `organized menu keeps every action reachable and dismisses before dispatch`() {
        val events = mutableListOf<String>()
        compose.setContent { MaterialTheme {
            SongActionSheet(song, menuKeys.map { key ->
                SongSheetAction(key, "Action $key", key == "delete") { events += key }
            }, { events += "dismiss" })
        } }
        menuKeys.forEach { key ->
            compose.onNodeWithTag("song_action_list").performScrollToNode(hasTestTag("song_action_$key"))
            compose.onNodeWithTag("song_action_$key").assertIsDisplayed().performClick()
        }
        compose.runOnIdle { assertEquals(menuKeys.flatMap { listOf("dismiss", it) }, events) }
    }

    @Test fun `song summary and close remain visible after scrolling to file actions`() {
        var dismissed = false
        var invoked = false
        compose.setContent { MaterialTheme {
            SongActionSheet(song, menuKeys.map { SongSheetAction(it, "Action $it") { invoked = true } }, { dismissed = true })
        } }
        compose.onNodeWithTag("song_action_list").performScrollToNode(hasTestTag("song_action_delete"))
        compose.onNodeWithTag("song_action_summary").assertIsDisplayed()
        compose.onNodeWithText("Song options").assertIsDisplayed()
        compose.onNodeWithTag("song_action_close").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(dismissed); assertFalse(invoked) }
    }

    @Test fun `large text uses single column and preserves selection count and file explanations`() {
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(density.density, fontScale = 1.8f)) {
                MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                    SongActionSheet(song, listOf(
                        SongSheetAction("select", "Select songs") {},
                        SongSheetAction("select_all", "Select all 1037 songs in this collection") {},
                        SongSheetAction("remove", "Remove from Neo…") {},
                        SongSheetAction("delete", "Delete from device…", true) {}
                    ), {})
                }
            }
        }
        compose.onNodeWithTag("song_action_list").performScrollToNode(hasTestTag("song_action_select_all"))
        compose.onNodeWithText("Select all 1037 songs").assertIsDisplayed()
        compose.onNodeWithText("In this collection").assertExists()
        compose.onNodeWithTag("song_action_list").performScrollToNode(hasTestTag("song_action_remove"))
        compose.onNodeWithText("Keep the audio file on your device").assertIsDisplayed()
        compose.onNodeWithTag("song_action_list").performScrollToNode(hasTestTag("song_action_delete"))
        compose.onNodeWithText("Review before deleting any files").assertIsDisplayed()
    }

    @Test fun `unknown actions remain available and light dark theme changes keep close functional`() {
        var dark by mutableStateOf(false)
        var called = false
        var dismissed = false
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                SongActionSheet(song, listOf(SongSheetAction("future_action", "Future action") { called = true }), { dismissed = true })
            }
        }
        compose.onNodeWithText("More actions").assertExists()
        compose.runOnIdle { dark = true }
        compose.onNodeWithTag("song_action_future_action").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(called); assertTrue(dismissed) }
    }

    @Test fun `pending file operation disables existing destructive confirmation actions`() {
        var deleted=false;var removed=false
        compose.setContent { MaterialTheme { FileOperationDialog(1,listOf("One"),{removed=true},{deleted=true},null,{},enabled=false) } }
        compose.onNodeWithTag("file_operation_delete").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithTag("file_operation_remove").assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertFalse(deleted);assertFalse(removed) }
    }

}
