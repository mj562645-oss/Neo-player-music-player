package com.neoplayer.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.neoplayer.app.AppContainer
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.local.QueueTrackRow
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.data.media.LrcLibResponse
import com.neoplayer.app.data.media.LrcLine
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.playback.AudioEffectSettings
import com.neoplayer.app.playback.effectCurveAt
import com.neoplayer.app.playback.EqBands
import com.neoplayer.app.playback.EqPreset
import com.neoplayer.app.playback.EqPresets
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.playback.SleepTimerOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import android.os.SystemClock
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

    private val externalAudio = com.neoplayer.app.data.media.ExternalAudioCoordinator(viewModelScope,
        resolve = { request ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // Only ask for the read grant the sender actually offered, never write access.
                if (request.persistRead && request.uri.scheme == "content") runCatching {
                    container.appContext.contentResolver.takePersistableUriPermission(request.uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val declaredType = request.mimeType
                val providerType = runCatching { container.appContext.contentResolver.getType(request.uri) }.getOrNull()
                if (declaredType == null || declaredType == "application/octet-stream") {
                    require(providerType == null || com.neoplayer.app.data.media.isExternalAudioMime(providerType.substringBefore(';').lowercase()))
                }
                container.scanner.importAudioUris(listOf(request.uri), persistAccess = false, readEmbeddedLyrics = false)
                val row = container.database.trackDao().getTrackByUri(request.uri.toString()) ?: error("Audio metadata unavailable")
                require(!row.isExcluded && row.availability == "AVAILABLE")
                row
            }
        }, play = { playbackController.playTracks(listOf(it), 0, "external:open-with") })
    internal val externalAudioStatus = externalAudio.status
    fun clearExternalAudioError() = externalAudio.clearError()

    fun openExternalAudio(intent: android.content.Intent, deliveryId: String) {
        try {
            val request = com.neoplayer.app.data.media.externalAudioRequest(container.appContext, intent) ?: return
            externalAudio.open(request, deliveryId)
        } catch (_: Exception) { externalAudio.reject() }
    }

    fun readLyricPlayback(trackId: Long?) = playbackController.readLyricPlayback(trackId)

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val audioEffectsState = container.audioEffects.state
    fun retryAudioEffects() = container.audioEffects.retry()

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

    fun startRadio(kind: String, seed: String) = playbackController.startRadio(kind,seed)

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) =
        playbackController.playTracks(tracks, startIndex)

    fun playPlaylist(tracks: List<TrackEntity>, startIndex: Int, playlistId: Long, name: String) =
        playbackController.playTracks(tracks, startIndex, "Playlist · $name", playlistId)

    fun playSource(tracks: List<TrackEntity>, startIndex: Int, source: String) =
        playbackController.playTracks(tracks, startIndex, source)

    fun playSingleTrack(track: TrackEntity, contextTracks: List<TrackEntity>) =
        playbackController.playSingleTrack(track, contextTracks)

    suspend fun pauseForReplay(): (Boolean) -> Unit = playbackController.pauseForReplay()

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
    fun enqueueBatch(tracks: List<TrackEntity>, next: Boolean) = playbackController.enqueueBatch(tracks, next)
    fun enqueueNext(track: TrackEntity) = playbackController.enqueueNext(track)
    fun enqueueEnd(track: TrackEntity) = playbackController.enqueueEnd(track)
    fun setCrossfadeSeconds(sec: Int) {
        viewModelScope.launch { prefsRepo.setCrossfadeSeconds(sec) }
    }
    fun toggleAutoplay() = playbackController.toggleAutoplay()
    fun playOccurrence(token: String) = playbackController.playOccurrence(token)
    fun removeOccurrence(token: String) = playbackController.removeOccurrence(token)
    fun moveOccurrence(from: String, to: String) = playbackController.moveOccurrence(from, to)
    fun clearManualUpcoming() = playbackController.clearManualUpcoming()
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
    fun retryCurrentPlayback() = playbackController.retryCurrentPlayback()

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
     * The equaliser lives here, not in the preference snapshot.
     *
     * DataStore is a flow with latency and the hardware must not be driven from a *lagged* copy of
     * the settings: doing that made a quick bass tweak get overwritten by the previous value a
     * moment later (the classic "my equaliser keeps snapping back" glitch). Every change below is
     * applied to [eqState] synchronously, persisted on a throttle, and the preference flow only
     * seeds the state (on first load, and whenever another surface writes it).
     */
    private data class EqState(
        val enabled: Boolean,
        val preset: String,
        val bands: List<Int>,
        val bassBoost: Int,
        val loudnessGainMb: Int,
        val bassEnabled: Boolean=false,
        val frequencies: List<Float> = emptyList(),
        val nativeLevels: List<Int> = emptyList()
    ) {
        fun settings()=AudioEffectSettings(enabled,bands,bassBoost,bassEnabled,loudnessGainMb,frequencies,nativeLevels)
    }

    private var eqState: EqState? = null
    private var eqWriteJob: Job? = null
    private var eqLastWriteAt = 0L

    /** The last value this view model put into DataStore, so its own echo is not treated as news. */
    private var eqLastPersisted: EqState? = null

    init {
        viewModelScope.launch {
            preferences.collect { p ->
                val stored = EqState(
                    enabled = p.equalizerEnabled,
                    preset = p.equalizerPreset,
                    bands = EqBands.normalise(p.bandLevels),
                    bassBoost = p.bassBoostLevel,
                    loudnessGainMb = p.loudnessGainMb,
                    bassEnabled=p.bassBoostEnabled,frequencies=p.eqFrequenciesHz,nativeLevels=p.eqNativeLevelsMb
                )
                val echo = eqLastPersisted?.sameAs(stored) == true
                when {
                    // First read: seed from disk.
                    eqState == null -> eqState = stored
                    // The echo of our own write: ignore, the local value is already newer or equal.
                    echo -> Unit
                    // Someone else changed it (reset from another screen, a restored backup).
                    else -> eqState = stored
                }
            }
        }
    }

    private fun EqState.sameAs(other: EqState): Boolean =
        enabled == other.enabled &&
            preset == other.preset &&
            EqBands.normalise(bands) == EqBands.normalise(other.bands) &&
            bassBoost == other.bassBoost &&
            loudnessGainMb == other.loudnessGainMb && bassEnabled==other.bassEnabled && frequencies==other.frequencies && nativeLevels==other.nativeLevels

    private fun currentEq(): EqState {
        eqState?.let { return it }
        val p = preferences.value
        return EqState(
            enabled = p.equalizerEnabled,
            preset = p.equalizerPreset,
            bands = EqBands.normalise(p.bandLevels),
            bassBoost = p.bassBoostLevel,
            loudnessGainMb = p.loudnessGainMb,
                    bassEnabled=p.bassBoostEnabled,frequencies=p.eqFrequenciesHz,nativeLevels=p.eqNativeLevelsMb
        ).also { eqState = it }
    }

    fun saveUserEqualizerPreset(name: String) {
        val label=name.trim().take(60)
        if(label.isEmpty()) return
        val snapshot=currentEq()
        viewModelScope.launch {
            try {
                val existing=com.neoplayer.app.playback.SavedEqualizerPresets.decode(preferences.value.savedEqualizerPresets)
                val hz=snapshot.frequencies.ifEmpty { EqBands.CENTRE_HZ.map { it.toFloat() } }
                val levels=hz.map { effectCurveAt(snapshot.settings(),it) }
                val item=com.neoplayer.app.playback.SavedEqualizerPreset(label,hz,levels)
                prefsRepo.saveEqualizerPresets(com.neoplayer.app.playback.SavedEqualizerPresets.encode(existing.filterNot { it.name.equals(label,true) }.takeLast(49)+item))
            } catch(cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch(error: Exception) { container.audioEffects.persistenceFailed("Preset could not be saved: ${error.message}") }
        }
    }
    fun applyUserEqualizerPreset(preset: com.neoplayer.app.playback.SavedEqualizerPreset) = mutateEq {
        it.copy(enabled=true,preset=preset.name,frequencies=preset.frequenciesHz,nativeLevels=preset.levelsMb)
    }

    fun applyEqualizerPreset(preset: EqPreset) {
        mutateEq { it.copy(enabled = true, preset = preset.name, bands = EqBands.normalise(preset.bandOffsetsMb),frequencies=emptyList(),nativeLevels=emptyList()) }
    }

    fun updateEqualizerBand(index: Int, levelMb: Int) {
        mutateEq { state ->
            val hw=audioEffectsState.value
            if(hw.eqAvailable && hw.frequenciesHz.isNotEmpty()) {
                val levels=hw.frequenciesHz.map { effectCurveAt(state.settings(),it).coerceIn(hw.minMb,hw.maxMb) }.toMutableList()
                if(index in levels.indices) levels[index]=levelMb.coerceIn(hw.minMb,hw.maxMb)
                state.copy(enabled=true,preset="Custom",frequencies=hw.frequenciesHz,nativeLevels=levels)
            } else {
                val levels=state.bands.toMutableList()
                if(index in levels.indices) levels[index]=levelMb.coerceIn(EqBands.MIN_MB,EqBands.MAX_MB)
                state.copy(enabled=true,preset="Custom",bands=levels,frequencies=emptyList(),nativeLevels=emptyList())
            }
        }
    }

    /** Resets the curve to flat without switching the equaliser off. */
    fun resetEqualizer() = applyEqualizerPreset(EqPresets.Flat)

    fun setEqualizerEnabled(enabled: Boolean) = mutateEq { it.copy(enabled = enabled) }

    fun setBassBoost(strength: Int) = mutateEq { it.copy(bassBoost = strength.coerceIn(0, 1000),bassEnabled=strength>0) }
    fun setBassBoostEnabled(enabled: Boolean) = mutateEq { it.copy(bassEnabled=enabled) }

    fun setLoudnessGain(gainMb: Int) = mutateEq { it.copy(loudnessGainMb = gainMb.coerceIn(-1200, 1200)) }

    fun setVolumeNormalization(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setVolumeNormalization(enabled) }
    }

    private fun mutateEq(transform: (EqState) -> EqState) {
        val next = transform(currentEq())
        eqState = next
        container.audioEffects.submit(next.settings())
        scheduleEqPersist(next)
    }

    /**
     * Lead-edge throttle: the first change persists at once (so the DSP hears it immediately) and
     * later ones at most every [EQ_WRITE_INTERVAL_MS], always writing the newest state.
     */
    private fun scheduleEqPersist(state: EqState) {
        val now = SystemClock.elapsedRealtime()
        val sinceLast = now - eqLastWriteAt
        if (sinceLast >= EQ_WRITE_INTERVAL_MS) {
            eqLastWriteAt = now
            eqWriteJob?.cancel()
            eqWriteJob = viewModelScope.launch { persistEq(state) }
        } else if (eqWriteJob?.isActive != true) {
            eqWriteJob = viewModelScope.launch {
                delay(EQ_WRITE_INTERVAL_MS - sinceLast)
                eqLastWriteAt = SystemClock.elapsedRealtime()
                eqState?.let { persistEq(it) }
            }
        }
    }

    private suspend fun persistEq(state: EqState) {
        eqLastPersisted = state
        try {
            prefsRepo.saveEqualizer(
                enabled = state.enabled,
                preset = state.preset,
                bands = state.bands,
                bassBoost = state.bassBoost,
                loudnessGainMb = state.loudnessGainMb,
                bassEnabled=state.bassEnabled,frequenciesHz=state.frequencies,nativeLevelsMb=state.nativeLevels
            )
        } catch(cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch(error: Exception) { container.audioEffects.persistenceFailed("Effect settings could not be saved: ${error.message}") }
    }

    private companion object {
        /** Fast enough to feel instant, slow enough that a drag is one write, not eighty. */
        const val EQ_WRITE_INTERVAL_MS = 80L
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(container) as T
        }
    }
}
