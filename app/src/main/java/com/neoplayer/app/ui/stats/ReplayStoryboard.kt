package com.neoplayer.app.ui.stats

import android.net.Uri
import com.neoplayer.app.data.local.TrackEntity

/** Audio identity is independent of the visual/statistical slide identity. Null slots are silent. */
internal data class ReplaySlide(
    val slideId: String,
    val trackId: Long,
    val mediaUri: Uri,
    val hookStartMs: Long,
    val durationMs: Long = 0L
)

/** At most two consecutive occurrences. If there is no safe alternative, insert silence. */
internal fun deduplicateReplayTracks(
    proposed: List<TrackEntity?>,
    rankedEligible: List<TrackEntity>,
    excludedAt: (Int, TrackEntity) -> Boolean = { _, _ -> false }
): List<TrackEntity?> {
    fun eligible(track: TrackEntity) = track.availability == "AVAILABLE" && !track.isExcluded &&
        (track.contentUri.startsWith("content://") || track.contentUri.startsWith("file://"))
    val ranked = rankedEligible.filter(::eligible).distinctBy { it.id }
    val result = mutableListOf<TrackEntity?>()
    proposed.forEachIndexed { index, raw ->
        val track = raw?.takeIf(::eligible)
        val repeated = track?.takeIf { candidate -> result.takeLast(2).let { previous ->
            previous.size == 2 && previous.all { it?.id == candidate.id }
        } }
        val selected = if (repeated == null) track else {
            val alternatives = ranked.filter { it.id != repeated.id && it.contentUri != repeated.contentUri && !excludedAt(index, it) }
            alternatives.firstOrNull { it.artist.equals(repeated.artist, true) }
                ?: alternatives.firstOrNull { it.album.equals(repeated.album, true) && it.album.isNotBlank() }
                ?: alternatives.firstOrNull { it.genre.equals(repeated.genre, true) && it.genre.isNotBlank() }
                ?: alternatives.firstOrNull()
        }
        result += selected
    }
    return result
}

internal fun buildReplayStoryboard(report: ReplayReport, library: List<TrackEntity>): List<TrackEntity?> {
    val ranked = report.songs.flatMap { it.tracks } + library.sortedWith(
        compareByDescending<TrackEntity> { it.playCount }.thenBy { it.id })
    val top = report.songs.firstOrNull()?.tracks?.firstOrNull()
    return deduplicateReplayTracks(randomizedReplayTracks(report, library), ranked) { index, candidate ->
        index == 3 && (candidate.id == top?.id || candidate.contentUri == top?.contentUri)
    }
}

/** Nine-card experience; the legacy six-card proposal remains compatible with existing consumers. */
internal fun buildNeoReplayStoryboard(report: ReplayReport, library: List<TrackEntity>): List<TrackEntity?> {
    val songs = report.songs.flatMap { it.tracks }
    val top = songs.firstOrNull()
    val proposed = listOf(top, top,
        songs.firstOrNull { it.genre.equals(report.genres.firstOrNull()?.name, true) },
        top, report.artists.firstOrNull()?.tracks?.firstOrNull(),
        report.albums.firstOrNull()?.tracks?.firstOrNull(), top,
        report.artists.getOrNull(1)?.tracks?.firstOrNull(), top)
    return deduplicateReplayTracks(proposed, songs + library.sortedByDescending { it.playCount })
}
