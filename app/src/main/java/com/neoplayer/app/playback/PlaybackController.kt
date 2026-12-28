package com.neoplayer.app.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.neoplayer.app.data.local.PreferencesRepository
import com.neoplayer.app.data.local.QueueDao
import com.neoplayer.app.data.local.TrackDao
import com.neoplayer.app.data.local.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    END_OF_TRACK("End of Track", -1)
}

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queuePresentation: QueuePresentation = QueuePresentation(),
    val isPlaying: Boolean = false,
    val autoplayEnabled: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0, // 0=Off, 1=All, 2=One
    val playbackSpeed: Float = 1.0f,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int = 0,
    val activeAudioOutput: String = "Phone Speaker",
    val mediaVolumeRatio: Float = 0.75f,
    /** True while ExoPlayer is fetching/preparing audio (drives the spinner). */
    val isBuffering: Boolean = false,
    /** Human readable playback failure, e.g. "Stream HTTP error 403 (deezer.com)". */
    val playbackError: String? = null
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackController(
    private val context: Context,
    private val trackDao: TrackDao,
    private val queueDao: QueueDao,
    private val preferencesRepository: PreferencesRepository,
    private val intelligence: com.neoplayer.app.data.media.NeoIntelligenceRepository? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var tickerJob: Job? = null
    private var autoplayJob: Job? = null
    private var autoplayExhausted = false
    private var sleepTimerJob: Job? = null
    private val queueMutationMutex = Mutex()
    private val localValidator = LocalPlaybackValidator(context, trackDao)
    private val transientTracks = ConcurrentHashMap<Long, TrackEntity>()
    private var metadataRequestVersion = 0L

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(PlaybackUiState(mediaVolumeRatio = readSystemMediaVolumeRatio()))
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** Main-thread, read-only Media3 sample scoped to the requested lyric identity. */
    @androidx.annotation.MainThread
    fun readLyricPlayback(trackId: Long?): LyricPlaybackSample? {
        val controller = mediaController ?: return null
        if (trackId == null || !controller.isConnected || controller.currentMediaItem?.mediaId != trackId.toString()) return null
        return LyricPlaybackSample(controller.currentPosition.coerceAtLeast(0L), controller.isPlaying)
    }

    fun connect() {
        if(!needsControllerConnection(mediaController?.isConnected==true,controllerFuture?.isDone==false)) return
        mediaController?.removeListener(controllerListener)
        val oldFuture=controllerFuture
        mediaController=null
        controllerFuture=null
        oldFuture?.let { MediaController.releaseFuture(it) }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    if (mediaController !== controller) return
                    controller.playerError?.let { publishPlaybackFailure(controller, it) }
                }
            }).buildAsync()
        controllerFuture = future
        future.addListener({
            if(controllerFuture !== future) return@addListener
            val controller = runCatching { future.get() }.getOrNull()
            if(controller==null) {
                controllerFuture=null
                _state.update { it.copy(isBuffering=false,playbackError="Playback service connection failed. Try again.") }
                return@addListener
            }
            mediaController = controller
            controller.addListener(controllerListener)
            sendEndOfTrackSleepState(controller)
            syncFromController(controller)
            controller.playerError?.let { publishPlaybackFailure(controller, it) }
            startPositionTicker()
        }, MoreExecutors.directExecutor())
        refreshAudioOutputName()
    }

    private val controllerListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            refreshAudioOutputName()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                controller.pause()
                sendEndOfTrackSleepState(controller, SleepTimerOption.OFF)
                _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = 0) }
            }
            syncFromController(controller)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = PlaybackService.fromExoRepeatMode(repeatMode)) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            mediaController?.let { syncFromController(it) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController ?: return
            publishPlaybackFailure(controller, error)
        }
    }

    private fun publishPlaybackFailure(controller: MediaController, error: PlaybackException) {
        _state.update {
            it.copy(isBuffering = false, isPlaying = false,
                playbackError = playbackFailureMessage(error, controller.sessionExtras, controller.currentMediaItem?.mediaId))
        }
    }

    /** Clears a surfacing playback error once the user dismisses it / starts something new. */
    fun clearPlaybackError() {
        _state.update { it.copy(playbackError = null) }
    }

    private fun syncFromController(controller: MediaController) {
        val requestVersion=++metadataRequestVersion
        val activeItem = controller.currentMediaItem
        val trackId = activeItem?.mediaId?.toLongOrNull()
        val timeline = (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it) }
        val currentIndex = controller.currentMediaItemIndex
        val remaining = remainingQueueIndices(controller)
        scope.launch {
            val local = withContext(Dispatchers.IO) { trackDao.getAllTracksOnce().associateBy { it.id } }
            val entries = timeline.mapIndexedNotNull { index, item ->
                val id = item.mediaId.toLongOrNull() ?: return@mapIndexedNotNull null
                val t = local[id] ?: transientTracks[id] ?: item.toTransientTrackEntity(id)
                UpcomingQueueEntry(item.mediaMetadata.extras?.getString(QUEUE_TOKEN) ?: "restored:$index:${item.mediaId}", index, t,
                    item.mediaMetadata.extras?.getBoolean(QUEUE_MANUAL) == true)
            }
            val source = activeItem?.mediaMetadata?.extras?.getString(QUEUE_SOURCE) ?: "Restored queue"
            val presentation = presentQueue(entries, currentIndex, remaining, source)
            val track = if (trackId != null) {
                if (trackId > 0L) {
                    withContext(Dispatchers.IO) { trackDao.getTrackById(trackId) } ?: transientTracks[trackId]
                } else {
                    transientTracks[trackId] ?: activeItem.toTransientTrackEntity(trackId)
                }
            } else null
            // A previous row lookup can finish after rapid next/previous or a controller reconnect.
            if(mediaController !== controller || !samePlaybackIdentity(activeItem,controller.currentMediaItem,requestVersion,metadataRequestVersion)) return@launch
            _state.update {
                it.copy(
                    currentTrack = track,
                    queuePresentation = presentation,
                    isPlaying = controller.isPlaying,
                    positionMs = if (activeItem == null) 0L else controller.currentPosition.coerceAtLeast(0L),
                    durationMs = if (activeItem == null) 0L else controller.duration.takeIf { d -> d > 0 } ?: (track?.durationMs ?: 0L),
                    shuffleEnabled = controller.shuffleModeEnabled,
                    repeatMode = PlaybackService.fromExoRepeatMode(controller.repeatMode),
                    playbackSpeed = controller.playbackParameters.speed,
                    playbackError = if (activeItem == null) null else it.playbackError
                )
            }
        }
    }

    fun refreshCurrentTrackMetadata() {
        val controller = mediaController ?: return
        syncFromController(controller)
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null) {
                    maybeExtendAutoplay()
                    val activeItem = controller.currentMediaItem
                    _state.update {
                        it.copy(
                            positionMs = if (activeItem == null) 0L else controller.currentPosition.coerceAtLeast(0L),
                            durationMs = if (activeItem == null) 0L else controller.duration.takeIf { d -> d > 0 }
                                ?: (it.currentTrack?.durationMs ?: it.durationMs),
                            mediaVolumeRatio = readSystemMediaVolumeRatio()
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        mediaController?.takeIf { it.isConnected }?.let { return it }
        connect()
        repeat(40) {
            mediaController?.takeIf { it.isConnected }?.let { return it }
            delay(100L)
        }
        return mediaController?.takeIf { it.isConnected }
    }

    fun toggleAutoplay() {
        val enabled = !_state.value.autoplayEnabled
        _state.update { it.copy(autoplayEnabled = enabled) }
        autoplayExhausted = false
        if (!enabled) autoplayJob?.cancel() else maybeExtendAutoplay()
    }

    private fun maybeExtendAutoplay() {
        val c = mediaController ?: return
        if (!_state.value.autoplayEnabled || autoplayExhausted || autoplayJob?.isActive == true || !c.isPlaying ||
            c.repeatMode != Player.REPEAT_MODE_OFF || remainingQueueIndices(c).size > 2) return
        val identity = (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }
        val seed = c.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        autoplayJob = scope.launch { try {
            val mix = intelligence?.generate(com.neoplayer.app.data.media.PlaylistRequest(kind = "recommendations",
                seedIds = setOf(seed), exclude = identity.mapNotNull { it.mediaId.toLongOrNull() }.toSet(), limit = 15)) ?: return@launch
            queueMutationMutex.withLock {
                val valid = mix.tracks.mapNotNull { localValidator.validate(it) }
                if (!_state.value.autoplayEnabled || mediaController !== c || identity != (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }) return@withLock
                if (valid.isEmpty()) { autoplayExhausted = true; return@withLock }
                c.addMediaItems(valid.map { it.toMediaItem().ownedQueueItem(false, "Neo Autoplay · Local recommendations") })
                persistTimeline(c); syncFromController(c)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
          catch (_: Exception) {
              autoplayExhausted = true
              _state.update { it.copy(playbackError = "Autoplay recommendations unavailable. Your source queue is unchanged.") }
          }
        }
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0, source: String = "Selected tracks", playlistId: Long? = null) = replacePlayback(tracks,startIndex,sourceLabel = source, playlistId = playlistId)

    fun startRadio(kind: String, seed: String) = replacePlayback(emptyList(),0,kind,seed)

    private fun replacePlayback(initialTracks: List<TrackEntity>, startIndex: Int, radioKind: String? = null, seed: String = "", sourceLabel: String = "Neo Radio", playlistId: Long? = null) {
        scope.launch { try { queueMutationMutex.withLock {
        // Empty play requests are no-ops, including radio ownership.
        if(radioKind == null && initialTracks.isEmpty()) return@launch
        val radioMix = if(radioKind != null) intelligence?.startRadio(radioKind,seed) else null
        val tracks = if(radioKind != null) radioMix?.tracks.orEmpty()
            else { intelligence?.stopRadio(); initialTracks }

        if (tracks.isEmpty()) {
            if(radioKind != null) _state.update { it.copy(playbackError="No accessible tracks for this local radio seed") }
            return@launch
        }
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        tracks.forEach { t ->
            if (t.id < 0L) transientTracks[t.id] = t
        }
        val activeTrack = tracks[safeIdx]
        _state.update {
            it.copy(
                currentTrack = activeTrack,
                positionMs = 0L,
                durationMs = activeTrack.durationMs,
                playbackError = null,
                isBuffering = true,
                isPlaying = false
            )
        }
            val selected = localValidator.validate(activeTrack)
            if (selected == null) {
                withContext(Dispatchers.IO) { queueDao.pruneUnavailable() }
                _state.update { it.copy(currentTrack = null, isBuffering = false, isPlaying = false,
                    playbackError = "This file is unavailable. Your library has been updated.") }
                intelligence?.stopRadio()
                return@launch
            }
            val latest = withContext(Dispatchers.IO) { trackDao.getTrackedTracksOnce().associateBy { it.id } }
            val (playable, selectedIndex) = retainAvailableQueue(tracks, safeIdx, latest)
            if (selectedIndex < 0) {
                _state.update { it.copy(currentTrack = null, isBuffering = false, isPlaying = false) }
                intelligence?.stopRadio()
                return@launch
            }
            _state.update { it.copy(currentTrack = selected) }
            val controller = awaitController()
            if (controller == null) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        playbackError = "Playback service did not start — try again"
                    )
                }
                intelligence?.stopRadio()
                return@launch
            }
            autoplayExhausted = false
            val items = playable.map { it.toMediaItem(radioMix?.radioSessionId).ownedQueueItem(false, sourceLabel, playlistId) }
            if (items.none { it.localConfiguration != null }) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        playbackError = "This track has no playable audio URI"
                    )
                }
                intelligence?.stopRadio()
                return@launch
            }
            startPlayback(controller, items, selectedIndex,
                persist = { ids -> withContext(Dispatchers.IO) { queueDao.replaceQueue(ids) } },
                onPersistenceError = { error ->
                    _state.update { it.copy(playbackError = "Playing, but the resume queue could not be saved: ${error.message ?: "storage error"}") }
                })
        } } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _state.update { it.copy(isBuffering = false,
                playbackError = "Unable to start playback: ${error.message ?: error.javaClass.simpleName}") }
        } }
    }

    fun playSingleTrack(track: TrackEntity, allTracks: List<TrackEntity>) {
        val idx = allTracks.indexOfFirst { it.id == track.id }
        if (idx >= 0) {
            playTracks(allTracks, idx)
        } else {
            playTracks(listOf(track), 0)
        }
    }

    fun retryCurrentPlayback() {
        scope.launch { queueMutationMutex.withLock {
            val controller = awaitController()
            if (controller == null) {
                _state.update { it.copy(isBuffering = false, playbackError = "Playback service did not connect. Try again.") }
                return@withLock
            }
            clearPlaybackError()
            retryPlayback(controller)
        } }
    }

    /** Pause without replacing/seeking the library queue. A lease may restore only its unchanged session. */
    suspend fun pauseForReplay(): (Boolean) -> Unit = withContext(Dispatchers.Main.immediate) {
        queueMutationMutex.withLock {
            val controller = awaitController() ?: error("Playback service unavailable for Replay pause")
            val item = controller.currentMediaItem?.mediaId
            val index = controller.currentMediaItemIndex
            val position = controller.currentPosition
            val resume = controller.isPlaying && _state.value.sleepTimerOption == SleepTimerOption.OFF
            var unchanged = true
            var closed = false
            controller.pause()
            val listener = object : Player.Listener {
                override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) { unchanged = false }
                override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) { unchanged = false }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (playWhenReady) unchanged = false }
                override fun onPlayerError(error: PlaybackException) { unchanged = false }
            }
            controller.addListener(listener)
            val release: (Boolean) -> Unit = { allowResume ->
                if (!closed) {
                    closed = true
                    controller.removeListener(listener)
                    if (allowResume && resume && unchanged && mediaController === controller &&
                        !controller.playWhenReady && controller.currentMediaItem?.mediaId == item &&
                        controller.currentMediaItemIndex == index && kotlin.math.abs(controller.currentPosition - position) < 1000 &&
                        _state.value.sleepTimerOption == SleepTimerOption.OFF) {
                        // MediaSession's call-aware boundary still makes the final focus/call decision.
                        controller.play()
                    }
                }
            }
            release
        }
    }

    fun togglePlayPause() {
        scope.launch { queueMutationMutex.withLock {
            val controller=awaitController()
            if(controller==null) {
                _state.update { it.copy(isBuffering=false,playbackError="Playback service did not connect. Try again.") }
                return@withLock
            }
            if(controller.playWhenReady) controller.pause() else {
                if(controller.playbackState==Player.STATE_IDLE) controller.prepare()
                controller.play()
            }
        } }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        // The service's session boundary advances and starts the selected song, even if paused.
        // Keep one Next command owner; it also handles focus/call gating and an idle decoder.
        if (controller.hasNextMediaItem()) controller.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        // Previous selects the preceding track even when paused; service owns autoplay/focus.
        controller.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun seekRelative(deltaSeconds: Int) {
        val controller = mediaController ?: return
        val next = (controller.currentPosition + deltaSeconds * 1000L).coerceAtLeast(0L)
        controller.seekTo(next)
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val controller = mediaController ?: return
        val current = PlaybackService.fromExoRepeatMode(controller.repeatMode)
        val next = (current + 1) % 3
        controller.repeatMode = PlaybackService.toExoRepeatMode(next)
    }

    fun toggleCurrentFavourite() {
        val controller = mediaController
        if (controller != null) {
            controller.sendCustomCommand(
                SessionCommand(PlaybackService.COMMAND_TOGGLE_LIKE, Bundle.EMPTY),
                Bundle.EMPTY
            )
        }
        val current = _state.value.currentTrack ?: return
        _state.update { it.copy(currentTrack = current.copy(isFavourite = !current.isFavourite)) }
    }

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.setPlaybackSpeed(speed)
        _state.update { it.copy(playbackSpeed = speed) }
        scope.launch { preferencesRepository.setPlaybackSpeed(speed) }
    }

    fun setMediaVolumeRatio(ratio: Float) {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (ratio.coerceIn(0f, 1f) * maxVol).toInt()
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        _state.update { it.copy(mediaVolumeRatio = ratio.coerceIn(0f, 1f)) }
    }

    private fun sendEndOfTrackSleepState(
        controller: MediaController,
        option: SleepTimerOption = _state.value.sleepTimerOption
    ) {
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_END_OF_TRACK_SLEEP, Bundle.EMPTY),
            Bundle().apply { putBoolean("enabled", option == SleepTimerOption.END_OF_TRACK) }
        )
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        mediaController?.let { sendEndOfTrackSleepState(it, option) }
        _state.update {
            it.copy(
                sleepTimerOption = option,
                sleepRemainingSeconds = if (option.minutes > 0) option.minutes * 60 else 0
            )
        }
        if (option.minutes > 0) {
            sleepTimerJob = scope.launch {
                var remaining = option.minutes * 60
                while (remaining > 0 && isActive) {
                    delay(1000L)
                    remaining--
                    _state.update { it.copy(sleepRemainingSeconds = remaining) }
                }
                if (isActive) {
                    mediaController?.pause()
                    _state.update {
                        it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = 0)
                    }
                }
            }
        }
    }

    fun enqueueNext(track: TrackEntity) = enqueueBatch(listOf(track), next = true)
    fun enqueueEnd(track: TrackEntity) = enqueueBatch(listOf(track), next = false)

    /** One validated insertion preserves batch order and intentional repeats already queued. */
    fun enqueueBatch(tracks: List<TrackEntity>, next: Boolean) {
        scope.launch { queueMutationMutex.withLock {
            val available = com.neoplayer.app.data.media.validatedQueueBatch(tracks) { localValidator.validate(it) }
            if (available.isEmpty()) return@withLock
            val controller = awaitController()
            val count = controller?.mediaItemCount ?: withContext(Dispatchers.IO) { queueDao.getQueueTracksOnce().size }
            val insertAt = if (controller != null && !next) {
                val manual = remainingQueueIndices(controller).filter { controller.getMediaItemAt(it).mediaMetadata.extras?.getBoolean(QUEUE_MANUAL) == true }
                ((manual.maxOrNull() ?: controller.currentMediaItemIndex) + 1).coerceIn(0, count)
            } else com.neoplayer.app.data.media.queueBatchInsertionIndex(controller?.currentMediaItemIndex ?: -1, count, next)
            if (controller != null) {
                controller.addMediaItems(insertAt, available.map { it.toMediaItem().ownedQueueItem(true, _state.value.queuePresentation.source) })
                // Persist the actual timeline so streams/duplicate occurrences are not displaced.
                val ids = (0 until controller.mediaItemCount).mapNotNull { index ->
                    controller.getMediaItemAt(index).mediaId.toLongOrNull()?.takeIf { it > 0 }
                }
                withContext(Dispatchers.IO) { queueDao.replaceQueue(ids) }
            } else {
                val current = withContext(Dispatchers.IO) { queueDao.getQueueTracksOnce() }.toMutableList()
                current.addAll(insertAt, available)
                withContext(Dispatchers.IO) { queueDao.replaceQueue(current.map { it.id }) }
            }
        } }
    }

    private fun timelineIds(controller: MediaController): List<Long?> =
        (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it).mediaId.toLongOrNull() }

    private suspend fun persistTimeline(controller: MediaController) {
        val ids=timelineIds(controller).filterNotNull().filter { it>0 }
        withContext(Dispatchers.IO) { queueDao.replaceQueue(ids) }
    }

    private suspend fun queueProjection(controller: MediaController): List<Int>? {
        val visible=withContext(Dispatchers.IO) { queueDao.getQueueTracksOnce().map { it.id } }
        val projection=localQueueTimelineIndices(timelineIds(controller),visible)
        if(projection==null) {
            persistTimeline(controller)
            _state.update { it.copy(playbackError="The queue changed. Please try that action again.") }
        }
        return projection
    }

    private fun occurrenceIndex(controller: MediaController, token: String): Int? =
        (0 until controller.mediaItemCount).firstOrNull { index ->
            val item = controller.getMediaItemAt(index)
            (item.mediaMetadata.extras?.getString(QUEUE_TOKEN) ?: "restored:$index:${item.mediaId}") == token
        }

    fun playOccurrence(token: String) {
        val c = mediaController ?: return
        val index = occurrenceIndex(c, token) ?: return
        c.seekToDefaultPosition(index); c.play()
    }

    fun removeOccurrence(token: String) {
        scope.launch { queueMutationMutex.withLock {
            val c = mediaController ?: return@withLock
            val index = occurrenceIndex(c, token) ?: return@withLock
            if (index == c.currentMediaItemIndex) return@withLock
            c.removeMediaItem(index); persistTimeline(c); syncFromController(c)
        } }
    }

    fun moveOccurrence(from: String, to: String) {
        scope.launch { queueMutationMutex.withLock {
            val c = mediaController ?: return@withLock
            val a = occurrenceIndex(c, from) ?: return@withLock
            val b = occurrenceIndex(c, to) ?: return@withLock
            if (a == c.currentMediaItemIndex || b == c.currentMediaItemIndex) return@withLock
            c.moveMediaItem(a, b); persistTimeline(c); syncFromController(c)
        } }
    }

    fun clearManualUpcoming() {
        scope.launch { queueMutationMutex.withLock {
            val c = mediaController ?: return@withLock
            remainingQueueIndices(c).filter { c.getMediaItemAt(it).mediaMetadata.extras?.getBoolean(QUEUE_MANUAL) == true }
                .sortedDescending().forEach { c.removeMediaItem(it) }
            persistTimeline(c); syncFromController(c)
        } }
    }

    fun removeFromQueue(index: Int) {
        scope.launch { queueMutationMutex.withLock {
            val controller=mediaController?.takeIf { it.isConnected }
            if(controller!=null) {
                val actual=queueProjection(controller)?.getOrNull(index) ?: return@withLock
                controller.removeMediaItem(actual)
                persistTimeline(controller)
            } else {
                val rows=withContext(Dispatchers.IO) { queueDao.getQueueTracksOnce() }.toMutableList()
                if(index !in rows.indices) return@withLock
                rows.removeAt(index)
                withContext(Dispatchers.IO) { queueDao.replaceQueue(rows.map { it.id }) }
            }
        } }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        scope.launch { queueMutationMutex.withLock {
            val controller=mediaController?.takeIf { it.isConnected }
            if(controller!=null) {
                val projection=queueProjection(controller) ?: return@withLock
                val from=projection.getOrNull(fromIndex) ?: return@withLock
                val to=projection.getOrNull(toIndex) ?: return@withLock
                controller.moveMediaItem(from,to)
                persistTimeline(controller)
            } else {
                val rows=withContext(Dispatchers.IO) { queueDao.getQueueTracksOnce() }.toMutableList()
                if(fromIndex !in rows.indices || toIndex !in rows.indices) return@withLock
                rows.add(toIndex,rows.removeAt(fromIndex))
                withContext(Dispatchers.IO) { queueDao.replaceQueue(rows.map { it.id }) }
            }
        } }
    }

    fun shuffleUpcomingQueue() {
        scope.launch { queueMutationMutex.withLock {
            val controller=mediaController?.takeIf { it.isConnected } ?: return@withLock
            val count=controller.mediaItemCount
            val current=controller.currentMediaItemIndex
            // In-place moves retain current item, decoder, position, streams, metadata and duplicates.
            val order=((current+1).coerceIn(0,count) until count).shuffled()
            upcomingMovePlan(count,current,order).forEach { (from,to) -> controller.moveMediaItem(from,to) }
            persistTimeline(controller)
        } }
    }

    suspend fun removeConfirmedDeletedTrack(uri: android.net.Uri, mediaId: String?) = withContext(Dispatchers.Main.immediate) {
        queueMutationMutex.withLock {
            val controller = mediaController?.takeIf { it.isConnected }
            controller?.removeDeletedTrackFromQueue(uri, mediaId)
            if (controller != null) {
                persistTimeline(controller)
                syncFromController(controller)
            }
            if (controller != null && controller.mediaItemCount == 0) {
                intelligence?.stopRadio()
                _state.update { it.copy(currentTrack = null, queuePresentation = QueuePresentation(), isPlaying = false,
                    isBuffering = false, positionMs = 0L, durationMs = 0L, playbackError = null) }
            }
        }
    }

    fun clearQueue() {
        scope.launch { queueMutationMutex.withLock {
            intelligence?.stopRadio()
            mediaController?.clearMediaItems()
            withContext(Dispatchers.IO) { queueDao.clearQueue() }
            _state.update { it.copy(currentTrack=null,queuePresentation=QueuePresentation(),isPlaying=false,positionMs=0L,durationMs=0L) }
        } }
    }

    fun playQueueIndex(index: Int) {
        scope.launch { queueMutationMutex.withLock {
            val controller=mediaController?.takeIf { it.isConnected } ?: return@withLock
            val actual=queueProjection(controller)?.getOrNull(index) ?: return@withLock
            controller.seekToDefaultPosition(actual)
            controller.play()
        } }
    }

    fun getAvailableAudioOutputs(): List<String> {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val labels = devices.mapNotNull { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET ->
                    "Bluetooth · ${dev.productName}"
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                    "Wired Headphones"
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE ->
                    "USB Audio DAC"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ->
                    "Phone Speaker"
                else -> null
            }
        }.distinct()
        return labels.ifEmpty { listOf("Phone Speaker") }
    }

    fun refreshAudioOutputName() {
        val outputs = getAvailableAudioOutputs()
        val preferred = outputs.firstOrNull { !it.contains("Speaker") } ?: outputs.first()
        _state.update { it.copy(activeAudioOutput = preferred) }
    }

    private fun readSystemMediaVolumeRatio(): Float {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    fun release() {
        tickerJob?.cancel()
        sleepTimerJob?.cancel()
        autoplayJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
