package com.neoplayer.app.playback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.PlaybackException
import com.neoplayer.app.data.local.UserPreferences
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.neoplayer.app.MainActivity
import com.neoplayer.app.NeoPlayerApplication
import com.neoplayer.app.R
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.widget.ArtworkEffects
import com.neoplayer.app.widget.NeoPlayerWidgetProvider
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private lateinit var callAudioFocus: CallAwareAudioFocus
    private val audioEffectsManager = AudioEffectsManager()
    private val primaryNormalization = NormalizationAudioProcessor()
    private var incomingNormalization: NormalizationAudioProcessor? = null
    private lateinit var crossfade: CrossfadeEngine
    private var crossfadeSeconds = 0
    private var endOfTrackSleep = false
    private var crossfadePreferences = UserPreferences()
    private var incomingEffects: AudioEffectsManager? = null
    // Excludes metadata: artwork/tag refreshes must not interrupt either decoder.
    private var crossfadeQueueIdentity: List<Pair<String, MediaItem.LocalConfiguration?>> = emptyList()

    private var positionPersistJob: Job? = null
    private var liveNotifJob: Job? = null
    private var currentTrackEntity: TrackEntity? = null
    private val listeningTracker = ListeningTracker()
    private var learningEpoch = 0L
    private val measuredWrites = kotlinx.coroutines.channels.Channel<com.neoplayer.app.data.local.MeasuredSessionEntity>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val measurementScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var radioExtension: Job? = null
    private var activeRadioSessionId: String? = null
    private val playedQueueOccurrences = mutableSetOf<String>()
    private val restoreGuard = PlaybackRestoreGuard()
    private val checkpointGate = PlaybackCheckpointGate()
    private val measuredCheckpointGate = MeasuredCheckpointGate()
    private val unavailableEvictions = mutableSetOf<Long>()
    private var livePillEnabled: Boolean = true
    @Volatile
    private var cachedCompactRemoteViews: RemoteViews? = null
    @Volatile
    private var cachedBigRemoteViews: RemoteViews? = null

    private val app: NeoPlayerApplication
        get() = application as NeoPlayerApplication

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        measurementScope.launch {
            for (row in measuredWrites) runCatching { app.container.intelligence.record(row) }
            measurementScope.cancel()
        }
        serviceScope.launch {
            app.database.intelligenceDao().observeState().collect { learningEpoch = it?.epoch ?: 0 }
        }

        serviceScope.launch {
            app.database.intelligenceDao().observeActiveRadio().collect { activeRadioSessionId = it?.id }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(NeoHybridDataSourceFactory(this))

        player = ExoPlayer.Builder(this, NormalizingRenderersFactory(this, primaryNormalization))
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                audioEffectsManager.attachToAudioSession(audioSessionId)
            }
        })

        crossfade = CrossfadeEngine(Media3CrossfadeDeck(player), ::prepareCrossfadeIncoming)
        callAudioFocus = CallAwareAudioFocus(this, player, serviceScope, onCallPause = { crossfade.cancel() })
        player.addListener(playerListener)
        observeLibraryAvailability()
        serviceScope.launch {
            while (isActive) {
                if (crossfadeSeconds > 0) {
                    val next = player.nextMediaItemIndex
                    fun local(index: Int): Boolean {
                        if (index !in 0 until player.mediaItemCount) return false
                        return player.getMediaItemAt(index).localConfiguration?.uri?.scheme in
                            setOf("content", "file", "android.resource")
                    }
                    crossfade.tick(
                        SystemClock.elapsedRealtime(), crossfadeSeconds, endOfTrackSleep,
                        player.currentMediaItemIndex, next,
                        player.repeatMode == Player.REPEAT_MODE_ONE, crossfadeQueueIdentity,
                        callAudioFocus.allowsCrossfade && local(player.currentMediaItemIndex) && local(next)
                    )
                }
                delay(if (crossfadeSeconds > 0) 50L else 500L)
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_now_playing", true)
        }
        val sessionActivityPending = PendingIntent.getActivity(
            this,
            1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, callAudioFocus.sessionPlayer)
            .setSessionActivity(sessionActivityPending)
            .setCallback(sessionCallback)
            .setBitmapLoader(sessionBitmapLoader)
            .build()

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_notification_note)
            }

        setMediaNotificationProvider(object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val base = defaultProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback
                )
                // On Android < 13 (where OS does not auto-paint MediaStyle cards with full-bleed album art),
                // attach our full-bleed Album Art RemoteViews directly to the primary media notification too!
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    cachedCompactRemoteViews?.let { base.notification.contentView = it }
                    cachedBigRemoteViews?.let { base.notification.bigContentView = it }
                }
                return base
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: Bundle
            ): Boolean {
                return defaultProvider.handleCustomCommand(session, action, extras)
            }
        })

        observePreferencesAndRestore()
    }

    /**
     * Custom MediaSession BitmapLoader so Android's System Media Player notification & lockscreen
     * ALWAYS paint the playing song's album art (MediaStore URI, embedded ID3 art, or Chameleon
     * cover art fallback) as the full-bleed background image of the media notification.
     */
    private val sessionBitmapLoader = object : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean {
            return mimeType.startsWith("image/")
        }

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            val future = SettableFuture.create<Bitmap>()
            serviceScope.launch(Dispatchers.IO) {
                val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
                if (bmp != null) {
                    future.set(bmp)
                } else {
                    future.setException(IllegalArgumentException("Unable to decode artwork bytes"))
                }
            }
            return future
        }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            val future = SettableFuture.create<Bitmap>()
            serviceScope.launch(Dispatchers.IO) {
                try {
                    val track = if (uri.scheme == "neoart") {
                        val tid = uri.lastPathSegment?.toLongOrNull()
                        currentTrackEntity?.takeIf { it.id == tid }
                            ?: tid?.let { app.database.trackDao().getTrackById(it) }
                    } else {
                        currentTrackEntity?.takeIf { it.artworkUri == uri.toString() }
                            ?: app.database.trackDao().getTrackByArtworkUri(uri.toString())
                    }

                    val artUriStr = if (uri.scheme == "neoart") track?.artworkUri else uri.toString()
                    val bmp = ArtworkEffects.resolveTrackAlbumArtBitmap(
                        context = this@PlaybackService,
                        artworkUri = artUriStr,
                        contentUri = track?.contentUri,
                        seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}",
                        primaryArgb = track?.dominantColorArgb ?: 0,
                        secondaryArgb = track?.secondaryColorArgb ?: 0,
                        targetSize = 640
                    )
                    future.set(bmp)
                } catch (t: Throwable) {
                    future.setException(t)
                }
            }
            return future
        }
    }

    private fun prepareCrossfadeIncoming(index: Int): CrossfadeDeck {
        val effects = AudioEffectsManager()
        val normalization = NormalizationAudioProcessor().apply {
            setEnabled(crossfadePreferences.volumeNormalization)
        }
        val preview = ExoPlayer.Builder(this, NormalizingRenderersFactory(this, normalization))
            .setMediaSourceFactory(DefaultMediaSourceFactory(this)
                .setDataSourceFactory(NeoHybridDataSourceFactory(this)))
            // The primary alone owns focus and the becoming-noisy receiver.
            .setAudioAttributes(player.audioAttributes, false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        try {
            incomingEffects = effects
            incomingNormalization = normalization
            applyIncomingEffects()
            preview.addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioSessionIdChanged(
                    eventTime: AnalyticsListener.EventTime, audioSessionId: Int
                ) { effects.attachToAudioSession(audioSessionId) }
            })
            preview.volume = 0f
            preview.playbackParameters = player.playbackParameters
            preview.setMediaItem(player.getMediaItemAt(index))
            preview.prepare()
        } catch (t: Exception) {
            preview.release()
            effects.release()
            incomingEffects = null
            incomingNormalization = null
            throw t
        }
        return Media3CrossfadeDeck(preview) {
            preview.release()
            effects.release()
            incomingEffects = null
            incomingNormalization = null
        }
    }

    private fun applyIncomingEffects() {
        val prefs = crossfadePreferences
        incomingNormalization?.setEnabled(prefs.volumeNormalization)
        incomingEffects?.updateSettings(
            eqEnabled = prefs.equalizerEnabled, bandsMb = prefs.bandLevels,
            bassBoost = prefs.bassBoostLevel,
            loudnessGainMb = if (prefs.volumeNormalization) 0 else prefs.loudnessGainMb
        )
    }

    private fun observeLibraryAvailability() {
        serviceScope.launch {
            app.database.trackDao().observeTrackedTracks().collect { rows ->
                val byId = rows.associateBy { it.id }
                var changed = false
                for (index in player.mediaItemCount - 1 downTo 0) {
                    val item = player.getMediaItemAt(index)
                    val id = item.mediaId.toLongOrNull()?.takeIf { it > 0 } ?: continue
                    val row = byId[id]
                    if (row == null || row.isExcluded || row.availability != "AVAILABLE") {
                        crossfade.cancel()
                        if(index == player.currentMediaItemIndex) unavailableEvictions += id
                        if (player.mediaItemCount == 1) player.stop()
                        player.removeMediaItem(index)
                        changed = true
                    } else if (item.localConfiguration?.uri?.toString() != row.contentUri) {
                        crossfade.cancel()
                        player.replaceMediaItem(index, row.toMediaItem(item.radioSessionId).buildUpon()
                            .setMediaMetadata(row.toMediaItem(item.radioSessionId).mediaMetadata.buildUpon().setExtras(item.mediaMetadata.extras).build()).build())
                        changed = true
                    }
                }
                if (changed) {
                    val ids = (0 until player.mediaItemCount).mapNotNull {
                        player.getMediaItemAt(it).mediaId.toLongOrNull()?.takeIf { id -> id > 0 }
                    }
                    withContext(Dispatchers.IO) { app.database.queueDao().replaceQueue(ids) }
                    if (player.mediaItemCount == 0) {
                        currentTrackEntity = null
                        pushWidgetState(); pushLiveAlbumArtNotification()
                    }
                }
            }
        }
    }

    private fun observePreferencesAndRestore() {
        val restoreRevision = restoreGuard.revision
        serviceScope.launch {
            val prefs = app.preferencesRepository.getSnapshot()
            primaryNormalization.setEnabled(prefs.volumeNormalization)
            livePillEnabled = prefs.liveNotificationPill
            player.shuffleModeEnabled = prefs.shuffleEnabled
            player.repeatMode = toExoRepeatMode(prefs.repeatMode)
            player.setPlaybackSpeed(prefs.playbackSpeed)
            audioEffectsManager.updateSettings(
                eqEnabled = prefs.equalizerEnabled,
                bandsMb = prefs.bandLevels,
                bassBoost = prefs.bassBoostLevel,
                loudnessGainMb = if (prefs.volumeNormalization) 0 else prefs.loudnessGainMb
            )

            if (prefs.resumeOnLaunch) {
                restoreSavedQueuePaused(prefs.lastQueueIndex, prefs.lastPositionMs, restoreRevision)
            }
            refreshCustomButtons()
        }

        serviceScope.launch {
            app.preferencesRepository.preferencesFlow.collect { prefs ->
                if (crossfadeSeconds != prefs.crossfadeSeconds) crossfade.cancel()
                crossfadeSeconds = prefs.crossfadeSeconds.coerceIn(0, 12)
                crossfadePreferences = prefs
                primaryNormalization.setEnabled(prefs.volumeNormalization)
                applyIncomingEffects()
                val prevLivePill = livePillEnabled
                livePillEnabled = prefs.liveNotificationPill
                audioEffectsManager.updateSettings(
                    eqEnabled = prefs.equalizerEnabled,
                    bandsMb = prefs.bandLevels,
                    bassBoost = prefs.bassBoostLevel,
                    loudnessGainMb = if (prefs.volumeNormalization) 0 else prefs.loudnessGainMb
                )
                if (prevLivePill != livePillEnabled) {
                    if (livePillEnabled) {
                        pushLiveAlbumArtNotification()
                    } else {
                        cancelLiveAlbumArtNotification()
                    }
                }
            }
        }
    }

    private suspend fun restoreSavedQueuePaused(savedIndex: Int, savedPositionMs: Long, restoreRevision: Long) {
        if (!restoreGuard.mayRestore(restoreRevision, player.mediaItemCount > 0, player.playWhenReady)) return
        val tracks = withContext(Dispatchers.IO) {
            app.database.queueDao().getQueueTracksOnce()
        }
        if (tracks.isEmpty()) return
        val validator = LocalPlaybackValidator(this, app.database.trackDao())
        val available = tracks.mapNotNull { validator.validate(it) }
        withContext(Dispatchers.IO) { app.database.queueDao().pruneUnavailable() }
        if (available.isEmpty()) return
        val radio = withContext(Dispatchers.IO) { app.database.intelligenceDao().activeRadio() }
        val owner = radioForRestoredQueue(radio?.id,
            radio?.let { com.neoplayer.app.data.media.NeoIntelligenceRepository.decodeIds(it.seenIdsJson) }.orEmpty(),available.map { it.id })
        val items = QueueOwnershipStore(this).restore(available.map { it.toMediaItem(owner) })
        val safeIndex = retainAvailableQueue(tracks, savedIndex, available.associateBy { it.id }).second.takeIf { it >= 0 } ?: 0
        // Validation/Room reads can finish after a tap has already started a fresh queue.
        // No suspensions between this ownership check and the paused installation.
        if (!restoreGuard.mayRestore(restoreRevision, player.mediaItemCount > 0, player.playWhenReady)) return
        playedQueueOccurrences.clear()
        items.take(safeIndex).mapNotNullTo(playedQueueOccurrences) { it.mediaMetadata.extras?.getString(QUEUE_TOKEN) }
        player.setMediaItems(items, safeIndex, savedPositionMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = false
        currentTrackEntity = available.getOrNull(safeIndex)
        ensureActiveMediaItemHasArtworkBytes(currentTrackEntity)
        pushWidgetState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val isWidgetAction = action?.startsWith("com.neoplayer.app.playback.ACTION_WIDGET_") == true
        if (isWidgetAction && !player.isPlaying) {
            ensureTemporaryForeground()
        }
        when (action) {
            ACTION_WIDGET_TOGGLE_LIKE -> handleToggleLike()
            ACTION_WIDGET_CYCLE_REPEAT -> handleCycleRepeat()
            ACTION_WIDGET_TOGGLE_SHUFFLE -> {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
            }
            ACTION_WIDGET_PREV -> {
                if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                else player.seekTo(0L)
            }
            ACTION_WIDGET_PLAY_PAUSE -> {
                if (player.isPlaying) {
                    callAudioFocus.pause()
                } else {
                    if (player.mediaItemCount == 0) {
                        serviceScope.launch {
                            val tracks = withContext(Dispatchers.IO) { app.database.trackDao().getAllTracksOnce() }
                            if (tracks.isNotEmpty()) {
                                withContext(Dispatchers.IO) { app.database.queueDao().replaceQueue(tracks.map { it.id }) }
                                player.setMediaItems(tracks.map { it.toMediaItem() })
                                player.prepare()
                                callAudioFocus.play()
                            } else {
                                stopTemporaryForegroundIfIdle()
                            }
                        }
                    } else {
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        callAudioFocus.play()
                    }
                }
            }
            ACTION_WIDGET_NEXT -> {
                callAudioFocus.sessionPlayer.seekToNextMediaItem()
            }
        }
        val result = super.onStartCommand(intent, flags, startId)
        if (isWidgetAction && action != ACTION_WIDGET_PLAY_PAUSE && !player.playWhenReady) {
            stopTemporaryForegroundIfIdle()
        }
        return result
    }

    private fun ensureTemporaryForeground() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_note)
            .setContentTitle(currentTrackEntity?.title ?: getString(R.string.app_name))
            .setContentText(currentTrackEntity?.artist ?: getString(R.string.widget_default_subtitle))
            .setSilent(true)
            .setOngoing(false)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun stopTemporaryForegroundIfIdle() {
        if (!player.playWhenReady && !player.isPlaying) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(COMMAND_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_END_OF_TRACK_SLEEP, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    val reqUri = item.requestMetadata.mediaUri
                    if (reqUri != null) {
                        item.buildUpon().setUri(reqUri).build()
                    } else {
                        item
                    }
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_TOGGLE_LIKE -> handleToggleLike()
                COMMAND_CYCLE_REPEAT -> handleCycleRepeat()
                COMMAND_END_OF_TRACK_SLEEP -> {
                    endOfTrackSleep = args.getBoolean("enabled")
                    if (endOfTrackSleep) crossfade.cancel()
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            restoreGuard.onPlayerMutation()
            val identity = (0 until player.mediaItemCount).map {
                player.getMediaItemAt(it).let { item -> item.mediaId to item.localConfiguration }
            }
            if (identity != crossfadeQueueIdentity) crossfade.cancel()
            crossfadeQueueIdentity = identity
            QueueOwnershipStore(this@PlaybackService).save((0 until player.mediaItemCount).map { player.getMediaItemAt(it) })
            prioritizeManualShuffle()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            restoreGuard.onPlayerMutation()
            if (!playWhenReady) crossfade.cancel()
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) crossfade.cancel()
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            sampleListening(discontinuity=true)
            crossfade.cancel()
        }

        override fun onPlayerErrorChanged(error: PlaybackException?) {
            if (error == null) mediaSession?.let { session ->
                session.setSessionExtras(playbackFailureExtras(session.sessionExtras, null, null))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Capture the original renderer exception before MediaSession drops its stack in IPC.
            mediaSession?.let { session ->
                session.setSessionExtras(playbackFailureExtras(session.sessionExtras, error, player.currentMediaItem?.mediaId))
            }
            sampleListening()
            finishListening("ERROR")
            crossfade.cancel()
            val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
            if (id > 0) serviceScope.launch {
                val row = withContext(Dispatchers.IO) { app.database.trackDao().getTrackById(id) } ?: return@launch
                LocalPlaybackValidator(this@PlaybackService, app.database.trackDao()).validate(row)
                // Invalid local access updates Room; the availability collector evicts the item.
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            sampleListening()
            if (isPlaying) {
                startCheckpointLoop()
            } else {
                stopCheckpointLoop()
                persistCheckpointNow()
            }
            pushWidgetState()
            pushLiveAlbumArtNotification()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (oldPosition.mediaItemIndex != newPosition.mediaItemIndex || oldPosition.mediaItem != newPosition.mediaItem) {
                oldPosition.mediaItem?.mediaMetadata?.extras?.getString(QUEUE_TOKEN)?.let { playedQueueOccurrences += it }
            }
            val oldId = oldPosition.mediaItem?.mediaId?.toLongOrNull()
            val newId = newPosition.mediaItem?.mediaId?.toLongOrNull()
            // Credit only the tail actually reached on the old item, then close at the boundary.
            if (oldId == currentTrackEntity?.id) {
                sampleListening(oldId, oldPosition.positionMs, player.isPlaying)
            }
            if (oldId != newId || oldPosition.mediaItemIndex != newPosition.mediaItemIndex || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                val end = when(reason) {
                    Player.DISCONTINUITY_REASON_AUTO_TRANSITION -> "AUTO"
                    Player.DISCONTINUITY_REASON_REMOVE -> if(oldId?.let { unavailableEvictions.remove(it) } == true) "REMOVED" else "MANUAL"
                    Player.DISCONTINUITY_REASON_INTERNAL -> "INTERNAL"
                    else -> "MANUAL"
                }
                finishListening(end)
            } else sampleListening(newId,newPosition.positionMs,player.isPlaying,discontinuity=true)
            if (reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                reason != Player.DISCONTINUITY_REASON_INTERNAL
            ) crossfade.onDiscontinuity(newPosition.mediaItemIndex, newPosition.positionMs)
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                pushLiveAlbumArtNotification()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if(playbackState == Player.STATE_ENDED) { sampleListening(); finishListening("ENDED") }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            prioritizeManualShuffle()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                crossfade.onAutomaticTransition(player.currentMediaItemIndex, SystemClock.elapsedRealtime())
            } else if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                crossfade.cancel()
            }
            val trackId = mediaItem?.mediaId?.toLongOrNull()
            serviceScope.launch {
                val loadedTrack = if (trackId != null) {
                    if (trackId > 0L) {
                        withContext(Dispatchers.IO) { app.database.trackDao().getTrackById(trackId) }
                    } else {
                        mediaItem.toTransientTrackEntity(trackId)
                    }
                } else null
                if (player.currentMediaItem?.mediaId != mediaItem?.mediaId) return@launch
                currentTrackEntity = loadedTrack
                currentTrackEntity?.let { track ->
                    if (track.id > 0 && LocalPlaybackValidator(this@PlaybackService, app.database.trackDao()).validate(track) == null) {
                        return@launch
                    }
                    if (player.currentMediaItem?.mediaId != mediaItem?.mediaId) return@launch

                }
                sampleListening()
                maybeExtendRadio()
                ensureActiveMediaItemHasArtworkBytes(currentTrackEntity)
                refreshCustomButtons()
                pushWidgetState()
                pushLiveAlbumArtNotification()
                persistCheckpointNow()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            crossfade.cancel()
            serviceScope.launch {
                app.preferencesRepository.setRepeatMode(fromExoRepeatMode(repeatMode))
                refreshCustomButtons()
                pushWidgetState()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            crossfade.cancel()
            prioritizeManualShuffle()
            serviceScope.launch {
                app.preferencesRepository.setShuffleEnabled(shuffleModeEnabled)
                pushWidgetState()
            }
        }
    }

    private fun prioritizeManualShuffle() {
        if (!player.shuffleModeEnabled || player.currentMediaItemIndex !in 0 until player.mediaItemCount) return
        val timeline = player.currentTimeline
        val order = mutableListOf<Int>()
        val seen = mutableSetOf<Int>()
        var cursor = timeline.getFirstWindowIndex(true)
        while (cursor != C.INDEX_UNSET && seen.add(cursor)) {
            order += cursor
            cursor = timeline.getNextWindowIndex(cursor, Player.REPEAT_MODE_OFF, true)
        }
        val manual = mutableSetOf<Int>()
        val played = mutableSetOf<Int>()
        val liveTokens = mutableSetOf<String>()
        order.forEach { index ->
            val extras = player.getMediaItemAt(index).mediaMetadata.extras
            if (extras?.getBoolean(QUEUE_MANUAL) == true) manual += index
            extras?.getString(QUEUE_TOKEN)?.let { token ->
                liveTokens += token
                if (token in playedQueueOccurrences) played += index
            }
        }
        playedQueueOccurrences.retainAll(liveTokens)
        val priority = prioritizedShuffleOrder(order, player.currentMediaItemIndex, manual, played)
        if (priority != order) player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(priority.toIntArray(), 0L))
    }

    private fun handleToggleLike() {
        val trackId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: currentTrackEntity?.id ?: return
        serviceScope.launch {
            val updated = withContext(Dispatchers.IO) {
                val track = app.database.trackDao().getTrackById(trackId) ?: return@withContext null
                val nextFav = !track.isFavourite
                app.database.trackDao().setFavourite(trackId, nextFav)
                track.copy(isFavourite = nextFav)
            }
            if (updated != null) {
                currentTrackEntity = updated
                refreshCustomButtons()
                pushWidgetState()
                pushLiveAlbumArtNotification()
            }
        }
    }

    private fun handleCycleRepeat() {
        val current = fromExoRepeatMode(player.repeatMode)
        val next = (current + 1) % 3
        player.repeatMode = toExoRepeatMode(next)
    }

    private fun refreshCustomButtons() {
        val session = mediaSession ?: return
        val isFav = currentTrackEntity?.isFavourite ?: false
        val repeatInt = fromExoRepeatMode(player.repeatMode)

        val likeButton = CommandButton.Builder(
            if (isFav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(getString(R.string.action_toggle_like))
            .setCustomIconResId(
                if (isFav) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
            )
            .setSessionCommand(SessionCommand(COMMAND_TOGGLE_LIKE, Bundle.EMPTY))
            .build()

        val repeatIconConst = when (repeatInt) {
            2 -> CommandButton.ICON_REPEAT_ONE
            1 -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val repeatRes = when (repeatInt) {
            2 -> R.drawable.ic_media_repeat_one
            1 -> R.drawable.ic_media_repeat_all
            else -> R.drawable.ic_media_repeat_off
        }
        val repeatButton = CommandButton.Builder(repeatIconConst)
            .setDisplayName(getString(R.string.action_cycle_repeat))
            .setCustomIconResId(repeatRes)
            .setSessionCommand(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        session.setCustomLayout(listOf(likeButton, repeatButton))
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Posts & live-updates the full-bleed Album-Art Live Music Notification Card in the
     * notification shade, featuring the playing song's cover art as its background image,
     * a live ticking Chronometer, vinyl disc art, and instant Like / Prev / Play-Pause / Next controls.
     */
    private fun pushLiveAlbumArtNotification() {
        if (!livePillEnabled) {
            cancelLiveAlbumArtNotification()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val track = currentTrackEntity
        val meta = player.currentMediaItem?.mediaMetadata
        if (track == null && meta == null) {
            cancelLiveAlbumArtNotification()
            return
        }

        val title = track?.title ?: meta?.title?.toString() ?: getString(R.string.app_name)
        val artist = track?.artist ?: meta?.artist?.toString() ?: getString(R.string.widget_default_subtitle)
        val album = track?.album ?: meta?.albumTitle?.toString() ?: getString(R.string.widget_default_album)
        val artUri = track?.artworkUri ?: meta?.artworkUri?.toString()
        val contentUri = track?.contentUri
        val isPlaying = player.isPlaying
        val isFav = track?.isFavourite ?: false
        val posMs = player.currentPosition.coerceAtLeast(0L)
        val domArgb = track?.dominantColorArgb ?: 0
        val secArgb = track?.secondaryColorArgb ?: 0

        liveNotifJob?.cancel()
        liveNotifJob = serviceScope.launch {
            val (compactBg, bigBg, discArt) = withContext(Dispatchers.IO) {
                val rawArt = ArtworkEffects.resolveTrackAlbumArtBitmap(
                    context = this@PlaybackService,
                    artworkUri = artUri,
                    contentUri = contentUri,
                    seed = "$album-$artist",
                    primaryArgb = domArgb,
                    secondaryArgb = secArgb,
                    targetSize = 512
                )
                val cBg = ArtworkEffects.liveNotificationBackgroundBitmap(
                    source = rawArt,
                    width = 720,
                    height = 190,
                    cornerRadiusPx = 32f
                )
                val bBg = ArtworkEffects.liveNotificationBackgroundBitmap(
                    source = rawArt,
                    width = 720,
                    height = 340,
                    cornerRadiusPx = 36f
                )
                val disc = ArtworkEffects.circularVinylBitmap(rawArt, targetSize = 156)
                Triple(cBg, bBg, disc)
            }

            val openIntent = Intent(this@PlaybackService, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_now_playing", true)
            }
            val openPending = PendingIntent.getActivity(
                this@PlaybackService,
                210,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val likePending = serviceActionPendingIntent(ACTION_WIDGET_TOGGLE_LIKE, 211)
            val prevPending = serviceActionPendingIntent(ACTION_WIDGET_PREV, 212)
            val playPending = serviceActionPendingIntent(ACTION_WIDGET_PLAY_PAUSE, 213)
            val nextPending = serviceActionPendingIntent(ACTION_WIDGET_NEXT, 214)

            val chronoBase = SystemClock.elapsedRealtime() - posMs
            val badgeText = getString(if (isPlaying) R.string.notif_live_now_playing else R.string.notif_paused_badge)
            val playIcon = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            val likeIcon = if (isFav) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline

            val compactViews = RemoteViews(packageName, R.layout.notification_live_music).apply {
                setImageViewBitmap(R.id.notif_bg_art, compactBg)
                setImageViewBitmap(R.id.notif_disc_art, discArt)
                setTextViewText(R.id.notif_live_badge, badgeText)
                setChronometer(R.id.notif_chronometer, chronoBase, null, isPlaying)
                setTextViewText(R.id.notif_title, title)
                setTextViewText(R.id.notif_artist, artist)
                setImageViewResource(R.id.notif_btn_like, likeIcon)
                setImageViewResource(R.id.notif_btn_play_pause, playIcon)
                setOnClickPendingIntent(R.id.notif_live_root, openPending)
                setOnClickPendingIntent(R.id.notif_btn_like, likePending)
                setOnClickPendingIntent(R.id.notif_btn_prev, prevPending)
                setOnClickPendingIntent(R.id.notif_btn_play_pause, playPending)
                setOnClickPendingIntent(R.id.notif_btn_next, nextPending)
            }

            val bigViews = RemoteViews(packageName, R.layout.notification_live_music_big).apply {
                setImageViewBitmap(R.id.notif_bg_art, bigBg)
                setImageViewBitmap(R.id.notif_disc_art, discArt)
                setTextViewText(R.id.notif_live_badge, badgeText)
                setChronometer(R.id.notif_chronometer, chronoBase, null, isPlaying)
                setTextViewText(R.id.notif_album, album)
                setTextViewText(R.id.notif_title, title)
                setTextViewText(R.id.notif_artist, artist)
                setImageViewResource(R.id.notif_btn_like, likeIcon)
                setImageViewResource(R.id.notif_btn_play_pause, playIcon)
                setOnClickPendingIntent(R.id.notif_live_big_root, openPending)
                setOnClickPendingIntent(R.id.notif_btn_like, likePending)
                setOnClickPendingIntent(R.id.notif_btn_prev, prevPending)
                setOnClickPendingIntent(R.id.notif_btn_play_pause, playPending)
                setOnClickPendingIntent(R.id.notif_btn_next, nextPending)
            }

            cachedCompactRemoteViews = compactViews
            cachedBigRemoteViews = bigViews

            val notification = NotificationCompat.Builder(this@PlaybackService, LIVE_PILL_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_note)
                .setContentTitle(title)
                .setContentText(artist)
                .setSubText(if (isPlaying) "LIVE" else "Paused")
                .setContentIntent(openPending)
                .setCustomContentView(compactViews)
                .setCustomBigContentView(bigViews)
                .setCustomHeadsUpContentView(compactViews)
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(LIVE_PILL_NOTIFICATION_ID, notification)
        }
    }

    private fun ensureActiveMediaItemHasArtworkBytes(track: TrackEntity?) {
        val curIdx = player.currentMediaItemIndex
        val curItem = player.currentMediaItem ?: return
        if (curIdx < 0 || curItem.mediaMetadata.artworkData != null) return
        val artUri = track?.artworkUri ?: curItem.mediaMetadata.artworkUri?.toString()
        val contentUri = track?.contentUri
        val seed = "${track?.album ?: "Neo"}-${track?.artist ?: "Player"}"
        val domArgb = track?.dominantColorArgb ?: 0
        val secArgb = track?.secondaryColorArgb ?: 0

        serviceScope.launch {
            val jpegBytes = withContext(Dispatchers.IO) {
                val raw = ArtworkEffects.resolveTrackAlbumArtBitmap(
                    context = this@PlaybackService,
                    artworkUri = artUri,
                    contentUri = contentUri,
                    seed = seed,
                    primaryArgb = domArgb,
                    secondaryArgb = secArgb,
                    targetSize = 600
                )
                ArtworkEffects.encodeBitmapJpegBytes(raw, quality = 86)
            }
            if (player.currentMediaItemIndex == curIdx && player.currentMediaItem?.mediaId == curItem.mediaId) {
                val enrichedMeta = curItem.mediaMetadata.buildUpon()
                    .setArtworkData(jpegBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    .build()
                player.replaceMediaItem(
                    curIdx,
                    curItem.buildUpon().setMediaMetadata(enrichedMeta).build()
                )
            }
        }
    }

    private fun cancelLiveAlbumArtNotification() {
        liveNotifJob?.cancel()
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(LIVE_PILL_NOTIFICATION_ID)
    }

    private fun pushWidgetState() {
        val meta = player.currentMediaItem?.mediaMetadata
        val title = currentTrackEntity?.title ?: meta?.title?.toString() ?: "Neo Player"
        val artist = currentTrackEntity?.artist ?: meta?.artist?.toString() ?: "Tap to browse music"
        val album = currentTrackEntity?.album ?: meta?.albumTitle?.toString() ?: "Local Library"
        val artUri = currentTrackEntity?.artworkUri ?: meta?.artworkUri?.toString()
        val isFav = currentTrackEntity?.isFavourite ?: false
        val repeatInt = fromExoRepeatMode(player.repeatMode)

        NeoPlayerWidgetProvider.saveAndBroadcastState(
            context = this,
            title = title,
            artist = artist,
            album = album,
            artworkUri = artUri,
            isPlaying = player.isPlaying,
            isFavourite = isFav,
            repeatMode = repeatInt,
            shuffleEnabled = player.shuffleModeEnabled
        )
    }

    private fun sampleListening(id: Long? = player.currentMediaItem?.mediaId?.toLongOrNull(),
        position: Long = player.currentPosition, playing: Boolean = player.isPlaying,
        discontinuity: Boolean = false) {
        val track = currentTrackEntity ?: return
        // Metadata loads asynchronously: never attribute a new item to the old row.
        if(track.id != id) return
        listeningTracker.sample(id,track.durationMs,position,playing,SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),learningEpoch,player.playbackParameters.speed,discontinuity)
            .filter { measuredCheckpointGate.shouldPersist(it,force=!playing || discontinuity) }
            .forEach { measuredWrites.trySend(it) }
    }

    private fun finishListening(reason: String) {
        listeningTracker.finish(reason,System.currentTimeMillis(),SystemClock.elapsedRealtime())?.let { measuredWrites.trySend(it) }
    }

    private fun maybeExtendRadio() {
        val expected=player.currentMediaItem?.radioSessionId ?: return
        if(expected!=activeRadioSessionId || radioExtension?.isActive == true || !player.isPlaying ||
            player.repeatMode == Player.REPEAT_MODE_ONE || endOfTrackSleep ||
            player.mediaItemCount-player.currentMediaItemIndex>4) return
        val identity=crossfadeQueueIdentity.toList()
        radioExtension=serviceScope.launch {
            val mix=app.container.intelligence.extendRadio(expected) ?: return@launch
            val validator=LocalPlaybackValidator(this@PlaybackService,app.database.trackDao())
            val valid=mix.tracks.mapNotNull { validator.validate(it) }
            val session=withContext(Dispatchers.IO) { app.database.intelligenceDao().activeRadio() }
            // No suspensions between this ownership check and timeline mutation.
            if(!mayAppendRadio(expected,mix.radioSessionId,session?.id,player.currentMediaItem?.radioSessionId,
                    crossfadeQueueIdentity==identity,player.isPlaying,player.repeatMode==Player.REPEAT_MODE_ONE,endOfTrackSleep)) return@launch
            val queued=(0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            player.addMediaItems(valid.filter { it.id.toString() !in queued }.map { it.toMediaItem(expected).ownedQueueItem(false, "Neo Radio") })
            val ids=(0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaId.toLongOrNull()?.takeIf { id -> id>0 } }
            withContext(Dispatchers.IO) { app.database.queueDao().replaceQueue(ids) }
        }
    }

    private fun startCheckpointLoop() {
        positionPersistJob?.cancel()
        positionPersistJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                sampleListening()
                maybeExtendRadio()
                if(checkpointGate.shouldPersist(SystemClock.elapsedRealtime())) persistCheckpointNow()
            }
        }
    }

    private fun stopCheckpointLoop() {
        positionPersistJob?.cancel()
        positionPersistJob = null
    }

    private fun persistCheckpointNow() {
        val trackId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L
        val index = player.currentMediaItemIndex
        val pos = player.currentPosition
        serviceScope.launch {
            app.preferencesRepository.savePlaybackCheckpoint(trackId, index, pos)
        }
    }

    override fun onDestroy() {
        sampleListening()
        finishListening("SERVICE_STOP")
        measuredWrites.close()
        callAudioFocus.close()
        crossfade.cancel()
        persistCheckpointNow()
        cancelLiveAlbumArtNotification()
        // Drop the DSP handles with the session, otherwise the effects leak the old curve into the
        // next audio session.
        runCatching { audioEffectsManager.release() }
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val playbackChannel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            val livePillChannel = NotificationChannel(
                LIVE_PILL_CHANNEL_ID,
                getString(R.string.notification_channel_live_pill),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(playbackChannel)
            nm.createNotificationChannel(livePillChannel)
        }
    }

    companion object {
        const val CHANNEL_ID = "neo_player_playback"
        const val LIVE_PILL_CHANNEL_ID = "neo_player_live_pill"
        const val NOTIFICATION_ID = 4001
        const val LIVE_PILL_NOTIFICATION_ID = 4002

        const val COMMAND_END_OF_TRACK_SLEEP = "com.neoplayer.app.playback.COMMAND_END_OF_TRACK_SLEEP"
        const val COMMAND_TOGGLE_LIKE = "com.neoplayer.app.playback.COMMAND_TOGGLE_LIKE"
        const val COMMAND_CYCLE_REPEAT = "com.neoplayer.app.playback.COMMAND_CYCLE_REPEAT"

        const val ACTION_WIDGET_TOGGLE_LIKE = "com.neoplayer.app.playback.ACTION_WIDGET_TOGGLE_LIKE"
        const val ACTION_WIDGET_CYCLE_REPEAT = "com.neoplayer.app.playback.ACTION_WIDGET_CYCLE_REPEAT"
        const val ACTION_WIDGET_TOGGLE_SHUFFLE = "com.neoplayer.app.playback.ACTION_WIDGET_TOGGLE_SHUFFLE"
        const val ACTION_WIDGET_PREV = "com.neoplayer.app.playback.ACTION_WIDGET_PREV"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.neoplayer.app.playback.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.neoplayer.app.playback.ACTION_WIDGET_NEXT"

        fun toExoRepeatMode(mode: Int): Int = when (mode) {
            1 -> Player.REPEAT_MODE_ALL
            2 -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }

        fun fromExoRepeatMode(mode: Int): Int = when (mode) {
            Player.REPEAT_MODE_ALL -> 1
            Player.REPEAT_MODE_ONE -> 2
            else -> 0
        }
    }
}

internal const val RADIO_SESSION_EXTRA = "neo.radio.session"
internal val MediaItem.radioSessionId: String? get() = mediaMetadata.extras?.getString(RADIO_SESSION_EXTRA)

fun TrackEntity.toMediaItem(radioSessionId: String? = null): MediaItem {
    val streamUri = Uri.parse(contentUri)
    val resolvedArtUri = artworkUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        ?: Uri.parse("neoart://track/$id")

    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setArtworkUri(resolvedArtUri)
        .setExtras(radioSessionId?.let { Bundle().apply { putString(RADIO_SESSION_EXTRA,it) } })
        .build()

    val requestMetadata = MediaItem.RequestMetadata.Builder()
        .setMediaUri(streamUri)
        .build()

    val builder = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(streamUri)
        .setRequestMetadata(requestMetadata)
        .setMediaMetadata(metadata)

    if (mimeType.isNotBlank() && (contentUri.startsWith("http://") || contentUri.startsWith("https://"))) {
        // Only set explicit MIME type for unambiguous progressive containers; let ExoPlayer sniff others
        when {
            mimeType.startsWith("audio/mp4") -> builder.setMimeType("audio/mp4")
            mimeType.startsWith("audio/webm") -> builder.setMimeType("audio/webm")
            mimeType.startsWith("audio/mpeg") -> builder.setMimeType("audio/mpeg")
        }
    }

    return builder.build()
}

fun MediaItem.toTransientTrackEntity(trackId: Long): TrackEntity {
    val meta = mediaMetadata
    return TrackEntity(
        id = trackId,
        title = meta.title?.toString()?.ifBlank { "Online Stream" } ?: "Online Stream",
        artist = meta.artist?.toString()?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
        album = meta.albumTitle?.toString()?.ifBlank { "Online" } ?: "Online",
        contentUri = localConfiguration?.uri?.toString()
            ?: requestMetadata.mediaUri?.toString()
            ?: "",
        artworkUri = meta.artworkUri?.toString()?.takeIf { !it.startsWith("neoart://") }
    )
}
