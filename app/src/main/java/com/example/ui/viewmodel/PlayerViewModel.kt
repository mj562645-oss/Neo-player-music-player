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
import com.example.playback.EqBands
import com.example.playback.EqPreset
import com.example.playback.EqPresets
import com.example.playback.PlaybackUiState
import com.example.playback.SleepTimerOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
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

    private val _embeddedLyricsNotice = MutableStateFlow<String?>(null)

    /** Short status line for the Lyrics Studio, e.g. "Lyrics read from the file (ID3 USLT)". */
    val embeddedLyricsNotice: StateFlow<String?> = _embeddedLyricsNotice.asStateFlow()

    /** False until the current song's embedded lyrics have been read from disk. */
    private val _isHydratingEmbeddedLyrics = MutableStateFlow(false)
    val isHydratingEmbeddedLyrics: StateFlow<Boolean> = _isHydratingEmbeddedLyrics.asStateFlow()

    private var hydratedTrackId: Long? = null

    init {
        playbackController.connect()
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChangedBy { it?.id }
                .collect { track -> track?.let { hydrateEmbeddedLyricsFor(it) } }
        }
    }

    /**
     * Reads the lyrics that are baked into the audio file itself (ID3 `USLT` / Vorbis `LYRICS` /
     * MP4 `©lyr`) or stored in a sidecar `.lrc`, so songs show their lyrics instantly, fully
     * offline, without any LRCLIB round-trip.
     */
    fun hydrateEmbeddedLyricsFor(track: TrackEntity, force: Boolean = false) {
        if (!force && hydratedTrackId == track.id) return
        viewModelScope.launch {
            _isHydratingEmbeddedLyrics.value = true
            val existing = lyricsDao.getLyricsForTrack(track.id)
            val hasLyrics = existing != null &&
                (existing.plainLyrics.isNotBlank() || existing.syncedLrc.isNotBlank())
            val resolved = if (hasLyrics && !force) {
                existing
            } else {
                runCatching { container.embeddedLyricsRepository.hydrateIfMissing(track, force) }.getOrNull()
            }
            hydratedTrackId = track.id
            _isHydratingEmbeddedLyrics.value = false
            val fromFile = resolved != null && (
                resolved.source.contains("Embedded", ignoreCase = true) ||
                    resolved.source.contains("Sidecar", ignoreCase = true)
                )
            _embeddedLyricsNotice.value = when {
                !fromFile -> null
                resolved!!.syncedLrc.isNotBlank() -> "Synced lyrics read from the file itself"
                else -> "Lyrics read from the file itself"
            }
        }
    }

    /** Re-reads the tags after an external editor changed them, and refreshes the studio. */
    fun reloadLyricsFromFile() {
        val track = playbackState.value.currentTrack ?: return
        hydratedTrackId = null
        hydrateEmbeddedLyricsFor(track, force = true)
    }

    fun clearEmbeddedLyricsNotice() {
        _embeddedLyricsNotice.value = null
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

    /** Dismisses the surfacing playback error banner. */
    fun clearPlaybackError() = playbackController.clearPlaybackError()

    /** Retries the current item (used by the error banner while streaming). */
    fun retryCurrentPlayback() {
        playbackController.clearPlaybackError()
        playbackController.togglePlayPause()
    }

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
            container.tagEditorRepository.embedLyricsIntoTrackFile(
                trackId = trackId,
                plain = candidate.plainLyrics.orEmpty(),
                syncedLrc = candidate.syncedLyrics.orEmpty(),
                source = "LRCLIB"
            )
            _lrcSearchResults.value = emptyList()
        }
    }

    fun saveManualLyrics(plain: String, syncedLrc: String) {
        val trackId = playbackState.value.currentTrack?.id ?: return
        viewModelScope.launch {
            container.tagEditorRepository.embedLyricsIntoTrackFile(
                trackId = trackId,
                plain = plain,
                syncedLrc = syncedLrc,
                source = "Manual"
            )
        }
    }

    /**
     * The equaliser is written through a single debounced coroutine.
     *
     * Dragging a band used to fire one DataStore write (and one hardware pass) per pixel, which is
     * what made the sliders feel sticky. The UI now updates immediately from its own state and the
     * persisted value follows at most every [EQ_WRITE_DEBOUNCE_MS].
     */
    private var eqWriteJob: Job? = null

    fun applyEqualizerPreset(preset: EqPreset) {
        val p = preferences.value
        commitEqualizer(
            enabled = true,
            preset = preset.name,
            bands = EqBands.normalise(preset.bandOffsetsMb),
            bassBoost = p.bassBoostLevel,
            loudnessGainMb = p.loudnessGainMb
        )
    }

    fun updateEqualizerBand(index: Int, levelMb: Int) {
        val p = preferences.value
        val next = p.bandLevels.toMutableList().apply {
            if (index in indices) set(index, levelMb.coerceIn(EqBands.MIN_MB, EqBands.MAX_MB))
        }
        // A hand-dragged curve is "Custom" unless it lands exactly on a preset, so the chip strip
        // keeps telling the truth while sliding.
        val matched = EqPresets.matchingPreset(next)
        commitEqualizer(
            enabled = true,
            preset = matched?.name ?: EqPresets.Custom.name,
            bands = next,
            bassBoost = p.bassBoostLevel,
            loudnessGainMb = p.loudnessGainMb
        )
    }

    /** Resets the curve to flat without switching the equaliser off. */
    fun resetEqualizer() = applyEqualizerPreset(EqPresets.Flat)

    fun setEqualizerEnabled(enabled: Boolean) {
        val p = preferences.value
        commitEqualizer(
            enabled = enabled,
            preset = p.equalizerPreset,
            bands = p.bandLevels,
            bassBoost = p.bassBoostLevel,
            loudnessGainMb = p.loudnessGainMb
        )
    }

    fun setBassBoost(strength: Int) {
        val p = preferences.value
        commitEqualizer(
            enabled = p.equalizerEnabled,
            preset = p.equalizerPreset,
            bands = p.bandLevels,
            bassBoost = strength.coerceIn(0, 1000),
            loudnessGainMb = p.loudnessGainMb
        )
    }

    fun setLoudnessGain(gainMb: Int) {
        val p = preferences.value
        commitEqualizer(
            enabled = p.equalizerEnabled,
            preset = p.equalizerPreset,
            bands = p.bandLevels,
            bassBoost = p.bassBoostLevel,
            loudnessGainMb = gainMb.coerceIn(0, 1200)
        )
    }

    fun setVolumeNormalization(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setVolumeNormalization(enabled) }
    }

    private companion object {
        /** Fast enough to feel instant, slow enough that a drag is one write, not eighty. */
        const val EQ_WRITE_DEBOUNCE_MS = 90L
    }

    private fun commitEqualizer(
        enabled: Boolean,
        preset: String,
        bands: List<Int>,
        bassBoost: Int,
        loudnessGainMb: Int
    ) {
        eqWriteJob?.cancel()
        eqWriteJob = viewModelScope.launch {
            delay(EQ_WRITE_DEBOUNCE_MS)
            runCatching {
                prefsRepo.saveEqualizer(
                    enabled = enabled,
                    preset = preset,
                    bands = bands,
                    bassBoost = bassBoost,
                    loudnessGainMb = loudnessGainMb
                )
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(container) as T
        }
    }
}
