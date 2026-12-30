package com.neoplayer.app.ui.replaystory

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class ReplayAdaptiveTest {
    @Test fun `background selects the actual ranked artist album or song`() {
        val data=SampleReplayRepository().read().copy(topArtist=ReplayArtist("A","artist",3),
            topAlbums=listOf(ReplayAlbum("B","A","album",2)),topSongs=listOf(ReplaySong("S","A","song",1)))
        assertEquals("artist",replayArtwork(data,ReplaySlide.ARTIST))
        assertEquals("album",replayArtwork(data,ReplaySlide.ALBUMS))
        assertEquals("song",replayArtwork(data,ReplaySlide.SONGS))
        assertEquals("album",replayArtwork(data,ReplaySlide.TOTAL))
        assertNull(replayArtwork(ReplayData(2026,0,0,0),ReplaySlide.INTRO))
    }
    @Test fun `compact is single pane and expanded has disjoint panes`() {
        assertNull(replayPanes(390f,844f,24f,false,null).supporting)
        val panes=replayPanes(1200f,800f,24f,true,null)
        assertTrue(panes.main.right<panes.supporting!!.left)
        assertEquals(1200f,panes.supporting.right,0f)
    }
    @Test fun `vertical hinge is excluded from both content panes`() {
        val hinge=Rect(490f,0f,510f,900f)
        val panes=replayPanes(1000f,900f,24f,true,hinge)
        assertTrue(panes.main.right<hinge.left)
        assertTrue(panes.supporting!!.left>hinge.right)
    }
    @Test fun `tabletop hinge separates the upper and lower content areas`() {
        val hinge=Rect(0f,390f,1000f,410f)
        val panes=replayPanes(1000f,800f,24f,true,hinge)
        assertTrue(panes.main.bottom<hinge.top)
        assertTrue(panes.supporting!!.top>hinge.bottom)
    }
}
