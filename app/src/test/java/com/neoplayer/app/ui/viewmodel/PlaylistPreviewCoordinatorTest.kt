package com.neoplayer.app.ui.viewmodel

import com.neoplayer.app.data.media.NeoGeneratedMix
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistPreviewCoordinatorTest {
    private fun mix(name: String)=NeoGeneratedMix(name,name,"OFFLINE","Offline","Local",emptyList())
    @Test fun `latest request wins and canceled request cannot replace newer result`() = runTest {
        val c=PlaylistPreviewCoordinator(this) { prompt -> delay(if(prompt=="old") 1000 else 10);mix(prompt) }
        c.preview("old");runCurrent();assertTrue(c.state.value.loading)
        c.preview("new");advanceUntilIdle()
        assertEquals("new",c.state.value.mix!!.title);assertFalse(c.state.value.loading)
    }
    @Test fun `editing or dismissal cancels pending preview and never saves`() = runTest {
        var finished=false
        val c=PlaylistPreviewCoordinator(this) { delay(1000);finished=true;mix(it) }
        c.preview("pending");runCurrent();c.clear();advanceUntilIdle()
        assertFalse(finished);assertEquals(PlaylistPreviewState(),c.state.value)
    }
    @Test fun `failure is distinct from legitimate zero matches and retry recovers`() = runTest {
        var fail=true
        val c=PlaylistPreviewCoordinator(this) { if(fail) error("fixture");mix(it) }
        c.preview("first");advanceUntilIdle();assertNotNull(c.state.value.error);assertNull(c.state.value.mix)
        fail=false;c.preview("retry");advanceUntilIdle()
        assertNull(c.state.value.error);assertTrue(c.state.value.mix!!.tracks.isEmpty())
    }
    @Test fun `timeout is visible and does not leave loading spinner forever`() = runTest {
        val c=PlaylistPreviewCoordinator(this) { delay(30000);mix(it) }
        c.preview("slow");advanceUntilIdle()
        assertFalse(c.state.value.loading);assertNull(c.state.value.mix);assertTrue(c.state.value.error!!.contains("timed out"))
    }
    @Test fun `parent timeout cancels preview without publishing a fabricated own-timeout error`() = runTest {
        lateinit var c: PlaylistPreviewCoordinator
        try {
            withTimeout(100) {
                c=PlaylistPreviewCoordinator(this) { delay(1000);mix(it) }
                c.preview("pending")
                awaitCancellation()
            }
        } catch(_: TimeoutCancellationException) { }
        assertNull(c.state.value.error);assertNull(c.state.value.mix)
    }

}
