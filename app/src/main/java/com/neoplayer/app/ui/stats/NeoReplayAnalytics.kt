package com.neoplayer.app.ui.stats

import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.data.local.TrackEntity
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal enum class ReplayItemKind { SONG, ARTIST, ALBUM, GENRE, PLAYLIST }
internal data class ReplayItem(val kind: ReplayItemKind, val key: String, val title: String,
    val subtitle: String, val plays: Int, val millis: Long)
internal data class ListeningReceipt(val month: YearMonth, val plays: Int, val millis: Long)
internal data class ReplayTimeMachine(val previousMinutes: Long, val minutesDelta: Long,
    val previousTopArtist: String?, val newTopArtists: List<String>)
internal data class NeoReplayAnalytics(
    val events: List<PlayEventEntity>, val rankings: Map<ReplayItemKind, List<ReplayItem>>,
    val uniqueTracks: Int, val uniqueArtists: Int, val uniqueAlbums: Int, val uniquePlaylists: Int,
    val intro: PlayEventEntity?, val peakHour: Int?, val busiestDay: String?, val busiestMonth: String?,
    val releaseEra: IntRange?, val soundStatus: String?, val listeningPlace: String?,
    val timeMachine: ReplayTimeMachine?
) {
    fun receipts(item: ReplayItem, zone: ZoneId = ZoneId.systemDefault()): List<ListeningReceipt> =
        events.filter { replayItemKey(it, item.kind) == item.key }
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }
            .toSortedMap().map { (month, rows) -> ListeningReceipt(month, rows.size, rows.sumOf { it.durationPlayedMs }) }
}

private fun replayItemKey(row: PlayEventEntity, kind: ReplayItemKind): String = when (kind) {
    ReplayItemKind.SONG -> row.trackId.toString()
    ReplayItemKind.ARTIST -> row.artist
    ReplayItemKind.ALBUM -> "${row.album}\u0000${row.artist}"
    ReplayItemKind.GENRE -> row.genre
    ReplayItemKind.PLAYLIST -> row.playlistId?.toString().orEmpty()
}

/** Only qualified measured events belong here. No guessed dates, demographics or global ranks. */
internal fun neoReplayAnalytics(history: List<PlayEventEntity>, library: List<TrackEntity>, period: ReplayPeriod,
    now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): NeoReplayAnalytics {
    fun date(row: PlayEventEntity) = Instant.ofEpochMilli(row.timestamp).atZone(zone)
    val retained = history.filter { it.timestamp <= now && it.durationPlayedMs > 0 }
    fun inPeriod(row: PlayEventEntity, year: Int = period.year): Boolean = when (period.range) {
        ReplayRange.ALL_TIME -> true
        ReplayRange.YEAR -> date(row).year == year
        ReplayRange.MONTHS -> date(row).year == year && date(row).monthValue == period.month
    }
    val rows = retained.filter { inPeriod(it) }
    fun ranks(kind: ReplayItemKind): List<ReplayItem> = rows.groupBy { replayItemKey(it, kind) }
        .filter { (key, group) -> when (kind) {
            ReplayItemKind.ARTIST -> key.trim().lowercase(java.util.Locale.ROOT) !in setOf("", "unknown", "unknown artist", "<unknown>")
            ReplayItemKind.PLAYLIST -> key.isNotEmpty() && group.size >= 5
            ReplayItemKind.ALBUM -> {
                val first = group.first()
                val known = library.filter { it.album == first.album && it.artist == first.artist }.map { it.id }.toSet()
                group.size >= 15 || (known.isNotEmpty() && group.map { it.trackId }.distinct().count { it in known }.toDouble() / known.size >= 0.7)
            }
            else -> key.isNotBlank()
        } }.map { (key, group) ->
            val first = group.minWith(compareBy<PlayEventEntity> { it.timestamp }.thenBy { it.id })
            val title = when (kind) {
                ReplayItemKind.SONG -> first.title
                ReplayItemKind.ARTIST -> first.artist
                ReplayItemKind.ALBUM -> first.album
                ReplayItemKind.GENRE -> first.genre
                ReplayItemKind.PLAYLIST -> "Playlist ${first.playlistId}"
            }
            ReplayItem(kind, key, title, if (kind == ReplayItemKind.SONG || kind == ReplayItemKind.ALBUM) first.artist else "",
                group.size, group.sumOf { it.durationPlayedMs })
        }.sortedWith(compareByDescending<ReplayItem> { it.millis }.thenByDescending { it.plays }.thenBy { it.key }).take(20)
    fun <T : Comparable<T>> peak(groups: Map<T, List<PlayEventEntity>>): T? = groups.entries
        .sortedWith(compareByDescending<Map.Entry<T, List<PlayEventEntity>>> { it.value.sumOf { row -> row.durationPlayedMs } }.thenBy { it.key })
        .firstOrNull()?.key
    val hour = peak(rows.groupBy { date(it).hour })
    val artists = ranks(ReplayItemKind.ARTIST)
    val genres = ranks(ReplayItemKind.GENRE)
    val total = rows.sumOf { it.durationPlayedMs }
    val years = rows.mapNotNull { it.releaseYear?.takeIf { year -> year in 1800..date(it).year } }.distinct()
    // Sliding five-year windows, not fixed decade buckets. Earliest span wins exact ties.
    val eraStart = years.flatMap { year -> (year - 4..year).toList() }.distinct().sorted()
        .maxByOrNull { start -> rows.filter { it.releaseYear?.let { y -> y in start..start + 4 } == true }.sumOf { it.durationPlayedMs } }
    val status = when {
        rows.isEmpty() -> null
        hour != null && (hour < 5 || hour >= 23) -> "Night Wanderer"
        total > 0 && (artists.firstOrNull()?.millis ?: 0) / total.toDouble() >= 0.6 -> "Loyalist"
        genres.size >= 4 -> "Explorer"
        else -> "Deep Listener"
    }
    // Mood labels are explainable local heuristics, not claims about a real listening location.
    val chill = genres.firstOrNull()?.title?.lowercase()?.let { "ambient" in it || "chill" in it || "classical" in it } == true
    val place = when {
        hour == null -> null
        hour < 5 || hour >= 22 -> "Rain-slicked midnight balcony"
        hour in 5..11 && chill -> "High-altitude twilight fog"
        else -> "Minimalist concrete listening room"
    }
    val previous = if (period.range == ReplayRange.ALL_TIME) null else retained.filter { inPeriod(it, period.year - 1) }
    val machine = previous?.takeIf { it.isNotEmpty() }?.let { old ->
        val oldArtists = old.groupBy { it.artist }.entries.sortedWith(
            compareByDescending<Map.Entry<String, List<PlayEventEntity>>> { it.value.sumOf { row -> row.durationPlayedMs } }.thenBy { it.key })
        val oldMinutes = old.sumOf { it.durationPlayedMs } / 60_000
        ReplayTimeMachine(oldMinutes, total / 60_000 - oldMinutes, oldArtists.firstOrNull()?.key,
            artists.take(5).map { it.title }.filter { name -> name !in oldArtists.take(5).map { it.key } })
    }
    return NeoReplayAnalytics(rows, ReplayItemKind.entries.associateWith(::ranks), rows.map { it.trackId }.distinct().size,
        rows.map { it.artist }.distinct().size, rows.map { it.album to it.artist }.distinct().size,
        rows.mapNotNull { it.playlistId }.distinct().size,
        retained.filter { period.range == ReplayRange.ALL_TIME || date(it).year == period.year }.minWithOrNull(compareBy<PlayEventEntity> { it.timestamp }.thenBy { it.id }),
        hour, peak(rows.groupBy { date(it).toLocalDate() })?.toString(),
        peak(rows.groupBy { YearMonth.from(date(it)) })?.toString(), eraStart?.let { it..it + 4 }, status, place, machine)
}
