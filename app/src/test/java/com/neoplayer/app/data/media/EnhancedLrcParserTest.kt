package com.neoplayer.app.data.media

import org.junit.Assert.*
import org.junit.Test

class EnhancedLrcParserTest {
    @Test fun `enhanced words use following onset and next line as ends`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:01.20>Hello <00:01.75>world\n[00:03.00]Next").first()
        assertEquals(listOf(LyricWord("Hello ", 1200, 1750), LyricWord("world", 1750, 3000)), line.words)
        assertEquals(1000L, line.startTimeMs); assertEquals(3000L, line.endTimeMs)
    }
    @Test fun `trailing enhanced tag bounds the final word`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:01.00>Final<00:02.50>").single()
        assertEquals(LyricWord("Final", 1000, 2500), line.words.single())
        assertEquals(2500L, line.endTimeMs)
    }
    @Test fun `track duration bounds final word when known`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:01.00>Final", 4000).single()
        assertEquals(4000L, line.words.single().endTimeMs)
    }
    @Test fun `unknown final endpoint falls back without invented timings`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:01.00>Final").single()
        assertTrue(line.words.isEmpty()); assertEquals("Final", line.text)
    }
    @Test fun `ordinary lrc retains whole line and no word timings`() {
        val line = EnhancedLrcParser.parse("[00:01.25]Hello world\n[00:04.00]Next").first()
        assertTrue(line.words.isEmpty()); assertEquals("Hello world", line.text)
        assertEquals(1250L, line.startTimeMs); assertEquals(4000L, line.endTimeMs)
    }
    @Test fun `invalid ordering degrades to clean line text`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:03.00>Wrong <00:02.00>time", 5000).single()
        assertTrue(line.words.isEmpty()); assertEquals("Wrong time", line.text)
    }
    @Test fun `nonmonotonic trailing marker cannot create word intervals`() {
        val line = EnhancedLrcParser.parse("[00:01.00]<00:03.00>Wrong<00:02.00>", 5000).single()
        assertTrue(line.words.isEmpty()); assertEquals("Wrong", line.text)
    }
    @Test fun `untimed prefix falls back rather than dropping a lyric`() {
        val line = EnhancedLrcParser.parse("[00:01.00]Prefix <00:02.00>word", 5000).single()
        assertTrue(line.words.isEmpty()); assertEquals("Prefix word", line.text)
    }
    @Test fun `simultaneous duet lines share next distinct boundary`() {
        val lines = EnhancedLrcParser.parse("[00:01.00][v1]<00:01.00>Lead\n[00:01.00][v2]<00:01.00>Reply\n[00:03.00]Next")
        assertFalse(lines[0].isSecondaryVocal); assertTrue(lines[1].isSecondaryVocal)
        assertEquals(3000L, lines[0].words.single().endTimeMs)
        assertEquals(3000L, lines[1].words.single().endTimeMs)
        assertEquals("Reply", lines[1].text)
    }
    @Test fun `secondary v2 colon also supports ordinary line fallback`() {
        val line = EnhancedLrcParser.parse("[00:01.00]v2: My reply", 5000).single()
        assertTrue(line.isSecondaryVocal); assertEquals("My reply", line.text); assertTrue(line.words.isEmpty())
    }
    @Test fun `unicode punctuation and fractional precision survive`() {
        val line = EnhancedLrcParser.parse("[01:00.0]<01:00.1>♪ <01:00.23>世界<01:00.456>!<01:01.00>").single()
        assertEquals("♪ 世界!", line.text)
        assertEquals(listOf(60100L, 60230L, 60456L), line.words.map { it.startTimeMs })
        assertEquals(61000L, line.words.last().endTimeMs)
    }
    @Test fun `progress freezes with position and rewinds immediately after seek`() {
        val word = LyricWord("Hello", 1000, 2000)
        assertEquals(0f, lyricWordProgress(word, 0), 0f)
        assertEquals(0f, lyricWordProgress(word, 1000), 0f)
        assertEquals(0.5f, lyricWordProgress(word, 1500), 0.0001f)
        assertEquals(1f, lyricWordProgress(word, 2000), 0f)
        assertEquals(1f, lyricWordProgress(word, 9000), 0f)
        assertEquals(0.25f, lyricWordProgress(word, 1250), 0.0001f)
    }
    @Test fun `zero duration word never produces NaN`() {
        val word = LyricWord("A", 1000, 1000)
        assertEquals(0f, lyricWordProgress(word, 999), 0f)
        assertEquals(1f, lyricWordProgress(word, 1000), 0f)
    }
    @Test fun `glow tiers use lightweight path on Android ten and eleven`() {
        assertEquals(6f, lyricGlowRadius(29), 0f); assertEquals(6f, lyricGlowRadius(30), 0f)
        assertEquals(18f, lyricGlowRadius(31), 0f); assertEquals(18f, lyricGlowRadius(33), 0f)
    }
    @Test fun `word beyond next line or malformed seconds degrades safely`() {
        val lines = EnhancedLrcParser.parse("[00:01.00]<00:03.00>Late\n[00:02.00]Next")
        assertTrue(lines.first().words.isEmpty())
        assertTrue(EnhancedLrcParser.parse("[00:99.00]Invalid").isEmpty())
    }
}
