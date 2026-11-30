package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.LyricsEntity
import com.example.data.local.QueueTrackRow
import com.example.data.local.TrackEntity
import com.example.data.local.UserPreferences
import com.example.data.media.LrcLibResponse
import com.example.data.media.LrcLine
import com.example.data.media.LrcParser
import com.example.playback.EqPreset
import com.example.playback.PlaybackUiState
import com.example.playback.SleepTimerOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val playbackController = container.playbackController
    private val lyricsDao = container.database.lyricsDao()
    private val enrichment = container.enrichmentRepository
    private val prefsRepo = container.preferencesRepository

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state

    val queue: StateFlow<List<QueueTrackRow>> = container.queueManager.queueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val currentLyrics: StateFlow<LyricsEntity?> = playbackState
        .map { it.currentTrack?.id }
        .flatMapLatest { trackId ->
            if (trackId == null) flowOf(null) else lyricsDao.observeLyricsForTrack(trackId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val parsedLrcLines: StateFlow<List<LrcLine>> = currentLyrics
        .map { entity -> LrcParser.parse(entity?.syncedLrc.orEmpty()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _lrcSearchResults = MutableStateFlow<List<LrcLibResponse>>(emptyList())
    val lrcSearchResults: StateFlow<List<LrcLibResponse>> = _lrcSearchResults.asStateFlow()

    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()

    init {
        playbackController.connect()
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) =
        playbackController.playTracks(tracks, startIndex)

    fun playSingleTrack(track: TrackEntity, contextTracks: List<TrackEntity>) =
        playbackController.playSingleTrack(track, contextTracks)

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun seekRelative(sec: Int) = playbackController.seekRelative(sec)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeat() = playbackController.cycleRepeat()
    fun toggleCurrentFavourite() = playbackController.toggleCurrentFavourite()
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun setSleepTimer(option: SleepTimerOption) = playbackController.setSleepTimer(option)
    fun setMediaVolumeRatio(ratio: Float) = playbackController.setMediaVolumeRatio(ratio)
    fun enqueueNext(track: TrackEntity) = playbackController.enqueueNext(track)
    fun enqueueEnd(track: TrackEntity) = playbackController.enqueueEnd(track)
    fun setCrossfadeSeconds(sec: Int) {
        viewModelScope.launch { prefsRepo.setCrossfadeSeconds(sec) }
    }
    fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)
    fun moveQueueItem(from: Int, to: Int) = playbackController.moveQueueItem(from, to)
    fun shuffleUpcomingQueue() = playbackController.shuffleUpcomingQueue()
    fun clearQueue() = playbackController.clearQueue()
    fun playQueueIndex(index: Int) = playbackController.playQueueIndex(index)
    fun getAvailableAudioOutputs(): List<String> = playbackController.getAvailableAudioOutputs()
    fun refreshAudioOutputName() = playbackController.refreshAudioOutputName()
    fun refreshCurrentTrackMetadata() = playbackController.refreshCurrentTrackMetadata()

    fun fetchLyricsForCurrentTrack() {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            enrichment.fetchLyricsFromLrcLib(track)
            _isFetchingLyrics.value = false
        }
    }

    fun searchLrcLib(query: String) {
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            _lrcSearchResults.value = enrichment.searchLrcLibCandidates(query)
            _isFetchingLyrics.value = false
        }
    }

    fun applyLrcCandidate(candidate: LrcLibResponse) {
        val trackId = playbackState.value.currentTrack?.id ?: return
        viewModelScope.launch {
            lyricsDao.upsertLyrics(
                LyricsEntity(
                    trackId = trackId,
                    plainLyrics = candidate.plainLyrics.orEmpty(),
                    syncedLrc = candidate.syncedLyrics.orEmpty(),
                    source = "LRCLIB"
                )
            )
            _lrcSearchResults.value = emptyList()
        }
    }

    fun saveManualLyrics(plain: String, syncedLrc: String) {
        val trackId = playbackState.value.currentTrack?.id ?: return
        viewModelScope.launch {
            lyricsDao.upsertLyrics(
                LyricsEntity(
                    trackId = trackId,
                    plainLyrics = plain,
                    syncedLrc = syncedLrc,
                    source = "Manual"
                )
            )
        }
    }

    fun applyEqualizerPreset(preset: EqPreset) {
        val p = preferences.value
        viewModelScope.launch {
            prefsRepo.saveEqualizer(
                enabled = true,
                preset = preset.name,
                bands = preset.bandOffsetsMb,
                bassBoost = p.bassBoostLevel,
                loudnessGainMb = p.loudnessGainMb
            )
        }
    }

    fun updateEqualizerBand(index: Int, levelMb: Int) {
        val p = preferences.value
        val next = p.bandLevels.toMutableList().apply {
            if (index in indices) set(index, levelMb)
        }
        viewModelScope.launch {
            prefsRepo.saveEqualizer(
                enabled = true,
                preset = "Custom",
                bands = next,
                bassBoost = p.bassBoostLevel,
                loudnessGainMb = p.loudnessGainMb
            )
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val p = preferences.value
        viewModelScope.launch {
            prefsRepo.saveEqualizer(
                enabled = enabled,
                preset = p.equalizerPreset,
                bands = p.bandLevels,
                bassBoost = p.bassBoostLevel,
                loudnessGainMb = p.loudnessGainMb
            )
        }
    }

    fun setLoudnessGain(gainMb: Int) {
        val p = preferences.value
        viewModelScope.launch {
            prefsRepo.saveEqualizer(
                enabled = p.equalizerEnabled,
                preset = p.equalizerPreset,
                bands = p.bandLevels,
                bassBoost = p.bassBoostLevel,
                loudnessGainMb = gainMb
            )
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(container) as T
        }
    }
}
