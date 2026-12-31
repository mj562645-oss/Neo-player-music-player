package com.neoplayer.app.ui.stats

import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class ReplayRange { MONTHS, YEAR, ALL_TIME }
internal data class ReplayPeriod(val range: ReplayRange, val year: Int, val month: Int) {
    val label: String get() = when (range) {
        ReplayRange.ALL_TIME -> "All-Time"
        ReplayRange.YEAR -> "$year"
        ReplayRange.MONTHS -> "${java.time.Month.of(month.coerceIn(1, 12)).name.lowercase().replaceFirstChar { it.uppercase() }} $year"
    }
}
internal data class ReplayRank(val title: String, val subtitle: String, val plays: Int, val millis: Long,
    val artwork: String?, val tracks: List<TrackEntity>) {
    val minutes: Long get() = millis / 60_000
}
internal data class ReplayGenre(val name: String, val percent: Int)
internal data class ReplayReport(val period: ReplayPeriod, val plays: Int, val millis: Long,
    val artists: List<ReplayRank>, val songs: List<ReplayRank>, val albums: List<ReplayRank>,
    val genres: List<ReplayGenre>, val streak: Int, val peakMonth: String?, val peakHour: Int?) {
    val minutes: Long get() = millis / 60_000
    val playlistTitle: String get() = "Top Songs of ${if (period.range == ReplayRange.ALL_TIME) "All Time" else period.label}"
    val unlocked: Boolean get() = plays >= 15 && millis >= 30 * 60_000L
    val unlockProgress: Float get() = minOf(plays / 15f, millis / 1_800_000f).coerceIn(0f, 1f)
    val playlist: List<TrackEntity> get() = songs.mapNotNull { it.tracks.firstOrNull() }.distinctBy { it.id }.take(100)
    val slideTracks: List<TrackEntity?> get() = listOf(songs.firstOrNull()?.tracks?.firstOrNull(),
        songs.firstOrNull()?.tracks?.firstOrNull(), songs.firstOrNull()?.tracks?.firstOrNull(),
        artists.firstOrNull()?.tracks?.firstOrNull(), albums.firstOrNull()?.tracks?.firstOrNull(), songs.firstOrNull()?.tracks?.firstOrNull())
}

internal fun replayReport(history: List<ListeningHistoryEntity>, tracks: List<TrackEntity>, period: ReplayPeriod,
    nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), qualifiedHistory: Boolean = false): ReplayReport {
    val byId = tracks.associateBy { it.id }
    val available = tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }.associateBy { it.id }
    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    val rows = history.filter { row ->
        val duration = byId[row.trackId]?.durationMs?.takeIf { it > 0 }
        val d = date(row.playedAt)
        row.playedAt <= nowMillis && (qualifiedHistory || com.neoplayer.app.data.local.qualifiesReplayPlay(row.durationListenedMs, duration)) && when (period.range) {
            ReplayRange.ALL_TIME -> true
            ReplayRange.YEAR -> d.year == period.year
            ReplayRange.MONTHS -> d.year == period.year && d.monthValue == period.month
        }
    }
    fun ranks(groups: Map<Pair<String, String>, List<ListeningHistoryEntity>>): List<ReplayRank> = groups.map { (key, events) ->
        val playable = events.groupBy { it.trackId }.entries
            .sortedWith(compareByDescending<Map.Entry<Long, List<ListeningHistoryEntity>>> { it.value.sumOf { row -> row.durationListenedMs } }.thenBy { it.key })
            .mapNotNull { available[it.key] }
        ReplayRank(key.first.ifBlank { "Unknown" }, key.second, events.size,
            events.sumOf { it.durationListenedMs.coerceAtLeast(0) },
            playable.firstNotNullOfOrNull { it.artworkUri } ?: events.firstNotNullOfOrNull { it.artworkUri }, playable)
    }.sortedWith(compareByDescending<ReplayRank> { it.millis }.thenByDescending { it.plays }.thenBy { it.title })
    val artists = ranks(rows.filter { it.artistName.trim().lowercase(java.util.Locale.ROOT) !in setOf("", "unknown", "unknown artist", "<unknown>") }.groupBy { it.artistName to "Artist" })
    val songs = ranks(rows.groupBy { it.trackTitle to it.artistName })
    val albums = ranks(rows.groupBy { it.albumName to it.artistName })
    val total = rows.sumOf { it.durationListenedMs }
    val genres = rows.groupBy { it.genre.ifBlank { "Other" } }.map { (name, events) ->
        ReplayGenre(name, if (total == 0L) 0 else (events.sumOf { it.durationListenedMs }.toDouble() * 100 / total).toInt())
    }.sortedWith(compareByDescending<ReplayGenre> { it.percent }.thenBy { it.name })
    val days = rows.map { date(it.playedAt).toLocalDate() }.distinct().sorted()
    var longest = 0; var run = 0; var previous: LocalDate? = null
    days.forEach { day -> run = if (previous?.plusDays(1) == day) run + 1 else 1; longest = maxOf(longest, run); previous = day }
    val months = rows.groupBy { date(it.playedAt).toLocalDate().withDayOfMonth(1) }
    val peakMonth = months.entries.sortedWith(compareByDescending<Map.Entry<LocalDate, List<ListeningHistoryEntity>>> { it.value.sumOf { row -> row.durationListenedMs } }.thenBy { it.key }).firstOrNull()?.key
    val peakHour = rows.groupBy { date(it.playedAt).hour }.entries.sortedWith(compareByDescending<Map.Entry<Int, List<ListeningHistoryEntity>>> { it.value.sumOf { row -> row.durationListenedMs } }.thenBy { it.key }).firstOrNull()?.key
    return ReplayReport(period, rows.size, total, artists, songs, albums, genres, longest,
        peakMonth?.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")), peakHour)
}

/** A new storyboard per opening; rankings and poster statistics are never randomized. */
internal fun randomizedReplayTracks(report: ReplayReport, library: List<TrackEntity>,
    random: kotlin.random.Random = kotlin.random.Random.Default): List<TrackEntity?> {
    val result = report.slideTracks.toMutableList()
    val top = report.songs.firstOrNull()?.tracks?.firstOrNull()
    val artist = report.artists.firstOrNull()?.title
    val pool = library.filter { it.artist.equals(artist, ignoreCase = true) && it.availability == "AVAILABLE" &&
        !it.isExcluded && (it.contentUri.startsWith("content://") || it.contentUri.startsWith("file://")) &&
        it.id != top?.id && it.contentUri != top?.contentUri }.distinctBy { it.contentUri }
    // Square-root weighting favours familiar tracks without locking out lesser-played library songs.
    val weights = pool.map { kotlin.math.sqrt(it.playCount.coerceAtLeast(1).toDouble()) }
    var draw = random.nextDouble() * weights.sum()
    result[3] = pool.indices.firstOrNull { draw -= weights[it]; draw < 0 }?.let { pool[it] }
    return result
}

internal fun replayPreviewStart(durationMs: Long): Long =
    if (durationMs < 45_000L) 0L else (durationMs * 0.32).toLong().coerceIn(25_000L, 75_000L).coerceAtMost(durationMs - 15_000L)
