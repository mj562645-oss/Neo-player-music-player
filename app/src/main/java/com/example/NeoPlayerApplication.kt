package com.example

import android.app.Application
import com.example.data.local.NeoPlayerDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.media.EmbeddedLyricsRepository
import com.example.data.media.EnrichmentRepository
import com.example.data.media.MediaStoreScanner
import com.example.data.media.TagEditorRepository
import com.example.data.media.YouTubeAudioRepository
import com.example.playback.PlaybackController
import com.example.playback.QueueManager

class AppContainer(application: Application) {
    val database: NeoPlayerDatabase = NeoPlayerDatabase.getInstance(application)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(application)
    val scanner: MediaStoreScanner = MediaStoreScanner(
        context = application,
        trackDao = database.trackDao(),
        albumDao = database.albumDao(),
        artistDao = database.artistDao(),
        lyricsDao = database.lyricsDao(),
        playlistDao = database.playlistDao()
    )
    val embeddedLyricsRepository: EmbeddedLyricsRepository = EmbeddedLyricsRepository(
        context = application,
        trackDao = database.trackDao(),
        lyricsDao = database.lyricsDao()
    )
    val tagEditorRepository: TagEditorRepository = TagEditorRepository(
        context = application,
        trackDao = database.trackDao(),
        lyricsDao = database.lyricsDao(),
        scanner = scanner
    )
    val enrichmentRepository: EnrichmentRepository = EnrichmentRepository(
        context = application,
        trackDao = database.trackDao(),
        lyricsDao = database.lyricsDao(),
        artistDao = database.artistDao(),
        radarDao = database.artistRadarDao(),
        playlistDao = database.playlistDao(),
        historyDao = database.listeningHistoryDao(),
        tagEditor = tagEditorRepository,
        scanner = scanner
    )
    val youTubeAudioRepository: YouTubeAudioRepository = YouTubeAudioRepository(
        context = application,
        trackDao = database.trackDao(),
        lyricsDao = database.lyricsDao(),
        mediaStoreScanner = scanner,
        enrichmentRepository = enrichmentRepository
    )
    val queueManager: QueueManager = QueueManager(database.queueDao())
    val playbackController: PlaybackController = PlaybackController(
        context = application,
        trackDao = database.trackDao(),
        queueDao = database.queueDao(),
        preferencesRepository = preferencesRepository
    )
}

class NeoPlayerApplication : Application() {
    lateinit var container: AppContainer
        private set

    val database: NeoPlayerDatabase get() = container.database
    val preferencesRepository: PreferencesRepository get() = container.preferencesRepository

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
