package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.LyricsEntity
import org.junit.Assert.*
import org.junit.Test

class LyricShareLogicTest {
    @Test fun `selection grows consecutively but rejects a fifth adjacent line`() {
        var selection=0..0
        for(index in 1..3) selection=selectLyricRange(selection,index,8)
        assertEquals(0..3,selection)
        assertEquals(0..3,selectLyricRange(selection,4,8))
    }
    @Test fun `selection can restart elsewhere without filling unrelated gaps`() {
        assertEquals(7..7,selectLyricRange(0..2,7,10))
        assertEquals(1..1,selectLyricRange(0..2,1,10))
        assertEquals(3..5,selectLyricRange(4..5,3,10))
    }
    @Test fun `stale lyrics cannot supply another track words or timestamps`() {
        assertTrue(lyricShareLines(2,LyricsEntity(1,syncedLrc="[00:01.00]Wrong song")).isEmpty())
        val lines=lyricShareLines(1,LyricsEntity(1,syncedLrc="[00:03.00]Right song"))
        assertEquals("Right song",lines.single().text);assertEquals(3000L,lines.single().timestampMs)
    }
    @Test fun `plain lyrics have no invented timestamps`() {
        val lines=lyricShareLines(1,LyricsEntity(1,plainLyrics="First\n\nSecond"))
        assertEquals(listOf("First","Second"),lines.map { it.text });assertTrue(lines.all { it.timestampMs==null })
        assertEquals(IntRange.EMPTY,selectLyricRange(IntRange.EMPTY,-1,0))
    }
    @Test fun `essential actions cannot expose unavailable or single item tools to bulk selection`() {
        val keys=listOf("play","queue","playback","artist","album","edit","fix","lyrics_share","share","remove","delete","next","favourite","playlist")
        val actions=keys.map { SongSheetAction(it,it){} }
        assertTrue(essentialSongActions(actions,0).isEmpty())
        assertEquals(setOf("play","queue","playback","share","remove"),essentialSongActions(actions,2).map { it.key }.toSet())
        assertTrue("lyrics_share" in essentialSongActions(actions,1).map { it.key })
    }
}
