package com.neoplayer.app.ui.replaystory

import com.neoplayer.app.ui.stats.NeoReplayAnalytics
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.stats.replayCounts
import com.neoplayer.app.ui.stats.replayLabel
import com.neoplayer.app.ui.stats.cleanReplayDisplay
import java.time.Instant
import java.time.ZoneId

internal data class ReplayArtist(val name: String, val imageUrl: String?, val plays: Int, val percentile: Double? = null)
internal data class ReplaySong(val title: String, val artist: String, val coverUrl: String?, val plays: Int,
    val previewUrl: String? = null, val durationMs: Long = 0)
internal data class ReplayAlbum(val title: String, val artist: String, val coverUrl: String?, val plays: Int)
internal data class ReplayGenre(val name: String, val percent: Int)
internal data class ReplayMonth(val month: Int, val minutes: Long)
internal data class ReplayMilestone(val label: String, val value: String, val detail: String)
internal data class ReplayPersonality(val title: String, val reason: String)
internal data class ReplayFirstSong(val title: String, val artist: String)
internal data class ReplayData(val year: Int, val totalMinutes: Long, val totalSongs: Int, val totalArtists: Int,
    val topArtist: ReplayArtist? = null, val topSongs: List<ReplaySong> = emptyList(),
    val topAlbums: List<ReplayAlbum> = emptyList(), val topGenres: List<ReplayGenre> = emptyList(),
    val monthly: List<ReplayMonth> = emptyList(), val milestones: List<ReplayMilestone> = emptyList(),
    val personality: ReplayPersonality? = null, val firstSong: ReplayFirstSong? = null,
    val periodLabel: String = year.toString())

/** Snapshot interface: Room aggregation is performed upstream on a worker, never in a slide. */
internal fun interface ReplayRepository { fun read(): ReplayData }
internal class LocalReplayRepository(private val snapshot: ReplayData) : ReplayRepository {
    override fun read() = snapshot
}
internal class SampleReplayRepository : ReplayRepository {
    override fun read() = ReplayData(2026,48213,846,124,
        ReplayArtist("The Night Assembly",null,384),
        (1..5).map { ReplaySong("After Hours $it","The Night Assembly",null,120-it*9) },
        (1..3).map { ReplayAlbum("City Lights $it","The Night Assembly",null,90-it) },
        listOf(ReplayGenre("Alternative",45),ReplayGenre("Soul",35),ReplayGenre("Electronic",20)),
        listOf(2410L,3100L,3900L,4180L,4520L,3600L,4980L,4210L,3700L,4900L,4200L,4513L).mapIndexed { index, minutes -> ReplayMonth(index+1,minutes) },
        listOf(ReplayMilestone("First song this year","After Hours","The Night Assembly"),ReplayMilestone("Longest streak","12 days","Consecutive listening days")),
        ReplayPersonality("Midnight Melody Hunter","Your busiest listening hour was after dark."),
        ReplayFirstSong("After Hours","The Night Assembly"))
}
internal fun replayStoryData(source: ReplayReport, analytics: NeoReplayAnalytics?): ReplayData {
    val report = source.cleanReplayDisplay()
    val counts = replayCounts(report, analytics)
    val events=analytics?.events.orEmpty()
    val zone=ZoneId.systemDefault()
    val first=events.minByOrNull { it.timestamp }
    val months=(1..12).map { month -> ReplayMonth(month,events.filter {
        Instant.ofEpochMilli(it.timestamp).atZone(zone).monthValue==month
    }.sumOf { it.durationPlayedMs }/60000) }
    val milestones=buildList {
        first?.let { add(ReplayMilestone("First retained song",replayLabel(it.title),replayLabel(it.artist))) }
        if(report.streak>0) add(ReplayMilestone("Longest streak","${report.streak} days","Consecutive listening days"))
        analytics?.busiestDay?.let { add(ReplayMilestone("Most played day",it,"By measured listening time")) }
    }
    val hour=report.peakHour
    val personality=if(report.plays<3) null else when {
        hour!=null && (hour>=22 || hour<5) -> ReplayPersonality("Midnight Melody Hunter","Your peak listening hour was %02d:00.".format(hour))
        (analytics?.uniqueArtists ?: report.artists.size)>20 -> ReplayPersonality("Open-Ear Explorer","You listened to more than 20 different artists.")
        else -> ReplayPersonality("Soundtrack Curator","You listened to ${analytics?.uniqueTracks ?: report.songs.size} songs across ${analytics?.uniqueArtists ?: report.artists.size} artists.")
    }
    return ReplayData(report.period.year,counts.minutes,counts.songs,counts.artists,
        report.artists.firstOrNull { it.title.trim().lowercase(java.util.Locale.ROOT) !in setOf("", "unknown", "unknown artist", "<unknown>") }?.let { ReplayArtist(it.title,it.artwork,it.plays) },
        report.songs.take(5).map { rank -> val track=rank.tracks.firstOrNull()
            ReplaySong(rank.title,rank.subtitle,rank.artwork,rank.plays,track?.contentUri,track?.durationMs ?: 0) },
        report.albums.take(5).map { ReplayAlbum(it.title,it.subtitle,it.artwork,it.plays) },
        report.genres.take(5).map { ReplayGenre(it.name,it.percent) },months.takeIf { events.isNotEmpty() }.orEmpty(),
        milestones,personality,first?.let { ReplayFirstSong(replayLabel(it.title),replayLabel(it.artist)) },report.period.label)
}

/** Audio identity is independent of the recap card/page identity. Null audio means intentional silence. */
internal data class ReplayCard(
    val trackId: String? = null,
    val trackUri: String? = null,
    val startOffsetMs: Long = 0L,
    val previewDurationMs: Long = 25_000L
)

internal fun ReplaySong.soundtrackCard(): ReplayCard = ReplayCard(
    trackId = previewUrl, trackUri = previewUrl,
    startOffsetMs = com.neoplayer.app.ui.stats.replayPreviewStart(durationMs),
    previewDurationMs = if (durationMs > 0) minOf(durationMs - com.neoplayer.app.ui.stats.replayPreviewStart(durationMs), 25_000L) else 25_000L
)

/** Reuse the leading song on related cards; prefer the featured artist/album's own local track. */
internal fun replaySoundtrack(data: ReplayData, slide: ReplaySlide): ReplayCard? {
    val songs = data.topSongs.filter { !it.previewUrl.isNullOrBlank() }
    val song = when (slide) {
        ReplaySlide.INTRO -> null
        ReplaySlide.ARTIST -> songs.firstOrNull { it.artist == data.topArtist?.name } ?: songs.firstOrNull()
        ReplaySlide.ALBUMS -> songs.firstOrNull { it.artist == data.topAlbums.firstOrNull()?.artist } ?: songs.firstOrNull()
        else -> songs.firstOrNull()
    }
    return song?.soundtrackCard()
}
