package com.example.ui.viewmodel

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.AlbumEntity
import com.example.data.local.ArtistEntity
import com.example.data.local.ArtistRadarEntity
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.local.UserPreferences
import com.example.data.media.EnrichmentDiff
import com.example.data.media.TagEditRequest
import com.example.data.media.TagWriteResult
import com.example.ui.theme.ArtworkMode
import com.example.ui.theme.BackgroundStyle
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.FontPreset
import com.example.ui.theme.GlassPhaserMode
import com.example.ui.theme.GlassStyle
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    data class ExportReady(val file: File) : LibraryUiEvent
    data class WritePermissionNeeded(val intentSender: IntentSender, val pendingRequest: TagEditRequest) : LibraryUiEvent
}

class LibraryViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val db = container.database
    private val trackDao = db.trackDao()
    private val albumDao = db.albumDao()
    private val artistDao = db.artistDao()
    private val playlistDao = db.playlistDao()
    private val historyDao = db.listeningHistoryDao()
    private val radarDao = db.artistRadarDao()
    private val prefsRepo = container.preferencesRepository
    private val scanner = container.scanner
    private val tagEditor = container.tagEditorRepository
    private val enrichment = container.enrichmentRepository

    val allTracks: StateFlow<List<TrackEntity>> = trackDao.observeAllTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAlbums: StateFlow<List<AlbumEntity>> = albumDao.observeAllAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allArtists: StateFlow<List<ArtistEntity>> = artistDao.observeAllArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val followedArtists: StateFlow<List<ArtistEntity>> = artistDao.observeFollowedArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = playlistDao.observeAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favouriteTracks: StateFlow<List<TrackEntity>> = trackDao.observeFavouriteTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<TrackEntity>> = trackDao.observeRecentTracks(25)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val heavyRotationTracks: StateFlow<List<TrackEntity>> = trackDao.observeHeavyRotation(25)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningHistory: StateFlow<List<ListeningHistoryEntity>> = historyDao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val radarItems: StateFlow<List<ArtistRadarEntity>> = radarDao.observeAllRadarItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadRadarCount: StateFlow<Int> = radarDao.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isEnriching = MutableStateFlow(false)
    val isEnriching: StateFlow<Boolean> = _isEnriching.asStateFlow()

    private val _isRadarSyncing = MutableStateFlow(false)
    val isRadarSyncing: StateFlow<Boolean> = _isRadarSyncing.asStateFlow()

    private val _enrichmentDiff = MutableStateFlow<EnrichmentDiff?>(null)
    val enrichmentDiff: StateFlow<EnrichmentDiff?> = _enrichmentDiff.asStateFlow()

    private val _events = MutableSharedFlow<LibraryUiEvent>()
    val events: SharedFlow<LibraryUiEvent> = _events.asSharedFlow()

    fun observeTracksForAlbum(albumTitle: String): Flow<List<TrackEntity>> =
        trackDao.observeTracksByAlbum(albumTitle)

    fun observeTracksForArtist(artistName: String): Flow<List<TrackEntity>> =
        trackDao.observeTracksByArtist(artistName)

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> =
        playlistDao.observePlaylistById(playlistId)

    fun observeTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        playlistDao.observeTracksForPlaylist(playlistId)

    fun scanMediaStore() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val summary = scanner.scanDeviceMediaStore()
            _isScanning.value = false
            _events.emit(LibraryUiEvent.Message("Scanned ${summary.totalScanned} audio tracks"))
            if (preferences.value.autoEnrichOnImport && summary.newlyImportedIds.isNotEmpty()) {
                autoEnrichMissing()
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
            }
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

    fun createPlaylist(name: String, description: String = "", mood: String = "", initialTrackIds: List<Long> = emptyList()) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = playlistDao.insertPlaylist(
                PlaylistEntity(name = name.trim(), description = description.trim(), moodCategory = mood)
            )
            if (initialTrackIds.isNotEmpty()) {
                playlistDao.insertCrossRefs(
                    initialTrackIds.mapIndexed { idx, tid ->
                        PlaylistTrackCrossRef(playlistId = id, trackId = tid, position = idx)
                    }
                )
            }
            _events.emit(LibraryUiEvent.Message("Playlist \"$name\" created"))
        }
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
            val startPos = playlistDao.getMaxPosition(playlistId) + 1
            playlistDao.insertCrossRefs(
                trackIds.mapIndexed { idx, tid ->
                    PlaylistTrackCrossRef(playlistId = playlistId, trackId = tid, position = startPos + idx)
                }
            )
            _events.emit(LibraryUiEvent.Message("Added ${trackIds.size} track(s) to playlist"))
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun deleteTracks(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            trackDao.deleteTracksByIds(ids)
            scanner.rebuildAlbumsAndArtists()
            _events.emit(LibraryUiEvent.Message("Removed ${ids.size} track(s) from library"))
        }
    }

    fun saveTagEdit(request: TagEditRequest, writeToFile: Boolean = true, onDone: (TrackEntity?) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = tagEditor.applyTagEdit(request, writeToFile)) {
                is TagWriteResult.Success -> {
                    onDone(res.updatedTrack)
                    val note = if (res.embeddedInFile) "Saved embedded tags to audio file" else "Updated library metadata"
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
                _events.emit(LibraryUiEvent.Message("Reverted metadata to previous snapshot"))
            }
        }
    }

    fun requestEnrichmentDiff(track: TrackEntity) {
        viewModelScope.launch {
            _isEnriching.value = true
            val diff = enrichment.fetchEnrichmentSuggestion(track)
            _isEnriching.value = false
            if (diff == null) {
                _events.emit(LibraryUiEvent.Message("No online match found for \"${track.title}\""))
            } else {
                _enrichmentDiff.value = diff
            }
        }
    }

    fun dismissEnrichmentDiff() {
        _enrichmentDiff.value = null
    }

    fun applyEnrichmentDiff(diff: EnrichmentDiff, onUpdated: (TrackEntity?) -> Unit = {}) {
        viewModelScope.launch {
            _isEnriching.value = true
            val updated = enrichment.applyEnrichmentDiff(diff)
            _isEnriching.value = false
            _enrichmentDiff.value = null
            onUpdated(updated)
            _events.emit(LibraryUiEvent.Message("Enriched metadata & lyrics from ${diff.sourceLabel}"))
        }
    }

    fun autoEnrichMissing() {
        if (_isEnriching.value) return
        viewModelScope.launch {
            _isEnriching.value = true
            val count = enrichment.autoEnrichMissingTracks()
            _isEnriching.value = false
            _events.emit(LibraryUiEvent.Message("Auto-enriched $count track(s)"))
        }
    }

    fun enrichSelectedTracks(tracks: List<TrackEntity>) {
        if (_isEnriching.value || tracks.isEmpty()) return
        viewModelScope.launch {
            _isEnriching.value = true
            var count = 0
            tracks.take(15).forEach { track ->
                val diff = enrichment.fetchEnrichmentSuggestion(track)
                if (diff != null && enrichment.applyEnrichmentDiff(diff) != null) {
                    count++
                }
            }
            _isEnriching.value = false
            _events.emit(LibraryUiEvent.Message("Enriched $count of ${tracks.size} selected track(s)"))
        }
    }

    fun syncMusicRadar() {
        if (_isRadarSyncing.value) return
        viewModelScope.launch {
            _isRadarSyncing.value = true
            val count = enrichment.syncMusicRadar(preferences.value.radarRegion)
            _isRadarSyncing.value = false
            _events.emit(LibraryUiEvent.Message("Music Radar synced ($count updates)"))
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
            historyDao.clearHistory()
            _events.emit(LibraryUiEvent.Message("Listening history cleared"))
        }
    }

    fun clearAllLibraryData() {
        viewModelScope.launch(Dispatchers.IO) {
            trackDao.deleteAllTracks()
            albumDao.deleteAllAlbums()
            artistDao.deleteAllArtists()
            db.queueDao().clearQueue()
            _events.emit(LibraryUiEvent.Message("Library database cleared"))
        }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database
            _events.emit(LibraryUiEvent.Message("Artwork & query cache cleared"))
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
