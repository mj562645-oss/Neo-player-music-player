package com.neoplayer.app

import android.app.Application
import com.neoplayer.app.data.local.NeoPlayerDatabase
import com.neoplayer.app.data.local.PreferencesRepository
import com.neoplayer.app.data.media.EmbeddedLyricsRepository
import com.neoplayer.app.data.media.EnrichmentRepository
import com.neoplayer.app.data.media.MediaStoreScanner
import com.neoplayer.app.data.media.TagEditorRepository
import com.neoplayer.app.data.media.DownloadManager
import com.neoplayer.app.data.media.OnlineMusicRepository
import com.neoplayer.app.data.media.OpenCatalogRepository
import com.neoplayer.app.playback.PlaybackController
import com.neoplayer.app.playback.QueueManager

class AppContainer(application: Application) {
    val audioEffects = com.neoplayer.app.playback.AudioEffectsController()
    /** Kept so ViewModels can reach ContentResolver for MediaStore deletions. */
    val appContext: android.content.Context = application.applicationContext
    val database: NeoPlayerDatabase = NeoPlayerDatabase.getInstance(application)
    val intelligence = com.neoplayer.app.data.media.NeoIntelligenceRepository(database, application)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(application)
    private val resumeScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    internal val resumeWriter by lazy {
        com.neoplayer.app.playback.PlaybackResumeWriter(resumeScope, { snapshot ->
            preferencesRepository.savePlaybackCheckpoint(snapshot.trackId, snapshot.index, snapshot.positionMs)
        }, { android.util.Log.w("NeoResume", "Could not save playback checkpoint") })
    }
    val scanner: MediaStoreScanner = MediaStoreScanner(
        context = application,
        trackDao = database.trackDao(),
        albumDao = database.albumDao(),
        artistDao = database.artistDao(),
        lyricsDao = database.lyricsDao(),
        playlistDao = database.playlistDao(),
        database = database
    )
    val fileOperations = com.neoplayer.app.data.media.LibraryFileOperations(
        database, scanner, com.neoplayer.app.data.media.AndroidAudioFileAccess(application),
        onConfirmedDelete = { uri, id -> playbackController.removeConfirmedDeletedTrack(android.net.Uri.parse(uri), id.toString()) }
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
    /**
     * The Download Manager owns every save-to-disk operation (queue, pause/resume, history,
     * duplicate detection) and refuses any provider that does not authorise downloads.
     */
    val downloadManager: DownloadManager = DownloadManager(
        context = application,
        downloadDao = database.downloadDao(),
        trackDao = database.trackDao(),
        lyricsDao = database.lyricsDao(),
        mediaStoreScanner = scanner,
        enrichmentRepository = enrichmentRepository
    )

    /** Discovery + playback over licensed, key-free public catalogues. */
    val onlineMusicRepository: OnlineMusicRepository = OnlineMusicRepository(
        catalog = OpenCatalogRepository(),
        downloads = downloadManager,
        trackDao = database.trackDao()
    )
    val queueManager: QueueManager = QueueManager(database.queueDao())
    val playbackController: PlaybackController = PlaybackController(
        context = application,
        trackDao = database.trackDao(),
        queueDao = database.queueDao(),
        preferencesRepository = preferencesRepository,
        intelligence = intelligence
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
        container.scanner.startWatchingDirectories()
        com.neoplayer.app.data.media.LibrarySyncScheduler.install(this)
    }
}
