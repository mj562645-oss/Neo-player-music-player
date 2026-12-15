package com.neoplayer.app.playback

import android.content.Context
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LibraryAvailability
import com.neoplayer.app.data.media.LocalAudioAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared preflight for start, restore, enqueue and service-driven automatic transitions. */
class LocalPlaybackValidator(private val context: Context, private val tracks: TrackDao) {
    suspend fun validate(track: TrackEntity): TrackEntity? = withContext(Dispatchers.IO) {
        val current = if (track.id > 0) tracks.getTrackById(track.id) ?: return@withContext null else track
        if (current.isExcluded || current.availability == "TRASHED") return@withContext null
        val state = LocalAudioAccess.availability(context, current.contentUri)
        if (current.id > 0 && current.availability != state) tracks.setAvailability(current.id, state)
        current.copy(availability = state).takeIf { state == LibraryAvailability.AVAILABLE }
    }
}

/** Preserve occurrence order and the selected occurrence, even when a queue repeats a track. */
internal fun retainAvailableQueue(
    tracks: List<TrackEntity>, selectedIndex: Int, current: Map<Long, TrackEntity>
): Pair<List<TrackEntity>, Int> {
    val surviving = tracks.mapIndexedNotNull { index, row ->
        val available = if (row.id <= 0) row else current[row.id]?.takeIf { it.availability == LibraryAvailability.AVAILABLE && !it.isExcluded }
        available?.let { index to it }
    }
    return surviving.map { it.second } to surviving.indexOfFirst { it.first == selectedIndex }
}
