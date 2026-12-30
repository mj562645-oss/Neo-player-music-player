package com.neoplayer.app.ui.stats

import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.data.local.TrackEntity
import java.time.Instant
import java.time.ZoneId

internal data class ReplayPresentation(val period: ReplayPeriod, val report: ReplayReport,
    val analytics: NeoReplayAnalytics, val years: List<Int>)

/** Background-built presentation uses the same eligible rankings for cards, receipts and summary. */
internal fun replayPresentation(events: List<PlayEventEntity>, library: List<TrackEntity>, period: ReplayPeriod,
    artistArtwork: Map<String, String?>, currentYear: Int): ReplayPresentation {
    val available = library.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }.associateBy { it.id }
    val history = events.map { row -> ListeningHistoryEntity(row.id, row.trackId, row.title, row.artist,
        row.album, row.genre, available[row.trackId]?.artworkUri, row.durationPlayedMs, row.timestamp) }
    val analytics = neoReplayAnalytics(events, library, period)
    val raw = replayReport(history, library, period, qualifiedHistory = true)
    fun ranks(kind: ReplayItemKind) = analytics.rankings[kind].orEmpty().map { item ->
        val rows = analytics.events.filter { row -> when (kind) {
            ReplayItemKind.SONG -> row.trackId.toString() == item.key
            ReplayItemKind.ARTIST -> row.artist == item.key
            ReplayItemKind.ALBUM -> "${row.album}\u0000${row.artist}" == item.key
            ReplayItemKind.GENRE -> row.genre == item.key
            ReplayItemKind.PLAYLIST -> row.playlistId?.toString() == item.key
        } }
        val tracks = rows.groupBy { it.trackId }.entries.sortedWith(
            compareByDescending<Map.Entry<Long, List<PlayEventEntity>>> { it.value.sumOf { row -> row.durationPlayedMs } }.thenBy { it.key })
            .mapNotNull { available[it.key] }
        ReplayRank(item.title, item.subtitle, item.plays, item.millis,
            if (kind == ReplayItemKind.ARTIST) artistArtwork[item.title] ?: tracks.firstNotNullOfOrNull { it.artworkUri }
            else tracks.firstNotNullOfOrNull { it.artworkUri }, tracks)
    }
    return ReplayPresentation(period, raw.copy(artists = ranks(ReplayItemKind.ARTIST), songs = ranks(ReplayItemKind.SONG),
        albums = ranks(ReplayItemKind.ALBUM)), analytics,
        (events.map { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).year } + currentYear).distinct().sortedDescending())
}
