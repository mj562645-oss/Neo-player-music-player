package com.neoplayer.app.ui.replaystory

import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.ui.stats.NeoReplayAnalytics
import com.neoplayer.app.ui.stats.ReplayReport
import java.time.Instant
import java.time.ZoneId

internal enum class NeoRecapSlide { INTRO, OVERVIEW, FIND_SONG, TOP_SONG, FIND_ARTIST, ARTIST, FIND_ALBUM, ALBUMS, GENRES, RETAINED, PERSONALITY, SUMMARY }
internal data class RecapGenrePick(val name: String, val percent: Int, val track: TrackEntity?)
internal data class RecapRetained(val track: TrackEntity, val firstAt: Long, val plays: Int, val months: Int)
internal data class NeoRecapContext(
    val report: ReplayReport,
    val artistTrack: TrackEntity?,
    val albumTracks: List<TrackEntity?>,
    val genres: List<RecapGenrePick>,
    val retained: RecapRetained?,
    val personality: ReplayPersonality?,
    val signature: TrackEntity?,
    val firstArtistTitle: String?,
    val artistPlays: Int,
    val favoriteArtistAlbum: String?
) {
    val welcome: TrackEntity? get() = report.songs.firstNotNullOfOrNull { it.tracks.firstOrNull(::recapPlayable) }
    fun soundtrack(slide: NeoRecapSlide): TrackEntity? = when(slide) {
        NeoRecapSlide.FIND_ARTIST, NeoRecapSlide.ARTIST -> artistTrack
        NeoRecapSlide.FIND_ALBUM, NeoRecapSlide.ALBUMS -> albumTracks.firstOrNull()
        NeoRecapSlide.GENRES -> genres.firstOrNull()?.track
        NeoRecapSlide.RETAINED -> retained?.track
        NeoRecapSlide.PERSONALITY -> signature
        else -> welcome
    } ?: welcome
}
internal fun recapPlayable(track: TrackEntity): Boolean = !track.isExcluded && track.availability == "AVAILABLE" &&
    (track.contentUri.startsWith("content://") || track.contentUri.startsWith("file://"))

/** All selections are scoped to the selected report period; missing history stays explicitly missing. */
internal fun neoRecapContext(report: ReplayReport, analytics: NeoReplayAnalytics?, zone: ZoneId = ZoneId.systemDefault(),
    artistHistory: List<PlayEventEntity> = analytics?.events.orEmpty()): NeoRecapContext {
    val events = analytics?.events.orEmpty()
    val tracks = (report.songs.flatMap { it.tracks } + report.artists.flatMap { it.tracks } + report.albums.flatMap { it.tracks })
        .filter(::recapPlayable).distinctBy { it.id }
    val plays = events.groupingBy { it.trackId }.eachCount()
    fun best(pool: List<TrackEntity>): TrackEntity? = pool.sortedWith(compareByDescending<TrackEntity> { track ->
        if(events.isEmpty()) report.songs.firstOrNull { rank -> rank.tracks.any { it.id==track.id } }?.plays ?: 0
        else plays[track.id] ?: 0
    }.thenBy { it.id }).firstOrNull()
    val artist = report.artists.firstOrNull()
    val artistIds=artist?.tracks.orEmpty().map { it.id }.toSet()
    val artistEvents = artistHistory.filter { it.durationPlayedMs>0 && it.timestamp<=System.currentTimeMillis() && (it.trackId in artistIds || it.artist == artist?.title) }
    val retained = events.groupBy { it.trackId }.mapNotNull { (id, rows) ->
        val track=tracks.firstOrNull { it.id==id } ?: return@mapNotNull null
        val months=rows.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).let { d -> d.year to d.monthValue } }.distinct().size
        if(months<2 || rows.size<3) null else RecapRetained(track,rows.minOf { it.timestamp },rows.size,months)
    }.minByOrNull { it.firstAt }
    val hour=report.peakHour
    val personality=if(report.plays<3) null else when {
        hour!=null && (hour>=22 || hour<5) -> ReplayPersonality("Midnight Melody Hunter","Your peak listening hour was %02d:00.".format(hour))
        hour!=null && hour in 5..9 -> ReplayPersonality("Dawn Beat Seeker","Your peak listening hour was %02d:00.".format(hour))
        report.genres.size>=5 -> ReplayPersonality("Genre Explorer","Your listening spanned ${report.genres.size} measured genres.")
        else -> ReplayPersonality("Soundtrack Curator","Familiar favorites shaped your listening.")
    }
    val signatureIds=events.filter { row ->
        val h=Instant.ofEpochMilli(row.timestamp).atZone(zone).hour
        when(personality?.title) { "Midnight Melody Hunter" -> h>=22 || h<5; "Dawn Beat Seeker" -> h in 5..9; else -> true }
    }.groupingBy { it.trackId }.eachCount()
    val signature=tracks.filter { it.id in signatureIds }.maxByOrNull { signatureIds[it.id] ?: 0 }
    return NeoRecapContext(report,best(artist?.tracks.orEmpty().filter(::recapPlayable)),
        report.albums.take(5).map { best(it.tracks.filter(::recapPlayable)) },
        report.genres.take(5).map { genre ->
            val ids=events.filter { it.genre==genre.name }.map { it.trackId }.toSet()
            RecapGenrePick(genre.name,genre.percent,best(tracks.filter { if(events.isEmpty()) it.genre==genre.name else it.id in ids }))
        },retained,personality,signature,
        artistEvents.minByOrNull { it.timestamp }?.title,artistEvents.size.takeIf { it>0 } ?: artist?.plays ?: 0,
        artistEvents.groupBy { it.album }.maxByOrNull { it.value.size }?.key)
}

internal fun TrackEntity.recapCard(): ReplayCard = ReplayCard(id.toString(),contentUri,
    com.neoplayer.app.ui.stats.replayPreviewStart(durationMs),
    if(durationMs>0) minOf(25_000L,(durationMs-com.neoplayer.app.ui.stats.replayPreviewStart(durationMs)).coerceAtLeast(1)) else 25_000L)

/** A validated cached offline hook wins; no decoder scan blocks the story's first frame. */
internal fun recapHookOffset(durationMs: Long,cached: Long?): Long {
    if(durationMs<45_000L) return 0L
    return cached?.takeIf { it in 1L..(durationMs-15_000L) }
        ?: com.neoplayer.app.ui.stats.replayPreviewStart(durationMs)
}

internal fun NeoRecapSlide.isReveal(): Boolean = this in setOf(NeoRecapSlide.FIND_SONG,NeoRecapSlide.FIND_ARTIST,NeoRecapSlide.FIND_ALBUM)
internal fun NeoRecapSlide.durationMs(): Long = if(isReveal()) 3200L else 12000L
