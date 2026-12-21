package com.neoplayer.app.playback

import com.neoplayer.app.data.local.QueueDao
import com.neoplayer.app.data.local.QueueTrackRow
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.flow.Flow

class QueueManager(private val queueDao: QueueDao) {
    val queueFlow: Flow<List<QueueTrackRow>> = queueDao.observeQueue()

    suspend fun getQueueTracks(): List<TrackEntity> = queueDao.getQueueTracksOnce()

    suspend fun replaceQueue(tracks: List<TrackEntity>) {
        queueDao.replaceQueue(tracks.map { it.id })
    }

    suspend fun clearQueue() {
        queueDao.clearQueue()
    }
}
