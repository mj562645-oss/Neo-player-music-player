package com.neoplayer.app.data.media

/** Absolute media times, not wall-clock estimates. Whitespace is retained for faithful wrapping. */
data class LyricWord(val text: String, val startTimeMs: Long, val endTimeMs: Long)

data class LyricLine(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val words: List<LyricWord>,
    val isSecondaryVocal: Boolean = false,
    /** Standard/invalid enhanced LRC keeps its complete text without invented word timings. */
    val text: String = words.joinToString("") { it.text }
)

/** Converts the compatible offset-based parser output to bounded word intervals.
 * An unbounded final enhanced line falls back to line sync until track duration is known.
 */
object EnhancedLrcParser {
    fun parse(content: String, durationMs: Long = 0L): List<LyricLine> =
        fromLines(LrcParser.parse(content), durationMs)

    fun fromLines(lines: List<LrcLine>, durationMs: Long = 0L): List<LyricLine> {
        val nextTimes = lines.map { it.timeMs }.distinct().sorted().zipWithNext().toMap()
        return lines.map { line ->
            val next = nextTimes[line.timeMs]
            val end = listOfNotNull(line.endTimeMs?.takeIf { it > line.timeMs }, next,
                durationMs.takeIf { it > line.timeMs }).minOrNull() ?: Long.MAX_VALUE
            val onsets = line.words
            val valid = onsets.isNotEmpty() && end != Long.MAX_VALUE &&
                line.text.substring(0, onsets.first().start.coerceIn(0, line.text.length)).isBlank() &&
                onsets.all { it.start in 0..line.text.length && it.end in it.start..line.text.length && it.timeMs in line.timeMs until end } &&
                onsets.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs && a.end == b.start }
            val words = if (!valid) emptyList() else onsets.mapIndexed { index, onset ->
                LyricWord(line.text.substring(onset.start, onset.end), onset.timeMs,
                    onsets.getOrNull(index + 1)?.timeMs ?: end)
            }
            LyricLine(line.timeMs, end, words, line.isSecondaryVocal, line.text)
        }
    }
}

/** Stable at seeks, pauses and exact boundaries; no autonomous elapsed-time animation. */
fun lyricWordProgress(word: LyricWord, positionMs: Long): Float = when {
    word.endTimeMs <= word.startTimeMs -> if (positionMs >= word.endTimeMs) 1f else 0f
    positionMs <= word.startTimeMs -> 0f
    positionMs >= word.endTimeMs -> 1f
    else -> ((positionMs - word.startTimeMs).toDouble() / (word.endTimeMs - word.startTimeMs)).toFloat().coerceIn(0f, 1f)
}

fun lyricGlowRadius(api: Int): Float = if (api >= 31) 18f else 6f
