package com.example.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.NeoPlayerApplication
import com.example.R
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.TrackEntity
import com.example.widget.NeoPlayerWidgetProvider
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private val audioEffectsManager = AudioEffectsManager()

    private var positionPersistJob: Job? = null
    private var currentTrackEntity: TrackEntity? = null
    private var lastLoggedTrackId: Long = -1L

    private val app: NeoPlayerApplication
        get() = application as NeoPlayerApplication

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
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

        player.addListener(playerListener)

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

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPending)
            .setCallback(sessionCallback)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setNotificationId(NOTIFICATION_ID)
                .build().apply {
                    setSmallIcon(R.drawable.ic_notification_note)
                }
        )

        observePreferencesAndRestore()
    }

    private fun observePreferencesAndRestore() {
        serviceScope.launch {
            val prefs = app.preferencesRepository.getSnapshot()
            player.shuffleModeEnabled = prefs.shuffleEnabled
            player.repeatMode = toExoRepeatMode(prefs.repeatMode)
            player.setPlaybackSpeed(prefs.playbackSpeed)
            audioEffectsManager.updateSettings(
                eqEnabled = prefs.equalizerEnabled,
                bandsMb = prefs.bandLevels,
                normalizeVolume = prefs.volumeNormalization,
                loudnessGainMb = prefs.loudnessGainMb
            )

            if (prefs.resumeOnLaunch) {
                restoreSavedQueuePaused(prefs.lastQueueIndex, prefs.lastPositionMs)
            }
            refreshCustomButtons()
        }

        serviceScope.launch {
            app.preferencesRepository.preferencesFlow.collect { prefs ->
                audioEffectsManager.updateSettings(
                    eqEnabled = prefs.equalizerEnabled,
                    bandsMb = prefs.bandLevels,
                    normalizeVolume = prefs.volumeNormalization,
                    loudnessGainMb = prefs.loudnessGainMb
                )
            }
        }
    }

    private suspend fun restoreSavedQueuePaused(savedIndex: Int, savedPositionMs: Long) {
        val tracks = withContext(Dispatchers.IO) {
            app.database.queueDao().getQueueTracksOnce()
        }
        if (tracks.isEmpty()) return
        val items = tracks.map { it.toMediaItem() }
        val safeIndex = savedIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, safeIndex, savedPositionMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = false
        currentTrackEntity = tracks.getOrNull(safeIndex)
        pushWidgetState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val isWidgetAction = action?.startsWith("com.example.playback.ACTION_WIDGET_") == true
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
                    player.pause()
                } else {
                    if (player.mediaItemCount == 0) {
                        serviceScope.launch {
                            val tracks = withContext(Dispatchers.IO) { app.database.trackDao().getAllTracksOnce() }
                            if (tracks.isNotEmpty()) {
                                withContext(Dispatchers.IO) { app.database.queueDao().replaceQueue(tracks.map { it.id }) }
                                player.setMediaItems(tracks.map { it.toMediaItem() })
                                player.prepare()
                                player.play()
                            } else {
                                stopTemporaryForegroundIfIdle()
                            }
                        }
                    } else {
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                    }
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player.hasNextMediaItem()) player.seekToNextMediaItem()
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
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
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
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startCheckpointLoop()
            } else {
                stopCheckpointLoop()
                persistCheckpointNow()
            }
            pushWidgetState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val trackId = mediaItem?.mediaId?.toLongOrNull()
            serviceScope.launch {
                currentTrackEntity = if (trackId != null) {
                    withContext(Dispatchers.IO) { app.database.trackDao().getTrackById(trackId) }
                } else null
                currentTrackEntity?.let { track ->
                    if (track.id != lastLoggedTrackId) {
                        lastLoggedTrackId = track.id
                        withContext(Dispatchers.IO) {
                            app.database.trackDao().recordPlay(track.id)
                            app.database.listeningHistoryDao().insertEvent(
                                ListeningHistoryEntity(
                                    trackId = track.id,
                                    trackTitle = track.title,
                                    artistName = track.artist,
                                    albumName = track.album,
                                    genre = track.genre,
                                    artworkUri = track.artworkUri,
                                    durationListenedMs = track.durationMs
                                )
                            )
                        }
                    }
                }
                refreshCustomButtons()
                pushWidgetState()
                persistCheckpointNow()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            serviceScope.launch {
                app.preferencesRepository.setRepeatMode(fromExoRepeatMode(repeatMode))
                refreshCustomButtons()
                pushWidgetState()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            serviceScope.launch {
                app.preferencesRepository.setShuffleEnabled(shuffleModeEnabled)
                pushWidgetState()
            }
        }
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

    private fun startCheckpointLoop() {
        positionPersistJob?.cancel()
        positionPersistJob = serviceScope.launch {
            while (isActive) {
                delay(5000L)
                persistCheckpointNow()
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
        persistCheckpointNow()
        audioEffectsManager.release()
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
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "neo_player_playback"
        const val NOTIFICATION_ID = 4001

        const val COMMAND_TOGGLE_LIKE = "com.example.playback.COMMAND_TOGGLE_LIKE"
        const val COMMAND_CYCLE_REPEAT = "com.example.playback.COMMAND_CYCLE_REPEAT"

        const val ACTION_WIDGET_TOGGLE_LIKE = "com.example.playback.ACTION_WIDGET_TOGGLE_LIKE"
        const val ACTION_WIDGET_CYCLE_REPEAT = "com.example.playback.ACTION_WIDGET_CYCLE_REPEAT"
        const val ACTION_WIDGET_TOGGLE_SHUFFLE = "com.example.playback.ACTION_WIDGET_TOGGLE_SHUFFLE"
        const val ACTION_WIDGET_PREV = "com.example.playback.ACTION_WIDGET_PREV"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.playback.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.example.playback.ACTION_WIDGET_NEXT"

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

fun TrackEntity.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setArtworkUri(artworkUri?.let { Uri.parse(it) })
        .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(Uri.parse(contentUri))
        .setMediaMetadata(metadata)
        .build()
}
