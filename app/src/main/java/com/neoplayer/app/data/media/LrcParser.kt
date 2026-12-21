package com.neoplayer.app.data.media

/** Optional Enhanced LRC word onsets; offsets address the cleaned line text, never guessed. */
data class LrcWord(val timeMs: Long, val start: Int, val end: Int)

data class LrcLine(
    val timeMs: Long,
    val text: String,
    val words: List<LrcWord> = emptyList()
)

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")

    private val wordRegex = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    private fun timestamp(match: MatchResult): Long {
        val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return match.groupValues[1].toLong() * 60_000L + match.groupValues[2].toLong() * 1_000L + fraction
    }

    private fun timedLine(timeMs: Long, raw: String): LrcLine {
        val marks = wordRegex.findAll(raw).toList()
        if (marks.isEmpty()) return LrcLine(timeMs, raw)
        val text = StringBuilder(raw.substring(0, marks.first().range.first))
        val words = marks.mapIndexedNotNull { index, mark ->
            val part = raw.substring(mark.range.last + 1, marks.getOrNull(index + 1)?.range?.first ?: raw.length)
            val start = text.length
            text.append(part)
            if (part.isBlank()) null else LrcWord(timestamp(mark), start, text.length)
        }
        val valid = marks.all { it.groupValues[2].toInt() < 60 } &&
            words.all { it.timeMs >= timeMs } && words.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs }
        return LrcLine(timeMs, text.toString(), if (valid) words else emptyList())
    }

    fun parse(lrcContent: String): List<LrcLine> {
        if (lrcContent.isBlank()) return emptyList()
        val lines = mutableListOf<LrcLine>()
        lrcContent.lines().forEach { raw ->
            val match = lineRegex.find(raw.trim())
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(timedLine(min * 60_000L + sec * 1_000L + ms, text))
                }
            }
        }
        val sorted = lines.sortedBy { it.timeMs }
        return sorted.mapIndexed { index, line ->
            val next = sorted.getOrNull(index + 1)?.timeMs ?: Long.MAX_VALUE
            if (line.words.any { it.timeMs >= next }) line.copy(words = emptyList()) else line
        }
    }

    fun findActiveIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var active = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }

    fun formatTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return "%d:%02d".format(min, sec)
    }

    fun formatSignedRemaining(positionMs: Long, durationMs: Long): String {
        val rem = (durationMs - positionMs).coerceAtLeast(0L)
        return "-${formatTimestamp(rem)}"
    }
}
