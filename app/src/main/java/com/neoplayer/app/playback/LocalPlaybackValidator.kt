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
        val state = LocalAudioAccess.availability(context, current.contentUri)
        if (current.id > 0 && current.availability != state) tracks.setAvailability(current.id, state)
        current.copy(availability = state).takeIf { state == LibraryAvailability.AVAILABLE }
    }
}
