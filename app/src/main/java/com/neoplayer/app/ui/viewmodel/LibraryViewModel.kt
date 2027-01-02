package com.neoplayer.app.ui.viewmodel

import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.room.withTransaction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.neoplayer.app.AppContainer
import com.neoplayer.app.data.local.AlbumEntity
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.ArtistRadarEntity
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.PlaylistTrackCrossRef
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.data.media.ArtistDiscographyRelease
import com.neoplayer.app.data.media.ArtistProfileDetails
import com.neoplayer.app.data.media.DiscographyRemoteTrack
import com.neoplayer.app.data.media.DownloadEntry
import com.neoplayer.app.data.media.DownloadManager
import com.neoplayer.app.data.media.OnlineTrack
import com.neoplayer.app.data.media.EnrichmentDiff
import com.neoplayer.app.data.media.EnrichmentRepository
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.data.media.NeoSonicCurator
import com.neoplayer.app.data.media.SongDescription
import com.neoplayer.app.data.media.SongMatchCandidate
import com.neoplayer.app.data.media.TagEditRequest
import com.neoplayer.app.data.media.TagWriteResult
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.BackgroundStyle
import com.neoplayer.app.ui.theme.CornerStyle
import com.neoplayer.app.ui.theme.FontPreset
import com.neoplayer.app.ui.theme.GlassPhaserMode
import com.neoplayer.app.ui.theme.GlassStyle
import com.neoplayer.app.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

data class AutoFixBatchState(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val fixedCount: Int = 0,
    val currentSongTitle: String = ""
)

enum class SortField(val label: String) {
    DATE_ADDED("Date Added"),
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    DURATION("Duration"),
    PLAY_COUNT("Play Count")
}

sealed interface LibraryUiEvent {
    data class Message(val text: String) : LibraryUiEvent
    data class ShareAudioReady(val intent: android.content.Intent, val sharedCount: Int, val skippedCount: Int) : LibraryUiEvent
    data class ExportReady(val file: File) : LibraryUiEvent
    data class WritePermissionNeeded(val intentSender: IntentSender, val pendingRequest: TagEditRequest) : LibraryUiEvent
    data class BatchWritePermissionNeeded(val intentSender: IntentSender) : LibraryUiEvent
    /** Android 11+ asks the system to confirm erasing files we did not create. */
    data class DeletePermissionNeeded(val intentSender: IntentSender, val operationId: String, val requestToken: String) : LibraryUiEvent
    /** Ask for notifications once the library has been filled, never before. */
    data object RequestNotificationPermission : LibraryUiEvent
}

class LibraryViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val songUiSnapshots = com.neoplayer.app.data.media.SongUiSnapshotStore(File(container.appContext.cacheDir,"song-ui"))
    private var retainedSelection: com.neoplayer.app.data.media.SongSelection? = null
    suspend fun checkpointSelection(selection: com.neoplayer.app.data.media.SongSelection) {
        retainedSelection = selection
        withContext(Dispatchers.IO) { songUiSnapshots.saveSelection(selection) }
    }
    suspend fun restoreSelection(reference: String): com.neoplayer.app.data.media.SongSelection? =
        retainedSelection?.takeIf { it.checkpointKey == reference } ?: songUiSnapshots.load(reference)
    suspend fun snapshotCollection(ids: List<Long>): String = songUiSnapshots.saveCollection(ids)
    suspend fun loadCollection(reference: String): List<Long>? = songUiSnapshots.load(reference)?.sourceIds

    private val db = container.database
    private val trackDao = db.trackDao()
    private val albumDao = db.albumDao()
    private val artistDao = db.artistDao()
    private val playlistDao = db.playlistDao()
    private val lyricsDao = db.lyricsDao()
    private val historyDao = db.listeningHistoryDao()
    private val radarDao = db.artistRadarDao()
    private val prefsRepo = container.preferencesRepository
    private val scanner = container.scanner
    val librarySyncSummary = scanner.syncSummary
    private val tagEditor = container.tagEditorRepository
    private val enrichment = container.enrichmentRepository
    private val contentResolver = container.appContext.contentResolver

    private companion object {
        /** One catalogue lookup should never hold the whole batch hostage. */
        const val SEARCH_TIMEOUT_MS = 20_000L
        /** A single tag/cover/lyrics write gets this long before we move to the next song. */
        const val WRITE_TIMEOUT_MS = 45_000L
    }
    private val downloadManager: DownloadManager = container.downloadManager
    private val onlineMusic = container.onlineMusicRepository

    val libraryReady = MutableStateFlow(false)
    val allTracks: StateFlow<List<TrackEntity>> = trackDao.observeAllTracks()
        .onEach { libraryReady.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAlbums: StateFlow<List<AlbumEntity>> = albumDao.observeAllAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allArtists: StateFlow<List<ArtistEntity>> = artistDao.observeAllArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val followedArtists: StateFlow<List<ArtistEntity>> = artistDao.observeFollowedArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlistMembers = playlistDao.observeAvailableMembers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggleSidebarPin(key: String) { viewModelScope.launch {
        try { prefsRepo.toggleSidebarPin(key) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { _events.emit(LibraryUiEvent.Message("Could not save this pin. Try again.")) }
    } }

    val allPlaylists: StateFlow<List<PlaylistEntity>> = playlistDao.observeAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favouriteTracks: StateFlow<List<TrackEntity>> = trackDao.observeFavouriteTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<TrackEntity>> = trackDao.observeRecentTracks(25)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val heavyRotationTracks: StateFlow<List<TrackEntity>> = trackDao.observeHeavyRotation(25)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val replayEvents = db.playEventDao().observeWindow(0, Long.MAX_VALUE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningHistory: StateFlow<List<ListeningHistoryEntity>> = historyDao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val radarItems: StateFlow<List<ArtistRadarEntity>> = radarDao.observeAllRadarItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadRadarCount: StateFlow<Int> = radarDao.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    /**
     * Spotify-style "Made for you by Neo" personalized mood & real-life situation mixes!
     */
    private val mixRefreshes = MutableStateFlow(0L)
    private var reportedMixRefresh = 0L
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val madeForYouMixes: StateFlow<List<NeoGeneratedMix>> = combine(
        allTracks, db.intelligenceDao().observeStats().map { rows -> rows.map { it.copy(listenedMs=0) } }.distinctUntilChanged(), db.intelligenceDao().observeState(), mixRefreshes
    ) { _, _, _, request -> request }.debounce(250)
        .mapRecovering(onFailure={ _events.emit(LibraryUiEvent.Message("Could not refresh offline mixes. Your playlists are unchanged; keeping the last successful recommendations. Retry Refresh Neo Vibes.")) }) { request ->
            container.intelligence.mixes().also { mixes ->
                if(request>reportedMixRefresh) {
                    reportedMixRefresh=request
                    _events.emit(LibraryUiEvent.Message("Refreshed ${mixes.size} offline mixes"))
                }
            }
        }
        .combine(allTracks) { mixes, current -> com.neoplayer.app.data.media.accessibleMixes(mixes,current) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val generationHistory = db.intelligenceDao().observeRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val previewCoordinator = PlaylistPreviewCoordinator(viewModelScope) { prompt ->
        container.intelligence.generate(com.neoplayer.app.data.media.LocalPlaylistParser.parse(prompt))
    }
    val playlistPreviewState = previewCoordinator.state
    fun previewPlaylist(prompt: String) = previewCoordinator.preview(prompt)
    suspend fun explainSong(id: Long): String = container.intelligence.explain(id)
    fun clearPlaylistPreview() = previewCoordinator.clear()

    /** Only ever nudge for the notification grant once per process. */
    private var notificationsNudged = false

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isEnriching = MutableStateFlow(false)
    val isEnriching: StateFlow<Boolean> = _isEnriching.asStateFlow()

    private val _isRadarSyncing = MutableStateFlow(false)
    val isRadarSyncing: StateFlow<Boolean> = _isRadarSyncing.asStateFlow()

    private val _enrichmentDiff = MutableStateFlow<EnrichmentDiff?>(null)
    val enrichmentDiff: StateFlow<EnrichmentDiff?> = _enrichmentDiff.asStateFlow()

    // Multi-candidate interactive song search (20–45+ options)
    private val _candidateMatches = MutableStateFlow<List<SongMatchCandidate>>(emptyList())
    val candidateMatches: StateFlow<List<SongMatchCandidate>> = _candidateMatches.asStateFlow()
    private val _candidateSearchNotice = MutableStateFlow<String?>(null)
    val candidateSearchNotice: StateFlow<String?> = _candidateSearchNotice.asStateFlow()

    private val _isSearchingCandidates = MutableStateFlow(false)
    val isSearchingCandidates: StateFlow<Boolean> = _isSearchingCandidates.asStateFlow()

    /** "This song is…" line for the currently open metadata sheet, filled from Deezer. */
    private val _songDescription = MutableStateFlow(SongDescription())
    val songDescription: StateFlow<SongDescription> = _songDescription.asStateFlow()

    // Real artist portrait + full discography state
    private val _artistProfileDetails = MutableStateFlow<ArtistProfileDetails?>(null)
    val artistProfileDetails: StateFlow<ArtistProfileDetails?> = _artistProfileDetails.asStateFlow()

    private val _isLoadingArtistProfile = MutableStateFlow(false)
    val isLoadingArtistProfile: StateFlow<Boolean> = _isLoadingArtistProfile.asStateFlow()

    // One-Tap Auto-Fix All Songs live batch state
    private val _autoFixBatchState = MutableStateFlow(AutoFixBatchState())
    val autoFixBatchState: StateFlow<AutoFixBatchState> = _autoFixBatchState.asStateFlow()
    private var autoFixJob: Job? = null
    private var pendingBatchTracks: List<TrackEntity> = emptyList()

    // Interactive Artist Discography Release Tracklist + Stream/Download state
    private val _selectedDiscographyRelease = MutableStateFlow<ArtistDiscographyRelease?>(null)
    val selectedDiscographyRelease: StateFlow<ArtistDiscographyRelease?> = _selectedDiscographyRelease.asStateFlow()

    private val _discographyReleaseTracks = MutableStateFlow<List<DiscographyRemoteTrack>>(emptyList())
    val discographyReleaseTracks: StateFlow<List<DiscographyRemoteTrack>> = _discographyReleaseTracks.asStateFlow()

    private val _isLoadingDiscographyTracks = MutableStateFlow(false)
    val isLoadingDiscographyTracks: StateFlow<Boolean> = _isLoadingDiscographyTracks.asStateFlow()

    private val _isResolvingOnlineStream = MutableStateFlow(false)
    val isResolvingOnlineStream: StateFlow<Boolean> = _isResolvingOnlineStream.asStateFlow()

    /** Which catalogue result is currently being resolved, so only its row shows a spinner. */
    private val _resolvingVideoId = MutableStateFlow<String?>(null)
    val resolvingVideoId: StateFlow<String?> = _resolvingVideoId.asStateFlow()

    /** Per-result playback failure, shown inline on the search/artist row. */
    private val _streamingErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val streamingErrors: StateFlow<Map<String, String>> = _streamingErrors.asStateFlow()

    fun clearStreamingError(trackKey: String) {
        _streamingErrors.update { it - trackKey }
    }

    // Catalogue discovery (licensed providers only) & Download Manager state
    private val _onlineSearchResults = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val onlineSearchResults: StateFlow<List<OnlineTrack>> = _onlineSearchResults.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _artistOnlineResults = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val artistOnlineResults: StateFlow<List<OnlineTrack>> = _artistOnlineResults.asStateFlow()

    private val _isSearchingArtistOnline = MutableStateFlow(false)
    val isSearchingArtistOnline: StateFlow<Boolean> = _isSearchingArtistOnline.asStateFlow()

    /** Live Download Manager queue + history, keyed by stable request key. */
    val downloadEntries: StateFlow<List<DownloadEntry>> = downloadManager.entries

    /** Per-result download state for the search/artist rows. */
    val activeDownloads: StateFlow<Map<String, DownloadEntry>> = downloadManager.entries
        .map { list -> list.associateBy { it.requestKey } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _events = MutableSharedFlow<LibraryUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LibraryUiEvent> = _events.asSharedFlow()

    fun observeTracksForAlbum(albumTitle: String, artistName: String = ""): Flow<List<TrackEntity>> =
        trackDao.observeTracksByAlbum(albumTitle, artistName)

    fun observeTracksForArtist(artistName: String): Flow<List<TrackEntity>> =
        trackDao.observeTracksByArtist(artistName)

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> =
        playlistDao.observePlaylistById(playlistId)

    fun observeTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        playlistDao.observeTracksForPlaylist(playlistId)

    fun observeLyricsForTrack(trackId: Long): Flow<LyricsEntity?> =
        lyricsDao.observeLyricsForTrack(trackId)

    fun observeRadarForArtist(artistName: String): Flow<List<ArtistRadarEntity>> =
        radarDao.observeRadarForArtist(artistName)

    /**
     * Watches device music directories & MediaStore in real time so new songs dropped into folders
     * are automatically added to the library, enriched, and curated!
     */
    /**
     * Called the moment audio access is granted - from the permission result, or on any launch where
     * the grant is already held.
     *
     * This is the whole "my songs just appear" flow: index what is on the device now, then keep
     * watching for anything added later. It is idempotent, so being called on every resume costs a
     * cursor walk over a settled library and nothing more.
     */
    fun onAudioAccessGranted() {
        viewModelScope.launch { prefsRepo.setAudioPermissionAllowed(true) }
        enableAutoDirectoryWatching()
        scanMediaStore()
        notificationPermissionNudge()
    }

    /** Records a refusal so the prompt is not repeated on every launch. */
    fun onAudioAccessDenied() {
        viewModelScope.launch { prefsRepo.setAudioPermissionAsked(true) }
        onAudioAccessUnavailable()
    }

    fun onAudioAccessUnavailable() {
        com.neoplayer.app.data.media.LibrarySyncScheduler.enqueue(container.appContext)
        viewModelScope.launch(Dispatchers.IO) { scanner.scanDeviceMediaStore() }
    }

    suspend fun rememberAudioPermissionAsked() {
        prefsRepo.setAudioPermissionAsked(true)
    }

    /**
     * A quiet background sweep: the same reconciliation as a manual scan, without the spinner or the
     * completion message. Used when the app returns to the foreground, where a snackbar saying
     * "scanned 40 tracks" every time would be noise.
     */
    fun refreshLibraryQuietly() {
        if (_isScanning.value) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { scanner.scanDirectoriesAndMediaStore() }
        }
    }

    /**
     * The notification permission is worth having (the media notification is how playback is
     * controlled from outside the app), but it must not be the second dialog someone sees before
     * they have heard a single song. It is asked for once, after the library has been filled.
     */
    private fun notificationPermissionNudge() {
        if (notificationsNudged) return
        notificationsNudged = true
        viewModelScope.launch {
            delay(2_500L)
            _events.emit(LibraryUiEvent.RequestNotificationPermission)
        }
    }

    fun enableAutoDirectoryWatching() {
        scanner.startWatchingDirectories { summary ->
            if (summary.newlyImportedIds.isEmpty()) return@startWatchingDirectories
            viewModelScope.launch {
                _events.emit(
                    LibraryUiEvent.Message(
                        "Auto-added ${summary.newlyImportedIds.size} new song(s) from music folder"
                    )
                )
                if (preferences.value.autoEnrichOnImport) {
                    autoEnrichMissing()
                } else {
                    runCatching { enrichment.syncArtistPortraitsAndReleases(preferences.value.radarRegion) }
                    runCatching { enrichment.curateMadeForYouPlaylists() }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (trackDao.getAllTracksOnce().isNotEmpty()) {
                val summary = runCatching { scanner.scanDirectoriesAndMediaStore() }.getOrNull()
                if (summary != null && summary.newlyImportedIds.isNotEmpty()) {
                    _events.emit(
                        LibraryUiEvent.Message(
                            "Auto-detected ${summary.newlyImportedIds.size} new song(s) in your folders"
                        )
                    )
                }
                runCatching {
                    enrichment.syncArtistPortraitsAndReleases(
                        region = preferences.value.radarRegion,
                        postDeviceNotification = preferences.value.radarDeviceNotifications
                    )
                }
                runCatching { enrichment.curateMadeForYouPlaylists() }
            }
        }
    }

    fun scanMediaStore() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val summary = try {
                scanner.scanDirectoriesAndMediaStore(force = true)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) {
                _events.emit(LibraryUiEvent.Message("Library rescan could not complete. Your saved library data was kept."))
                return@launch
            } finally {
                // The spinner is the thing the listener is waiting on; it must clear even if the
                // scan throws, otherwise the library looks stuck until the app restarts.
                _isScanning.value = false
            }
            // Say how many tracks are in the library now, a number that means something, rather than
            // how many rows happened to be rewritten by this pass.
            _events.emit(
                LibraryUiEvent.Message(
                    (when (summary.status) {
                        "PERMISSION_REQUIRED" -> "Audio permission is needed. Saved playlists and history were kept."
                        "INCOMPLETE" -> "Library check incomplete; unavailable storage will be checked again."
                        "STORAGE_UNAVAILABLE" -> "Storage disconnected. Your saved playlists and history were kept."
                        else -> "Rescan complete · ${summary.totalScanned} playable tracks"
                    }) +
                        if (summary.newlyImportedIds.isNotEmpty()) {
                            " · ${summary.newlyImportedIds.size} new"
                        } else ""
                )
            )
            enableAutoDirectoryWatching()
            if (preferences.value.autoEnrichOnImport && summary.newlyImportedIds.isNotEmpty()) {
                autoEnrichMissing()
            } else {
                launch(Dispatchers.IO) {
                    runCatching {
                        enrichment.syncArtistPortraitsAndReleases(
                            region = preferences.value.radarRegion,
                            postDeviceNotification = preferences.value.radarDeviceNotifications
                        )
                    }
                    runCatching { enrichment.curateMadeForYouPlaylists() }
                }
            }
        }
    }

    fun importAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            val summary = scanner.importAudioUris(uris)
            _isScanning.value = false
            _events.emit(LibraryUiEvent.Message("Imported ${summary.totalScanned} audio files"))
            if (preferences.value.autoEnrichOnImport && summary.newlyImportedIds.isNotEmpty()) {
                autoEnrichMissing()
            } else {
                launch(Dispatchers.IO) {
                    runCatching { enrichment.syncArtistPortraitsAndReleases(preferences.value.radarRegion) }
                    runCatching { enrichment.curateMadeForYouPlaylists() }
                }
            }
        }
    }

    fun importM3uPlaylist(uri: Uri) {
        viewModelScope.launch {
            val result = runCatching { scanner.importM3uPlaylist(uri) }.getOrNull()
            if (result != null) {
                _events.emit(
                    LibraryUiEvent.Message(
                        "Imported .m3u playlist \"${result.playlistName}\" (${result.matchedCount}/${result.totalEntries} songs matched)"
                    )
                )
            } else {
                _events.emit(LibraryUiEvent.Message("Failed to import .m3u playlist file"))
            }
        }
    }

    fun setSongsFavourite(ids: List<Long>, favourite: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                db.withTransaction { ids.filter { it>0 }.distinct().chunked(400).forEach { trackDao.setAvailableFavourites(it,favourite) } }
            } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(_: Exception) { _events.emit(LibraryUiEvent.Message("Could not update selected favourites. Try again.")) }
        }
    }

    fun toggleFavourite(trackId: Long, currentFav: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            trackDao.setFavourite(trackId, !currentFav)
        }
    }

    fun toggleArtistFollow(artistName: String, currentlyFollowed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            artistDao.setFollowed(artistName, !currentlyFollowed)
        }
    }

    suspend fun createPlaylistWithSongs(name: String, description: String, selectedIds: List<Long>): Boolean = withContext(Dispatchers.IO) {
        if (name.isBlank() || selectedIds.isEmpty()) return@withContext false
        try {
            db.withTransaction {
                val valid = selectedIds.distinct().mapNotNull { trackDao.getTrackById(it) }
                    .filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }
                check(valid.isNotEmpty()) { "Selected songs are no longer available" }
                val id = playlistDao.insertPlaylist(PlaylistEntity(name = name.trim().take(200),
                    description = description.trim().take(2000), artworkUri = valid.first().artworkUri))
                playlistDao.appendUnique(id, valid.map { it.id })
            }
            _events.emit(LibraryUiEvent.Message("Playlist created with your selected songs"))
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { false }
    }

    fun createPlaylist(name: String, description: String = "", mood: String = "", initialTrackIds: List<Long> = emptyList()) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = playlistDao.insertPlaylist(
                PlaylistEntity(name = name.trim(), description = description.trim(), moodCategory = mood)
            )
            playlistDao.appendUnique(id, initialTrackIds)
            _events.emit(LibraryUiEvent.Message("Playlist \"$name\" created"))
        }
    }

    /** Save a ranked, user-owned snapshot; never overwrite a playlist based on its title. */
    suspend fun saveReplayPlaylist(name: String, rankedTrackIds: List<Long>): Boolean = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val tracks = rankedTrackIds.distinct().take(100).mapNotNull { trackDao.getTrackById(it) }
                    .filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }
                check(tracks.isNotEmpty()) { "No available Recap tracks" }
                val pid = playlistDao.insertPlaylist(PlaylistEntity(name = name,
                    description = "A snapshot of your Neo Recap rankings. Private, on-device listening history.",
                    artworkUri = tracks.first().artworkUri))
                playlistDao.appendUnique(pid, tracks.map { it.id })
            }
            _events.emit(LibraryUiEvent.Message("Saved \"$name\" to Playlists"))
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) {
            _events.emit(LibraryUiEvent.Message("Could not save Recap. Please try again."))
            false
        }
    }

    fun saveNeoMixAsPlaylist(mix: NeoGeneratedMix) {
        if (mix.tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            // A generated save is always a new user-owned snapshot, never title-based replacement.
            db.withTransaction {
                val pid = playlistDao.insertPlaylist(PlaylistEntity(name=mix.title,description=mix.description,
                    artworkUri=mix.tracks.firstOrNull()?.artworkUri,moodCategory=mix.moodCategory))
                playlistDao.appendUnique(pid,mix.tracks.map { it.id })
            }
            _events.emit(LibraryUiEvent.Message("Saved \"${mix.title}\" to your Playlists"))
        }
    }

    fun curateMadeForYouByNeo() {
        // The feed owns refresh, including success/error and retry; do not start a second generator.
        mixRefreshes.update { it+1 }
    }

    fun renamePlaylist(playlist: PlaylistEntity, newName: String, customArtworkUri: String? = playlist.artworkUri) {
        if (newName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.updatePlaylist(playlist.copy(name = newName.trim(), artworkUri = customArtworkUri))
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.clearPlaylistTracks(playlist.id)
            playlistDao.deletePlaylist(playlist)
        }
    }

    fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = playlistDao.appendUnique(playlistId, trackIds)
            _events.emit(LibraryUiEvent.Message("Added $added new song(s); existing members kept in order"))
        }
    }

    fun removeTracksFromPlaylist(playlistId: Long, ids: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = db.withTransaction { ids.distinct().chunked(500).sumOf { playlistDao.removeMembers(playlistId, it) } }
            _events.emit(LibraryUiEvent.Message("Removed $count song(s) from this playlist. Files untouched."))
        }
    }

    fun shareSongs(ids: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = ids.distinct().chunked(500).flatMap { trackDao.getTrackByIds(it) }.associateBy { it.id }
            val result = com.neoplayer.app.data.media.AudioSharing.build(container.appContext, ids.distinct().mapNotNull { current[it] })
            if (result.intent == null) _events.emit(LibraryUiEvent.Message("No accessible audio files could be shared"))
            else _events.emit(LibraryUiEvent.ShareAudioReady(result.intent, result.sharedCount, ids.distinct().size - result.sharedCount))
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    private val _fileOperationBusy=MutableStateFlow(false)
    val fileOperationBusy=_fileOperationBusy.asStateFlow()
    val pendingFileOperations = container.fileOperations.pending
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val excludedTracks = container.fileOperations.excluded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Called only after the explicit Neo confirmation dialog. */
    fun deleteTracks(ids: List<Long>, deleteFiles: Boolean = false) {
        fileOperation { if (deleteFiles) container.fileOperations.start(ids, com.neoplayer.app.data.media.FileAction.DELETE)
            else container.fileOperations.removeFromNeo(ids) }
    }

    fun trashTracks(ids: List<Long>) = fileOperation {
        container.fileOperations.start(ids, com.neoplayer.app.data.media.FileAction.TRASH)
    }
    fun restoreRemovedTracks() = fileOperation { container.fileOperations.restoreRemoved() }
    fun continueFileOperation() = fileOperation(allowPending=true) { container.fileOperations.continuePending() }
    fun cancelFileOperation() = fileOperation(allowPending=true) { container.fileOperations.cancelPending() }
    fun fileConsentResult(id: String, granted: Boolean, token: String) = fileOperation(allowPending=true) {
        container.fileOperations.consentResult(id, granted, token)
    }
    private fun fileOperation(allowPending: Boolean=false,block: suspend () -> com.neoplayer.app.data.media.FileOperationProgress) {
        if(!allowPending && (_fileOperationBusy.value || pendingFileOperations.value.isNotEmpty())) {
            _events.tryEmit(LibraryUiEvent.Message("A file operation is already running; finish or cancel it first"));return
        }
        if(!_fileOperationBusy.compareAndSet(false,true)) return
        viewModelScope.launch {
            try {
                when (val result = block()) {
                    is com.neoplayer.app.data.media.FileOperationProgress.Message -> _events.emit(LibraryUiEvent.Message(result.text))
                    is com.neoplayer.app.data.media.FileOperationProgress.Consent -> _events.emit(
                        LibraryUiEvent.DeletePermissionNeeded(result.sender, result.operationId, result.requestToken))
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) {
                _events.emit(LibraryUiEvent.Message("File operation interrupted. Continue or cancel in Settings; unconfirmed files stay in Neo."))
            } finally { _fileOperationBusy.value=false }
        }
    }

    fun saveTagEdit(request: TagEditRequest, writeToFile: Boolean = true, onDone: (TrackEntity?) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = tagEditor.applyTagEdit(request, writeToFile)) {
                is TagWriteResult.Success -> {
                    onDone(res.updatedTrack)
                    val renamePart = if (res.renamedFile) " & renamed -> ${res.updatedTrack.currentFileName}" else ""
                    val note = if (res.embeddedInFile) {
                        "Embedded tags & lyrics into file$renamePart"
                    } else {
                        "Updated library metadata$renamePart"
                    }
                    _events.emit(LibraryUiEvent.Message(note))
                }
                is TagWriteResult.PermissionRequired -> {
                    _events.emit(LibraryUiEvent.WritePermissionNeeded(res.intentSender, request))
                }
                is TagWriteResult.Error -> {
                    _events.emit(LibraryUiEvent.Message(res.message))
                    onDone(null)
                }
            }
        }
    }

    fun hasUndoSnapshot(trackId: Long): Boolean = tagEditor.hasUndoSnapshot(trackId)

    fun undoTagEdit(trackId: Long, onRestored: (TrackEntity?) -> Unit) {
        viewModelScope.launch {
            val restored = tagEditor.undoLastEdit(trackId)
            onRestored(restored)
            if (restored != null) {
                _events.emit(LibraryUiEvent.Message("Reverted metadata & filename to previous snapshot"))
            }
        }
    }

    /**
     * Searches Apple first, then Deezer, without treating provider failure as no match
     * so the user can browse or manually search to pick the exact song!
     */
    private var candidateSearchJob: Job? = null
    private var candidateSearchGeneration = 0L
    private var candidateDiffInProgress = false

    private fun beginCandidateSearch(): Long {
        val generation = ++candidateSearchGeneration
        candidateSearchJob?.cancel()
        if (candidateDiffInProgress) _isEnriching.value = false
        candidateDiffInProgress = false
        return generation
    }

    fun searchSongCandidates(track: TrackEntity, customQuery: String? = null) {
        val generation = beginCandidateSearch()
        candidateSearchJob = viewModelScope.launch {
            _isSearchingCandidates.value = true
            _candidateMatches.value = emptyList()
            _candidateSearchNotice.value = null
            _enrichmentDiff.value = null
            try {
                val local = EnrichmentRepository.describeLocalSong(track)
                if (!local.isEmpty) _songDescription.value = local
                val report = enrichment.searchTrackCandidatesReport(track, customQuery)
                currentCoroutineContext().ensureActive()
                val list = report.candidates
                _candidateMatches.value = list
                _candidateSearchNotice.value = report.notice ?: if (list.isEmpty())
                    "No matches found in Apple Music or Deezer. Try another search." else null
                val remote = list.firstOrNull { EnrichmentRepository.isTrustedMatch(it) }
                if (remote != null) {
                    _songDescription.value = SongDescription(
                        album = remote.album.takeUnless {
                            it.isBlank() || it.equals("Single", ignoreCase = true)
                        }.orEmpty(),
                        artist = remote.artist,
                        year = remote.year,
                        genre = remote.genre.ifBlank {
                            EnrichmentRepository.inferGenreFromRelease(remote.title, remote.album)
                        }
                    ).mergedWith(local)
                }
                report.notice?.let { _events.emit(LibraryUiEvent.Message(it)) }
                if (report.isComplete && list.isEmpty() && !customQuery.isNullOrBlank()) {
                    _events.emit(LibraryUiEvent.Message("No songs matched \"$customQuery\""))
                }
            } finally {
                if (generation == candidateSearchGeneration) _isSearchingCandidates.value = false
            }
        }
    }

    /**
     * Seeds the "this song is…" line the moment a sheet opens: the device's own tags answer
     * instantly, and if they say nothing useful Deezer is asked once in the background.
     */
    fun describeTrackForSheet(track: TrackEntity) {
        val local = EnrichmentRepository.describeLocalSong(track)
        _songDescription.value = local
        if (local.isEmpty) {
            viewModelScope.launch {
                val remote = runCatching { enrichment.describeSong(track) }.getOrNull()
                if (remote != null && _songDescription.value.isEmpty) _songDescription.value = remote
            }
        }
    }

    fun clearSongCandidates() {
        beginCandidateSearch()
        _isSearchingCandidates.value = false
        _candidateSearchNotice.value = null
        _candidateMatches.value = emptyList()
        _songDescription.value = SongDescription()
    }

    /**
     * Applies the chosen candidate as a complete real-file fix:
     * downloads 600x600 cover art, fetches LRCLIB synced/plain lyrics, embeds tags + lyrics + cover
     * into the audio file, classifies mood/situation, preserves `originalFileName`, and renames the file!
     */
    fun applySelectedCandidateFix(
        track: TrackEntity,
        candidate: SongMatchCandidate,
        onUpdated: (TrackEntity?) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isEnriching.value = true
            val res = enrichment.applyCandidateFixToTrack(track, candidate)
            _isEnriching.value = false
            when (res) {
                is TagWriteResult.Success -> {
                    onUpdated(res.updatedTrack)
                    val renamePart = if (res.renamedFile) " · renamed to ${res.updatedTrack.currentFileName}" else ""
                    _events.emit(
                        LibraryUiEvent.Message(
                            "Fixed tags, embedded lyrics & cover (${candidate.provider})$renamePart"
                        )
                    )
                }
                is TagWriteResult.PermissionRequired -> {
                    val fallbackReq = TagEditRequest(
                        trackId = track.id,
                        title = candidate.title,
                        artist = candidate.artist,
                        album = candidate.album,
                        albumArtist = candidate.albumArtist.ifBlank { candidate.artist },
                        genre = candidate.genre.ifBlank { track.genre },
                        year = if (candidate.year > 0) candidate.year else track.year,
                        trackNumber = if (candidate.trackNumber > 0) candidate.trackNumber else track.trackNumber,
                        moodTag = track.moodTag,
                        renameFile = true
                    )
                    _events.emit(LibraryUiEvent.WritePermissionNeeded(res.intentSender, fallbackReq))
                }
                is TagWriteResult.Error -> {
                    _events.emit(LibraryUiEvent.Message(res.message))
                    onUpdated(null)
                }
            }
        }
    }

    fun fetchAndEmbedLyrics(track: TrackEntity, onResult: ((LyricsEntity?) -> Unit)? = null) {
        viewModelScope.launch {
            _isEnriching.value = true
            val entity = enrichment.fetchLyricsFromLrcLib(track)
            _isEnriching.value = false
            onResult?.invoke(entity)
            if (entity != null) {
                _events.emit(LibraryUiEvent.Message("Fetched LRCLIB lyrics & embedded into audio file"))
            } else {
                _events.emit(LibraryUiEvent.Message("No online lyrics found for \"${track.title}\""))
            }
        }
    }

    fun requestEnrichmentDiff(track: TrackEntity) {
        val generation = beginCandidateSearch()
        candidateSearchJob = viewModelScope.launch {
            candidateDiffInProgress = true
            _isEnriching.value = true
            _isSearchingCandidates.value = true
            _candidateSearchNotice.value = null
            _enrichmentDiff.value = null
            try {
                val report = enrichment.searchTrackCandidatesReport(track)
                _candidateMatches.value = report.candidates
                _candidateSearchNotice.value = report.notice
                report.notice?.let { _events.emit(LibraryUiEvent.Message(it)) }
                if (report.candidates.isEmpty() && !report.isComplete) return@launch
                // Reuse the ranked search: another lookup doubles rate-limit pressure and can
                // disagree with the candidates already shown in the sheet.
                val diff = enrichment.fetchEnrichmentSuggestion(track, report.candidates)
                if (diff == null && report.candidates.isEmpty()) {
                    _events.emit(LibraryUiEvent.Message("No online match found — search manually above"))
                } else {
                    _enrichmentDiff.value = diff
                }
            } finally {
                if (generation == candidateSearchGeneration) {
                    candidateDiffInProgress = false
                    _isSearchingCandidates.value = false
                    _isEnriching.value = false
                }
            }
        }
    }

    fun dismissEnrichmentDiff() {
        _enrichmentDiff.value = null
    }

    /**
     * Bumped whenever a fix rewrote tracks in place.
     *
     * Fixes edit rows and rename files while music may be playing, so whatever is playing is now
     * displaying stale tags. The player is told to re-read the row rather than be restarted - which
     * is the difference between the title updating under the art and the song jumping.
     */
    private val _tracksRewritten = MutableStateFlow(0)
    val tracksRewritten: StateFlow<Int> = _tracksRewritten.asStateFlow()

    /** True while a one-tap fix from Now Playing is in flight, so the button can show it. */
    private val _isAutoFixingTrack = MutableStateFlow(false)
    val isAutoFixingTrack: StateFlow<Boolean> = _isAutoFixingTrack.asStateFlow()

    /**
     * One-tap fix for the song that is playing.
     *
     * The tap is the whole instruction: it looks the track up (Apple first, Deezer second), applies
     * the result only if it clears the catalogue's trust thresholds, and reports what happened. The
     * undo and the manual search stay behind the long press, so choosing those is still possible
     * without them being in the way of the common case.
     *
     * Two deliberate refusals:
     *  - it will not write an identity it is not sure about. A wrong title is worse than a missing
     *    one, because it renames the file as well.
     *  - it does not fail when the file itself cannot be written. The permission flow is raised
     *    instead, so the result is still "fixed" once the system dialog is accepted.
     */
    fun autoFixTrack(
        track: TrackEntity,
        onUpdated: (TrackEntity?) -> Unit = {},
        onNeedsSearch: () -> Unit = {}
    ) {
        if (_isAutoFixingTrack.value) return
        viewModelScope.launch {
            _isAutoFixingTrack.value = true
            try {
                val report = enrichment.searchTrackCandidatesReport(track)
                report.notice?.let { _events.emit(LibraryUiEvent.Message(it)) }
                if (report.candidates.isEmpty() && !report.isComplete) {
                    onNeedsSearch()
                    return@launch
                }
                val diff = enrichment.fetchEnrichmentSuggestion(track, report.candidates)
                currentCoroutineContext().ensureActive()
                if (diff == null) {
                    _events.emit(
                        LibraryUiEvent.Message(
                            "No confident match for \"${track.title}\" — long-press Fix to search manually"
                        )
                    )
                    onNeedsSearch()
                    return@launch
                }
                if (!diff.titleVerified) {
                    _events.emit(
                        LibraryUiEvent.Message(
                            "Only a partial match for \"${track.title}\" — long-press Fix to choose the right one"
                        )
                    )
                    onNeedsSearch()
                    return@launch
                }
                applyEnrichmentDiffInternal(diff, onUpdated)
            } finally {
                _isAutoFixingTrack.value = false
            }
        }
    }

    fun applyEnrichmentDiff(diff: EnrichmentDiff, onUpdated: (TrackEntity?) -> Unit = {}) {
        viewModelScope.launch { applyEnrichmentDiffInternal(diff, onUpdated) }
    }

    private suspend fun applyEnrichmentDiffInternal(
        diff: EnrichmentDiff,
        onUpdated: (TrackEntity?) -> Unit
    ) {
            _isEnriching.value = true
            val res = enrichment.applyEnrichmentDiff(diff)
            _isEnriching.value = false
            _enrichmentDiff.value = null
            when (res) {
                is TagWriteResult.Success -> {
                    onUpdated(res.updatedTrack)
                    // One more track whose tags changed under the player.
                    _tracksRewritten.value += 1
                    val renamePart = if (res.renamedFile) " & renamed -> ${res.updatedTrack.currentFileName}" else ""
                    _events.emit(LibraryUiEvent.Message("Fixed file tags, artwork & lyrics (${diff.sourceLabel})$renamePart"))
                }
                is TagWriteResult.PermissionRequired -> {
                    val req = TagEditRequest(
                        trackId = diff.trackId,
                        title = diff.suggestedTitle,
                        artist = diff.suggestedArtist,
                        album = diff.suggestedAlbum,
                        albumArtist = diff.suggestedArtist,
                        genre = diff.suggestedGenre,
                        year = diff.suggestedYear,
                        trackNumber = diff.suggestedTrackNumber,
                        moodTag = "",
                        newArtworkUri = diff.suggestedArtworkUri,
                        plainLyrics = diff.suggestedPlainLyrics,
                        syncedLrc = diff.suggestedSyncedLrc,
                        renameFile = true
                    )
                    _events.emit(LibraryUiEvent.WritePermissionNeeded(res.intentSender, req))
                }
                is TagWriteResult.Error -> {
                    onUpdated(null)
                    _events.emit(LibraryUiEvent.Message(res.message))
                }
            }
    }

    fun autoEnrichMissing() {
        if (_isEnriching.value || scopedRepairMutex.isLocked) return
        viewModelScope.launch {
            _isEnriching.value = true
            val count = enrichment.autoEnrichMissingTracks()
            _isEnriching.value = false
            _events.emit(LibraryUiEvent.Message("Fixed & embedded tags, lyrics & artwork on $count track(s)"))
        }
    }

    private val scopedRepairMutex = kotlinx.coroutines.sync.Mutex()
    private var scopedConsent: kotlinx.coroutines.CancellableContinuation<Boolean>? = null

    /** Screen snapshots only; this path never calls autoFixAllSongs or global post-pass jobs. */
    suspend fun repairCollection(ids: List<Long>, artist: String?, progress: (Int, Int) -> Unit): String {
        if (!scopedRepairMutex.tryLock()) return "A collection repair is already running"
        try {
            if (_autoFixBatchState.value.isRunning || pendingBatchTracks.isNotEmpty() || _isEnriching.value) return "Wait for the current library repair to finish"
            val targets = ids.filter { it > 0 }.distinct().chunked(400).flatMap { trackDao.getTrackByIds(it) }
            if (targets.isEmpty()) return "No accessible local tracks to fix"
            val sender = withContext(Dispatchers.IO) { tagEditor.createBatchWriteConsentIfNeeded(targets) }
            if (sender != null) {
                val granted = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { continuation ->
                    scopedConsent = continuation
                    continuation.invokeOnCancellation { scopedConsent = null }
                    viewModelScope.launch { _events.emit(LibraryUiEvent.BatchWritePermissionNeeded(sender)) }
                }
                if (!granted) return "File write permission cancelled — no tracks changed"
            }
            val result = com.neoplayer.app.data.media.runScopedTrackRepair(targets.map { it.id },
                load = { trackDao.getTrackById(it) }, repair = { original ->
                    val local = withContext(Dispatchers.IO) {
                        try { enrichment.rereadScopedTags(original) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (_: Exception) { original }
                    }
                    val candidate = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { enrichment.searchTrackCandidatesReport(local) }
                        ?.candidates?.firstOrNull()?.takeIf { EnrichmentRepository.isTrustedMatch(it) }
                    if (candidate == null) local != original
                    else {
                        val write = withTimeoutOrNull(WRITE_TIMEOUT_MS) { enrichment.applyCandidateFixToTrack(local, candidate, scoped = true) }
                        (write is TagWriteResult.Success && write.embeddedInFile) || local != original
                    }
                }, progress = progress)
            val after = targets.mapNotNull { trackDao.getTrackById(it.id) }
            scanner.refreshScopedCollections(targets, after)
            if (artist != null) withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                try { enrichment.refreshScopedArtistPortrait(artist) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { /* Tags are saved; an unavailable portrait must not undo success. */ }
            }
            _tracksRewritten.value += 1
            return result.message
        } finally { scopedConsent = null; scopedRepairMutex.unlock() }
    }

    fun declinePendingRepairConsent() {
        scopedConsent?.let { if (it.isActive) it.resumeWith(Result.success(false)) }
        scopedConsent = null
        pendingBatchTracks = emptyList()
    }

    fun enrichSelectedTracks(tracks: List<TrackEntity>) {
        autoFixAllSongs(tracks)
    }

    /**
     * One-Tap "Auto-Fix All Songs" from the Library Screen Fix icon!
     * Checks Android 11+ batch MediaStore write consent once if needed, then fixes tags,
     * 600x600 cover art, embedded LRCLIB lyrics, mood/situation tags, and filenames across all tracks!
     */
    fun autoFixAllSongs(tracksOverride: List<TrackEntity>? = null) {
        if (_autoFixBatchState.value.isRunning || scopedRepairMutex.isLocked) {
            viewModelScope.launch {
                _events.emit(LibraryUiEvent.Message("Auto-Fix is already running (${_autoFixBatchState.value.completed}/${_autoFixBatchState.value.total})"))
            }
            return
        }
        viewModelScope.launch {
            val targets = tracksOverride
                ?: allTracks.value.takeIf { it.isNotEmpty() }
                ?: withContext(Dispatchers.IO) { trackDao.getAllTracksOnce() }

            if (targets.isEmpty()) {
                _events.emit(LibraryUiEvent.Message("Your music appears automatically after audio access is granted. You can also import audio files."))
                return@launch
            }

            val consentSender = withContext(Dispatchers.IO) {
                tagEditor.createBatchWriteConsentIfNeeded(targets)
            }
            if (consentSender != null) {
                pendingBatchTracks = targets
                _events.emit(LibraryUiEvent.BatchWritePermissionNeeded(consentSender))
            } else {
                executeAutoFixBatch(targets)
            }
        }
    }

    fun resumePendingBatchAutoFix() {
        scopedConsent?.let { scopedConsent = null; if (it.isActive) it.resumeWith(Result.success(true)); return }
        val pending = pendingBatchTracks
        pendingBatchTracks = emptyList()
        if (pending.isNotEmpty()) {
            executeAutoFixBatch(pending)
        }
    }

    fun cancelAutoFixAll() {
        autoFixJob?.cancel()
        autoFixJob = null
        val prev = _autoFixBatchState.value
        _autoFixBatchState.value = AutoFixBatchState()
        _isEnriching.value = false
        viewModelScope.launch {
            _events.emit(
                LibraryUiEvent.Message("Auto-Fix stopped after fixing ${prev.fixedCount} of ${prev.total} song(s)")
            )
        }
    }

    private fun executeAutoFixBatch(targets: List<TrackEntity>) {
        autoFixJob?.cancel()
        autoFixJob = viewModelScope.launch {
            _isEnriching.value = true
            _autoFixBatchState.value = AutoFixBatchState(
                isRunning = true,
                completed = 0,
                total = targets.size,
                fixedCount = 0,
                currentSongTitle = targets.firstOrNull()?.title.orEmpty()
            )
            var fixed = 0
            var incompleteCatalogues = 0
            // Per-song work is wrapped so one bad file (corrupt tags, revoked permission, a
            // metadata write that throws) can never abort the whole run or leave the UI stuck in a
            // "running" state. Every step is also guarded with a timeout.
            for ((index, initialTrack) in targets.withIndex()) {
                if (!isActive) break
                val freshTrack = withContext(Dispatchers.IO) {
                    trackDao.getTrackById(initialTrack.id)
                } ?: initialTrack

                _autoFixBatchState.value = AutoFixBatchState(
                    isRunning = true,
                    completed = index,
                    total = targets.size,
                    fixedCount = fixed,
                    currentSongTitle = "${freshTrack.artist} – ${freshTrack.title}"
                )

                // Trust gate: only a candidate that actually matches this song's title (and scores
                // high enough overall) may rewrite tags. Without this, a wrong hit used to replace
                // the title, artist and album wholesale — the "I'm Upset by Drake" bug.
                val report = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    enrichment.searchTrackCandidatesReport(freshTrack)
                }
                if (report == null || !report.isComplete) incompleteCatalogues++
                val candidate = report?.candidates?.firstOrNull()
                val best = candidate?.takeIf { EnrichmentRepository.isTrustedMatch(it) }
                if (best != null) {
                    val res = withTimeoutOrNull(WRITE_TIMEOUT_MS) {
                        runCatching { enrichment.applyCandidateFixToTrack(freshTrack, best) }.getOrNull()
                    }
                    if (res is TagWriteResult.Success) {
                        fixed++
                    }
                } else {
                    // Even if Deezer had no trusted match, still attempt LRCLIB lyrics embedding.
                    val lrc = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                        runCatching { enrichment.fetchLyricsFromLrcLib(freshTrack) }.getOrNull()
                    }
                    if (lrc != null) fixed++
                }

                _autoFixBatchState.value = AutoFixBatchState(
                    isRunning = true,
                    completed = index + 1,
                    total = targets.size,
                    fixedCount = fixed,
                    currentSongTitle = "${freshTrack.artist} – ${freshTrack.title}"
                )
            }

            // Post-pass extras are best-effort and must not delay the "done" state or throw.
            withTimeoutOrNull(60_000) { runCatching { scanner.rebuildAlbumsAndArtists() } }
            withTimeoutOrNull(120_000) {
                runCatching { enrichment.syncArtistPortraitsAndReleases(preferences.value.radarRegion, false) }
            }
            withTimeoutOrNull(60_000) { runCatching { enrichment.curateMadeForYouPlaylists() } }

            val stillRunning = isActive
            _autoFixBatchState.value = AutoFixBatchState()
            _isEnriching.value = false
            // Let whatever is playing pick up its new tags without interrupting playback.
            _tracksRewritten.value += 1
            _events.emit(
                LibraryUiEvent.Message(
                    if (stillRunning) {
                        "Auto-Fixed $fixed of ${targets.size} song(s) (catalogue tags, covers, embedded lyrics & filenames)" +
                            if (incompleteCatalogues > 0) "; $incompleteCatalogues catalogue lookup(s) incomplete — connection, timeout or provider error; retry later" else ""
                    } else {
                        "Auto-Fix stopped after $fixed of ${targets.size} song(s)"
                    }
                )
            )
        }
    }

    fun loadArtistProfileAndDiscography(artistName: String) {
        viewModelScope.launch {
            _isLoadingArtistProfile.value = true
            _artistProfileDetails.value = null
            _artistOnlineResults.value = emptyList()
            val profile = runCatching { enrichment.fetchArtistDiscography(artistName) }.getOrNull()
            _artistProfileDetails.value = profile
            _isLoadingArtistProfile.value = false
            // Also pre-load licenced catalogue releases for this artist — no sign-in, no key.
            searchArtistOnline(artistName, "$artistName")
        }
    }

    fun openDiscographyRelease(release: ArtistDiscographyRelease) {
        _selectedDiscographyRelease.value = release
        _discographyReleaseTracks.value = emptyList()
        viewModelScope.launch {
            _isLoadingDiscographyTracks.value = true
            val list = runCatching { enrichment.fetchDiscographyReleaseTracks(release) }.getOrDefault(emptyList())
            _discographyReleaseTracks.value = list
            _isLoadingDiscographyTracks.value = false
        }
    }

    fun closeDiscographyRelease() {
        _selectedDiscographyRelease.value = null
        _discographyReleaseTracks.value = emptyList()
    }

    fun playDiscographyRemoteTrack(
        remoteTrack: DiscographyRemoteTrack,
        onReadyToPlay: (List<TrackEntity>, Int) -> Unit
    ) {
        val existingLocal = remoteTrack.localTrack
        if (existingLocal != null) {
            onReadyToPlay(listOf(existingLocal), 0)
            return
        }
        viewModelScope.launch {
            _isResolvingOnlineStream.value = true
            _events.tryEmit(LibraryUiEvent.Message("Loading \"${remoteTrack.title}\"..."))
            val streamTrack = onlineMusic.resolveStreamableTrackForSong(
                title = remoteTrack.title,
                artist = remoteTrack.artistName,
                album = remoteTrack.albumTitle,
                artworkUri = remoteTrack.artworkUrl,
                durationMs = remoteTrack.durationMs
            )
            _isResolvingOnlineStream.value = false
            if (streamTrack != null) {
                onReadyToPlay(listOf(streamTrack), 0)
            } else {
                _events.tryEmit(
                    LibraryUiEvent.Message(
                        "No licensed stream found for \"${remoteTrack.title}\" · " +
                            "publishing catalogues do not permit playback of this recording"
                    )
                )
            }
        }
    }

    fun playEntireDiscographyRelease(
        tracks: List<DiscographyRemoteTrack>,
        onReadyToPlay: (List<TrackEntity>, Int) -> Unit
    ) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            _isResolvingOnlineStream.value = true
            _events.tryEmit(LibraryUiEvent.Message("Preparing release playback..."))
            val playable = mutableListOf<TrackEntity>()
            for (item in tracks.take(15)) {
                val local = item.localTrack
                if (local != null) {
                    playable.add(local)
                } else {
                    val resolved = onlineMusic.resolveStreamableTrackForSong(
                        title = item.title,
                        artist = item.artistName,
                        album = item.albumTitle,
                        artworkUri = item.artworkUrl,
                        durationMs = item.durationMs
                    )
                    if (resolved != null) {
                        playable.add(resolved)
                        if (playable.size == 1 && tracks.size > 1) {
                            onReadyToPlay(playable.toList(), 0)
                        }
                    }
                }
            }
            _isResolvingOnlineStream.value = false
            if (playable.isNotEmpty()) {
                onReadyToPlay(playable, 0)
            } else {
                _events.tryEmit(LibraryUiEvent.Message("No licensed streams available for this release right now"))
            }
        }
    }

    /**
     * Discography rows are Deezer previews, which its licence only allows us to stream — never to
     * save. The button now plays the preview instead of promising a download that cannot happen.
     */
    fun downloadDiscographyTrackToLocalFiles(remoteTrack: DiscographyRemoteTrack) {
        viewModelScope.launch {
            val hits = runCatching {
                onlineMusic.search("${remoteTrack.artistName} ${remoteTrack.title}", limit = 12)
            }.getOrDefault(emptyList())
            val preview = hits.firstOrNull { it.canPlay }
            if (preview == null) {
                _events.emit(
                    LibraryUiEvent.Message(
                        "\"${remoteTrack.title}\" has no Deezer preview available"
                    )
                )
                return@launch
            }
            _events.emit(
                LibraryUiEvent.Message(
                    "Playing the Deezer preview of \"${remoteTrack.title}\" · " +
                        "Deezer previews stream in-app and are never saved"
                )
            )
            val entry = runCatching { onlineMusic.queueDownload(preview) }.getOrNull()
            if (entry == null || entry.status == com.neoplayer.app.data.media.DownloadStatus.FAILED) {
                _events.emit(
                    LibraryUiEvent.Message(
                        entry?.errorMessage?.takeIf { it.isNotBlank() }
                            ?: "Couldn't queue this download"
                    )
                )
            } else {
                _events.emit(LibraryUiEvent.Message("Streaming the preview of \"${remoteTrack.title}\" · ${entry.providerName}"))
            }
        }
    }

    fun downloadEntireDiscographyReleaseToLocalFiles(
        release: ArtistDiscographyRelease,
        tracks: List<DiscographyRemoteTrack>
    ) {
        val missing = tracks.filter { it.localTrack == null }
        if (missing.isEmpty()) {
            viewModelScope.launch {
                _events.emit(LibraryUiEvent.Message("All tracks in \"${release.title}\" are already in Local Files"))
            }
            return
        }
        viewModelScope.launch {
            _events.emit(
                LibraryUiEvent.Message(
                    "Finding Deezer previews for ${missing.size} track(s) in \"${release.title}\"..."
                )
            )
            missing.forEach { tr -> downloadDiscographyTrackToLocalFiles(tr) }
        }
    }


    // ---------------------------------------------------------------------------------------------
    // Catalogue discovery (licensed providers only)
    // ---------------------------------------------------------------------------------------------

    /**
     * Searches Deezer. No sign-in, no API key and no YouTube extraction: results only ever come
     * from the one provider that permits third-party preview playback.
     */
    fun searchOnline(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _onlineSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingOnline.value = true
            val list = runCatching { onlineMusic.search(trimmed, limit = 30) }.getOrDefault(emptyList())
            _onlineSearchResults.value = list
            _isSearchingOnline.value = false
            if (list.isEmpty()) {
                _events.emit(LibraryUiEvent.Message("No Deezer results for \"$trimmed\""))
            }
        }
    }

    fun searchArtistOnline(artistName: String, customQuery: String) {
        val effectiveQuery = customQuery.trim().ifBlank { "$artistName" }
        viewModelScope.launch {
            _isSearchingArtistOnline.value = true
            val list = runCatching { onlineMusic.search(effectiveQuery, limit = 20) }.getOrDefault(emptyList())
            _artistOnlineResults.value = list
            _isSearchingArtistOnline.value = false
        }
    }

    fun playRadarPreview(item: com.neoplayer.app.data.local.ArtistRadarEntity, onReadyToPlay: (TrackEntity) -> Unit) {
        val preview = item.previewUrl?.takeIf { it.startsWith("https://") }
        if (preview == null) {
            _events.tryEmit(LibraryUiEvent.Message("No official preview is available for \"${item.title}\""))
            return
        }
        playOnlineTrack(OnlineTrack(
            id = "radar-${item.id}", providerId = "radar", providerName = "Radar",
            title = item.title, artist = item.artistName,
            artworkUrl = item.artworkUri.orEmpty(), durationMs = 30_000L,
            canPlay = true, isPreview = true, canDownload = false, streamUrl = preview
        ), onReadyToPlay)
    }

    /** Plays a catalogue result through the existing Media3 engine. */
    fun playOnlineTrack(
        item: OnlineTrack,
        onReadyToPlay: (TrackEntity) -> Unit
    ) {
        viewModelScope.launch {
            _isResolvingOnlineStream.value = true
            _resolvingVideoId.value = item.id
            _streamingErrors.update { it - item.id }
            val playable = runCatching { onlineMusic.resolvePlayableTrack(item) }.getOrNull()
            _isResolvingOnlineStream.value = false
            _resolvingVideoId.value = null

            if (playable != null) {
                onReadyToPlay(playable)
            } else {
                val reason = when {
                    item.isDiscoveryOnly || !item.canPlay ->
                        "${item.providerName} only permits catalogue browsing here"
                    else -> "Couldn't start \"${item.title}\""
                }
                _streamingErrors.update { it + (item.id to reason) }
                _events.tryEmit(LibraryUiEvent.Message("$reason · try another result"))
            }
        }
    }

    /** Queues a download for a result whose licence permits it. */
    fun downloadOnlineTrack(item: OnlineTrack) {
        viewModelScope.launch {
            val entry = runCatching { onlineMusic.queueDownload(item) }.getOrNull()
            when {
                entry == null ->
                    _events.emit(LibraryUiEvent.Message("Couldn't queue \"${item.title}\""))
                entry.status == com.neoplayer.app.data.media.DownloadStatus.FAILED ->
                    _events.emit(
                        LibraryUiEvent.Message(
                            entry.errorMessage.ifBlank { "Downloads are not permitted for this source" }
                        )
                    )
                entry.isDuplicate ->
                    _events.emit(
                        LibraryUiEvent.Message("\"${entry.title}\" is already in the download queue or library")
                    )
                else ->
                    _events.emit(LibraryUiEvent.Message("Downloading ${entry.title} · ${entry.providerName}"))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Download Manager controls
    // ---------------------------------------------------------------------------------------------

    fun pauseDownload(id: Long) = viewModelScope.launch { downloadManager.pause(id) }

    fun resumeDownload(id: Long) = viewModelScope.launch { downloadManager.resume(id) }

    fun cancelDownload(id: Long) = viewModelScope.launch { downloadManager.cancel(id) }

    fun retryDownload(id: Long) = viewModelScope.launch { downloadManager.retry(id) }

    fun removeDownloadFromHistory(id: Long, deleteFile: Boolean = false) = viewModelScope.launch {
        downloadManager.removeFromHistory(id, deleteFile)
    }

    fun clearFinishedDownloads() = viewModelScope.launch { downloadManager.clearFinished() }

    fun clearAllDownloads() = viewModelScope.launch { downloadManager.clearAll() }

    private val _storageSummary = MutableStateFlow(com.neoplayer.app.data.media.StorageSummary())
    val storageSummary: StateFlow<com.neoplayer.app.data.media.StorageSummary> = _storageSummary.asStateFlow()

    fun refreshStorageSummary() = viewModelScope.launch {
        _storageSummary.value = runCatching { downloadManager.storageSummary() }
            .getOrDefault(com.neoplayer.app.data.media.StorageSummary())
    }

    fun syncArtistPortraitsNow() {
        if (_isRadarSyncing.value) return
        viewModelScope.launch {
            _isRadarSyncing.value = true
            val count = runCatching {
                enrichment.syncArtistPortraitsAndReleases(
                    region = preferences.value.radarRegion,
                    postDeviceNotification = preferences.value.radarDeviceNotifications
                )
            }.getOrDefault(0)
            _isRadarSyncing.value = false
            _events.emit(LibraryUiEvent.Message("Downloaded $count artist portrait(s) & checked new releases"))
        }
    }

    fun syncMusicRadar() {
        if (_isRadarSyncing.value) return
        viewModelScope.launch {
            _isRadarSyncing.value = true
            val count = enrichment.syncMusicRadar(
                region = preferences.value.radarRegion,
                postNotifications = preferences.value.radarDeviceNotifications
            )
            _isRadarSyncing.value = false
            _events.emit(LibraryUiEvent.Message("Music Radar & Artist Releases synced ($count updates)"))
        }
    }

    fun markRadarItemRead(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { radarDao.markRead(id) }
    }

    fun markAllRadarRead() {
        viewModelScope.launch(Dispatchers.IO) { radarDao.markAllRead() }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.intelligence.clearLearning()
            _events.emit(LibraryUiEvent.Message("Listening history, play counters and Neo learning reset; favourites and playlists kept"))
        }
    }

    fun clearAllLibraryData() {
        viewModelScope.launch(Dispatchers.IO) {
            container.intelligence.clearLearning()
            db.intelligenceDao().clearFeatures()
            trackDao.deleteAllTracks()
            albumDao.deleteAllAlbums()
            artistDao.deleteAllArtists()
            db.queueDao().clearQueue()
            _events.emit(LibraryUiEvent.Message("Library database cleared"))
        }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.neoplayer.app.data.media.clearImageCaches(container.appContext)
                _events.emit(LibraryUiEvent.Message("Image cache cleared. Music, source artwork and library data were kept."))
            } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(_: Exception) { _events.emit(LibraryUiEvent.Message("Could not clear the image cache. Try again.")) }
        }
    }

    fun exportMetadataJson() {
        viewModelScope.launch {
            val file = scanner.exportMetadataJson()
            _events.emit(LibraryUiEvent.ExportReady(file))
        }
    }

    fun addRecentSearch(query: String) {
        viewModelScope.launch { prefsRepo.addRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepo.clearRecentSearches() }
    }

    // Personalization & Settings updates
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { prefsRepo.setThemeMode(mode) } }
    fun setPalette(id: String) { viewModelScope.launch { prefsRepo.setPalette(id) } }
    fun setCustomPalette(accent: Long, secondary: Long) { viewModelScope.launch { prefsRepo.setCustomPalette(accent, secondary) } }
    fun setGlassStyle(style: GlassStyle) { viewModelScope.launch { prefsRepo.setGlassStyle(style) } }
    fun setGlassPhaserMode(mode: GlassPhaserMode) { viewModelScope.launch { prefsRepo.setGlassPhaserMode(mode) } }
    fun setGlassBlur(blur: Float) { viewModelScope.launch { prefsRepo.setGlassBlur(blur) } }
    fun setCornerStyle(corner: CornerStyle) { viewModelScope.launch { prefsRepo.setCornerStyle(corner) } }
    fun setFontPreset(preset: FontPreset) { viewModelScope.launch { prefsRepo.setFontPreset(preset) } }
    fun setScrubberStyle(style: com.neoplayer.app.ui.theme.ScrubberStyle) { viewModelScope.launch { prefsRepo.setScrubberStyle(style) } }
    fun setArtworkMode(mode: ArtworkMode) { viewModelScope.launch { prefsRepo.setArtworkMode(mode) } }
    fun setBackgroundStyle(style: BackgroundStyle) { viewModelScope.launch { prefsRepo.setBackgroundStyle(style) } }
    fun setCustomBackgroundUri(uri: String) { viewModelScope.launch { prefsRepo.setCustomBackgroundUri(uri) } }
    fun setNowPlayingArtBackground(enabled: Boolean) { viewModelScope.launch { prefsRepo.setNowPlayingArtBackground(enabled) } }
    fun setBottomMediaPill(enabled: Boolean) { viewModelScope.launch { prefsRepo.setBottomMediaPill(enabled) } }
    fun setReducedMotion(enabled: Boolean) { viewModelScope.launch { prefsRepo.setReducedMotion(enabled) } }
    fun setHapticFeedback(enabled: Boolean) { viewModelScope.launch { prefsRepo.setHapticFeedback(enabled) } }
    fun setKeepScreenAwake(enabled: Boolean) { viewModelScope.launch { prefsRepo.setKeepScreenAwake(enabled) } }
    fun setAutoPauseBluetooth(enabled: Boolean) { viewModelScope.launch { prefsRepo.setAutoPauseBluetooth(enabled) } }
    fun setBroadcastBluetoothArt(enabled: Boolean) { viewModelScope.launch { prefsRepo.setBroadcastBluetoothArt(enabled) } }
    fun setLiveNotificationPill(enabled: Boolean) { viewModelScope.launch { prefsRepo.setLiveNotificationPill(enabled) } }
    fun setResumeOnLaunch(enabled: Boolean) { viewModelScope.launch { prefsRepo.setResumeOnLaunch(enabled) } }
    fun setVolumeNormalization(enabled: Boolean) { viewModelScope.launch { prefsRepo.setVolumeNormalization(enabled) } }
    fun setShowRemainingTime(enabled: Boolean) { viewModelScope.launch { prefsRepo.setShowRemainingTime(enabled) } }
    fun setCrossfadeSeconds(sec: Int) { viewModelScope.launch { prefsRepo.setCrossfadeSeconds(sec) } }
    fun setSeekStepSeconds(sec: Int) { viewModelScope.launch { prefsRepo.setSeekStepSeconds(sec) } }
    fun setAutoEnrichOnImport(enabled: Boolean) { viewModelScope.launch { prefsRepo.setAutoEnrichOnImport(enabled) } }
    fun setRadarTrendingAlerts(enabled: Boolean) { viewModelScope.launch { prefsRepo.setRadarTrendingAlerts(enabled) } }
    fun setRadarReleaseAlerts(enabled: Boolean) { viewModelScope.launch { prefsRepo.setRadarReleaseAlerts(enabled) } }
    fun setRadarDeviceNotifications(enabled: Boolean) { viewModelScope.launch { prefsRepo.setRadarDeviceNotifications(enabled) } }
    fun setRadarRegion(region: String) {
        viewModelScope.launch {
            prefsRepo.setRadarRegion(region)
            syncMusicRadar()
        }
    }
    fun resetThemeDefaults() { viewModelScope.launch { prefsRepo.resetThemeDefaults() } }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(container) as T
        }
    }
}
