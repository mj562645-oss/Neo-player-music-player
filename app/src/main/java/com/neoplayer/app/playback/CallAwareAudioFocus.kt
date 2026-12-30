package com.neoplayer.app.playback

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The only focus owner, including during crossfade. Media3's automatic focus/ducking is disabled.
 * Android does NOT expose the gaining app's AudioAttributes to an ordinary focus listener. Use
 * actual telephony/audio-mode signals for calls, plus audio focus for other apps. Both must clear
 * before automatically resuming; an explicit pause/stop always cancels resume intent.
 * System-enforced fading/muting (Android 12+) cannot be overridden by this listener.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class CallAwareAudioFocus(
    private val context: Context,
    private val player: Player,
    scope: CoroutineScope,
    private val onCallPause: () -> Unit = {},
    private val callSignal: (() -> Boolean)? = null,
    monitor: Boolean = true,
    private val recordingSignal: (() -> Boolean)? = null
) : AutoCloseable {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val policy = CallPlaybackPolicy()
    private var focusHeld = false
    private var focusBlocked = false
    private var recordingActive = false
    private var recordingRegistered = false
    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>?) {
            refreshCallState()
        }
    }
    private var closed = false
    private var unduckedVolume: Float? = null
    val allowsCrossfade: Boolean get() = unduckedVolume == null && !policy.callActive && !recordingActive && !focusBlocked
    private val listener = AudioManager.OnAudioFocusChangeListener(::onFocusChanged)
    internal val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        // Receive MAY_DUCK explicitly so voice notes can mix at a controlled level.
        .setWillPauseWhenDucked(true)
        .setAcceptsDelayedFocusGain(false)
        .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
        .build()
    private var monitoring: Job? = null
    private var modeListener: AudioManager.OnModeChangedListener? = null
    private var noisyRegistered = false
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }
    private val lifecycle = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) cancelResume()
        }
        override fun onPlayerError(error: PlaybackException) { cancelResume() }
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (player.mediaItemCount == 0) cancelResume()
        }
    }

    /** Every MediaSession controller (UI, headset, sleep timer, notification) uses this boundary.
     * A pause while already call-paused must still cancel automatic resumption. */
    val sessionPlayer: Player = object : ForwardingPlayer(player) {
        override fun play() = this@CallAwareAudioFocus.play()
        override fun pause() = this@CallAwareAudioFocus.pause()
        override fun seekToNextMediaItem() = nextAndPlay()
        override fun seekToNext() = nextAndPlay()
        override fun seekToPreviousMediaItem() = previousAndPlay(false)
        override fun seekToPrevious() = previousAndPlay(true)
        override fun setPlayWhenReady(playWhenReady: Boolean) {
            if (playWhenReady) play() else pause()
        }
        override fun setAudioAttributes(audioAttributes: androidx.media3.common.AudioAttributes, handleAudioFocus: Boolean) {
            // Keep the service's focus owner even if a connected controller asks Media3 to manage it.
            player.setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        }
        override fun stop() { cancelResume(); player.stop() }
        override fun clearMediaItems() { cancelResume(); player.clearMediaItems() }
    }

    init {
        player.addListener(lifecycle)
        if (monitor) {
            // Observe exposed capture activity only; never request microphone access or capture audio.
            recordingRegistered = runCatching {
                audio.registerAudioRecordingCallback(recordingCallback, Handler(Looper.getMainLooper()))
                true
            }.getOrDefault(false)
            ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            noisyRegistered = true
            if (Build.VERSION.SDK_INT >= 31) {
                modeListener = AudioManager.OnModeChangedListener { refreshCallState() }.also {
                    audio.addOnModeChangedListener(ContextCompat.getMainExecutor(context), it)
                }
            }
            // Also covers API 26–30, telephony permission being granted/revoked, and OEMs that
            // omit a mode callback. No phone numbers, call log, microphone or audio capture.
            monitoring = scope.launch {
                while (isActive) { refreshCallState(); delay(500L) }
            }
        }
    }

    internal fun readCallSignal(): Boolean {
        callSignal?.let { return it() }
        val callMode = runCatching { audio.mode in setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION) }.getOrDefault(false)
        val cellular = if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED) runCatching {
            @Suppress("DEPRECATION")
            val state = context.getSystemService(TelephonyManager::class.java)?.callState
            state == TelephonyManager.CALL_STATE_RINGING || state == TelephonyManager.CALL_STATE_OFFHOOK
        }.getOrDefault(false) else false
        return callMode || cellular
    }

    internal fun readRecordingSignal(): Boolean = recordingSignal?.invoke()
        ?: runCatching { audio.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false)

    internal fun onFocusChanged(change: Int) {
        if (closed) return
        guarded {
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    restoreVolume()
                    focusHeld = true
                    focusBlocked = false
                    refreshCallState()
                    resumeIfWanted()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    refreshCallState()
                    if (!policy.callActive && !recordingActive && !focusBlocked && policy.wantsPlayback && player.playWhenReady) {
                        // Cancel an overlapping deck BEFORE snapshotting/restoring the primary gain.
                        if (unduckedVolume == null) {
                            onCallPause()
                            unduckedVolume = player.volume
                            player.volume = player.volume * 0.2f
                        }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    restoreVolume()
                    focusHeld = false
                    focusBlocked = true
                    refreshCallState()
                    pauseForInterruption()
                }
            }
        }
    }

    internal fun refreshCallState() {
        if (closed) return
        guarded {
            val wasRecording = recordingActive
            recordingActive = readRecordingSignal()
            val transition = policy.callChanged(readCallSignal())
            if (transition == CallPlaybackPolicy.Transition.PAUSE) focusHeld = false
            if (policy.callActive || recordingActive || focusBlocked) pauseForInterruption()
            else if (transition == CallPlaybackPolicy.Transition.RESUME || wasRecording) resumeIfWanted()
        }
    }

    private fun pauseForInterruption() {
        // Do not use sessionPlayer.pause(): automatic interruption must preserve user intent.
        if (player.playWhenReady) {
            guarded { onCallPause() }
            restoreVolume()
            guarded { player.pause() }
        }
    }

    private fun resumeIfWanted() {
        if (!policy.wantsPlayback || policy.callActive || recordingActive || focusBlocked || player.playWhenReady) return
        if (player.mediaItemCount > 0 && player.playerError == null) {
            if (requestFocus()) guarded { player.play() } else policy.pauseRequested()
        }
    }

    /** Used by app, notification and headset Next commands through the same session boundary. */
    private fun nextAndPlay() {
        if (closed || !player.hasNextMediaItem()) return
        if (guarded {
            player.seekToNextMediaItem()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        }) play()
    }

    private fun previousAndPlay(restartThreshold: Boolean) {
        if (closed || player.mediaItemCount == 0) return
        if (guarded {
            if (restartThreshold) player.seekToPrevious()
            else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
            else player.seekTo(0L)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        }) play()
    }

    private fun restoreVolume() {
        unduckedVolume?.let { volume ->
            unduckedVolume = null
            guarded { player.volume = volume }
        }
    }

    fun play() {
        if (closed) return
        refreshCallState()
        if (player.mediaItemCount == 0) { policy.pauseRequested(); return }
        if (policy.playRequested() && !recordingActive) {
            if (requestFocus()) guarded { player.play() } else policy.pauseRequested()
        }
    }

    fun pause() {
        if (closed) return
        cancelResume()
        guarded { player.pause() }
    }

    private fun requestFocus(): Boolean {
        if (!focusHeld) {
            focusHeld = try { audio.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
            catch (error: RuntimeException) { Log.w("NeoAudioFocus", "Audio focus request failed", error); false }
        }
        if (focusHeld) focusBlocked = false
        return focusHeld
    }

    private inline fun guarded(action: () -> Unit): Boolean = try {
        action(); true
    } catch (error: RuntimeException) {
        policy.pauseRequested()
        Log.w("NeoAudioFocus", "Playback interruption command failed safely", error)
        false
    }

    private fun cancelResume() {
        policy.pauseRequested()
        restoreVolume()
        focusHeld = false
        focusBlocked = false
        try { audio.abandonAudioFocusRequest(focusRequest) }
        catch (error: RuntimeException) { Log.w("NeoAudioFocus", "Audio focus release failed", error) }
    }

    override fun close() {
        if (closed) return
        closed = true
        cancelResume()
        monitoring?.cancel()
        player.removeListener(lifecycle)
        if (recordingRegistered) runCatching { audio.unregisterAudioRecordingCallback(recordingCallback) }
        if (noisyRegistered) context.unregisterReceiver(noisy)
        if (Build.VERSION.SDK_INT >= 31) modeListener?.let { audio.removeOnModeChangedListener(it) }
    }
}
