package com.neoplayer.app.ui.stats

/** Presentation only: never use this text as an identity, database value or grouping key. */
internal fun replayLabel(raw: String, fallback: String = "Unknown"): String = raw
    .replace('_', ' ')
    .replace(Regex("(?i)\\s*[-–|]?\\s*(?:www\\.)?[a-z0-9.-]+\\.(?:com|net|org|co|io)(?:/\\S*)?"), " ")
    .replace(Regex("(?i)[\\[(]\\s*(?:\\d{2,4}\\s*k(?:bps)?|lyrics?|official(?:\\s+(?:music|audio|video))*)\\s*[\\])]"), " ")
    .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
    .replace(Regex("<[^>]*>"), " ")
    .replace(Regex("(?i)(?:https?://|www\\.)\\S+"), " ")
    .replace(Regex("[\\p{Cc}\\p{Cf}]"), " ")
    .trim().replace(Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|opus|wav)$"), "")
    .replace(Regex("\\s+"), " ").trim().ifBlank { fallback }

internal fun ReplayReport.cleanReplayDisplay(): ReplayReport {
    fun List<ReplayRank>.clean() = map { it.copy(title = replayLabel(it.title), subtitle = replayLabel(it.subtitle, "")) }
    return copy(artists = artists.clean(), songs = songs.clean(), albums = albums.clean(),
        genres = genres.map { it.copy(name = replayLabel(it.name, "Other")) })
}

internal data class ReplayCounts(val minutes: Long, val songs: Int, val artists: Int)
internal fun replayCounts(report: ReplayReport, analytics: NeoReplayAnalytics?) = ReplayCounts(
    report.minutes, analytics?.uniqueTracks ?: report.songs.size, analytics?.uniqueArtists ?: report.artists.size)

internal data class ReplayRhythmPoint(val label: String, val minutes: Long)

/** A daily month view, otherwise calendar months (All Time combines retained years, like story bars). */
internal fun replayRhythmPoints(period: ReplayPeriod, events: List<Pair<Long, Long>>,
    now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<ReplayRhythmPoint> {
    val totals = events.filter { it.first <= now && it.second > 0 }.filter { (time, _) ->
        val date = java.time.Instant.ofEpochMilli(time).atZone(zone)
        when (period.range) {
            ReplayRange.ALL_TIME -> true
            ReplayRange.YEAR -> date.year == period.year
            ReplayRange.MONTHS -> date.year == period.year && date.monthValue == period.month
        }
    }.groupBy { (time, _) ->
        val date = java.time.Instant.ofEpochMilli(time).atZone(zone)
        if (period.range == ReplayRange.MONTHS) date.dayOfMonth else date.monthValue
    }.mapValues { (_, rows) -> rows.sumOf { it.second } / 60_000 }
    val count = if (period.range == ReplayRange.MONTHS) java.time.YearMonth.of(period.year, period.month).lengthOfMonth() else 12
    return (1..count).map { index -> ReplayRhythmPoint(
        if (period.range == ReplayRange.MONTHS) "$index" else java.time.Month.of(index).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()),
        totals[index] ?: 0L) }
}
