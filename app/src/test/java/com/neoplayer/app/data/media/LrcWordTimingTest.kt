package com.neoplayer.app.data.media

import androidx.compose.ui.graphics.Color
import com.neoplayer.app.ui.components.timedLyricText
import org.junit.Assert.*
import org.junit.Test

class LrcWordTimingTest {
    @Test fun `only current enhanced word gets tinted glow and pending words retain inactive ink`() {
        val line = LrcParser.parse("[00:01.00]<00:01.20>Hello <00:01.75>world").single()
        val primary = Color(0xFFF6EDED); val inactive = primary.copy(alpha = 0.26f)
        val text = timedLyricText(line, true, 1_800, primary, inactive)
        assertEquals(inactive, text.spanStyles.first().item.color)
        assertNull(text.spanStyles[1].item.shadow)
        assertEquals(primary.copy(alpha = 0.35f), text.spanStyles[2].item.shadow!!.color)
        assertEquals(12f, text.spanStyles[2].item.shadow!!.blurRadius, 0f)
        assertTrue(timedLyricText(line, false, 1_800, primary, inactive).spanStyles.isEmpty())
    }
    @Test fun `ordinary lrc remains line synced without fabricated word timings`() {
        val line = LrcParser.parse("[00:01.25]Hello world").single()
        assertEquals(1_250L, line.timeMs)
        assertEquals("Hello world", line.text)
        assertTrue(line.words.isEmpty())
        assertTrue(timedLyricText(line, true, 1_500, Color.White).spanStyles.isEmpty())
    }

    @Test fun `enhanced lrc preserves real onsets and clean word offsets`() {
        val line = LrcParser.parse("[00:01.00]<00:01.20>Hello <00:01.75>world").single()
        assertEquals("Hello world", line.text)
        assertEquals(listOf(LrcWord(1_200, 0, 6), LrcWord(1_750, 6, 11)), line.words)
    }

    @Test fun `fraction precision matches ordinary lrc and unicode uses string offsets`() {
        val line = LrcParser.parse("[01:00.0]<01:00.1>♪ <01:00.23>世界<01:00.456>!").single()
        assertEquals("♪ 世界!", line.text)
        assertEquals(listOf(60_100L, 60_230L, 60_456L), line.words.map { it.timeMs })
        assertEquals("世界", line.text.substring(line.words[1].start, line.words[1].end))
    }

    @Test fun `nonmonotonic or preline timestamps degrade to clean line text`() {
        listOf("[00:02.00]<00:01.00>Wrong <00:03.00>time", "[00:01.00]<00:03.00>Wrong <00:02.00>time").forEach {
            val line = LrcParser.parse(it).single()
            assertEquals("Wrong time", line.text)
            assertTrue(line.words.isEmpty())
        }
    }

    @Test fun `word times beyond next line or invalid seconds are not illuminated`() {
        val lines = LrcParser.parse("[00:01.00]<00:03.00>Late\n[00:02.00]Next")
        assertTrue(lines.first().words.isEmpty())
        assertEquals("Late", lines.first().text)
        assertTrue(LrcParser.parse("[00:01.00]<00:99.00>Invalid").single().words.isEmpty())
    }

    @Test fun `active words illuminate only when their actual timestamp is reached`() {
        val line = LrcParser.parse("[00:01.00]<00:01.20>Hello <00:01.75>world").single()
        assertEquals(1, timedLyricText(line, true, 1_100, Color.White).spanStyles.size)
        val one = timedLyricText(line, true, 1_200, Color.White)
        assertEquals(2, one.spanStyles.size)
        assertEquals(Color.White, one.spanStyles.last().item.color)
        assertEquals(6, one.spanStyles.last().end)
        assertEquals(3, timedLyricText(line, true, 1_750, Color.White).spanStyles.size)
        assertTrue(timedLyricText(line, false, 2_000, Color.White).spanStyles.isEmpty())
    }
}
