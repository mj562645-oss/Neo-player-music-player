package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.TrackEntity
import java.util.Locale

/** Transparent editorial rules, not a claim to understand or verify a song's meaning. */
object SituationPlaylist {
    data class Intent(val id: String, val title: String, val description: String, val prompts: List<String>, val cues: List<String>)
    val intents = listOf(
        Intent("moving_on", "After the Last Goodbye", "Heartbreak, acceptance and the first steps forward.",
            listOf("heartbreak", "moving on", "breakup", "broken heart", "getting over"),
            listOf("goodbye", "let go", "letting go", "without you", "broken heart", "moving on", "miss you", "heartbreak", "start again", "over you")),
        Intent("rainy_drive", "Rain on the Windshield", "A reflective soundtrack for a rainy, late-night drive.",
            listOf("rainy", "rain", "late-night", "late night", "night drive"),
            listOf("midnight", "rain", "night drive", "city lights", "lonely", "after dark", "reflection", "nightfall", "late night")),
        Intent("confidence", "Nothing Can Stop You", "Self-belief, resilience and momentum for your workout.",
            listOf("confident", "confidence", "workout", "gym", "unstoppable"),
            listOf("stronger", "unstoppable", "rise up", "fight", "champion", "believe", "power", "workout", "hype", "win", "fearless")),
        Intent("sunday", "Slow Sunday Light", "Easy beginnings, gratitude and a little room to breathe.",
            listOf("sunday", "morning", "easy weekend"),
            listOf("morning", "sunrise", "sunshine", "peace", "grateful", "gratitude", "home", "breathe", "slow down", "sunday"))
    )
    fun intent(prompt: String): Intent? {
        val text = prompt.lowercase(Locale.ROOT)
        return intents.firstOrNull { it.prompts.any { phrase -> Regex("(?<![a-z])${Regex.escape(phrase)}(?![a-z])").containsMatchIn(text) } }
    }
    data class Evidence(val score: Double, val reasons: List<String>)
    fun evidence(intent: Intent, track: TrackEntity, lyrics: LyricsEntity?): Evidence {
        val metadata = "${track.title} ${track.album} ${track.moodTag} ${track.situationTag}".lowercase(Locale.ROOT)
        val words = "${lyrics?.plainLyrics.orEmpty()} ${lyrics?.syncedLrc.orEmpty()}".lowercase(Locale.ROOT)
        fun hits(text: String) = intent.cues.filter { Regex("(?<![a-z])${Regex.escape(it)}(?![a-z])").containsMatchIn(text) }
        val meta = hits(metadata)
        val lyric = hits(words)
        val reasons = mutableListOf<String>()
        if (lyric.isNotEmpty()) reasons += "Inferred theme from cached lyrics (${lyrics?.source}): ${lyric.take(3).joinToString()}; not verified song meaning"
        if (meta.isNotEmpty()) reasons += "Inferred situation from title/tags: ${meta.take(3).joinToString()}"
        return Evidence(lyric.size.coerceAtMost(5) * 4.0 + meta.size.coerceAtMost(4) * 2.0, reasons)
    }
}
