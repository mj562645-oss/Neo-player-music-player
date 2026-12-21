package com.neoplayer.app.data.media

import androidx.room.withTransaction
import com.neoplayer.app.data.local.NeoPlayerDatabase
import com.neoplayer.app.data.local.PlaylistEntity

internal suspend fun NeoPlayerDatabase.saveGeneratedMixAsNewPlaylist(mix: NeoGeneratedMix): Int =
    withTransaction {
        val trackDao = trackDao()
        val playlistDao = playlistDao()
        val eligibleIds = trackDao.getAllTracksOnce()
            .asSequence()
            .filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }
            .map { it.id }
            .toSet()
        val trackIds = mix.tracks.map { it.id }.distinct().filter { it in eligibleIds }
        if (trackIds.isEmpty()) return@withTransaction 0

        val playlistId = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = mix.title,
                description = mix.description,
                artworkUri = mix.tracks.firstOrNull { it.id in trackIds }?.artworkUri,
                moodCategory = mix.moodCategory
            )
        )
        playlistDao.appendUnique(playlistId, trackIds)
    }
