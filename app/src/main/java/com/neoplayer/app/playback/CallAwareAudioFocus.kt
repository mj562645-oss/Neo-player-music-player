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
 * actual telephony/audio-mode signals, not a guess that every transient focus loss is a call.
 * System-enforced fading/muting (Android 12+) cannot be overridden by this listener.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class CallAwareAudioFocus(
    private val context: Context,
    private val player: Player,
    scope: CoroutineScope,
    private val onCallPause: () -> Unit = {},
    private val callSignal: (() -> Boolean)? = null,
    monitor: Boolean = true
) : AutoCloseable {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val policy = CallPlaybackPolicy()
    private var focusHeld = false
    private var closed = false
    private val listener = AudioManager.OnAudioFocusChangeListener(::onFocusChanged)
    internal val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        // Opt out of framework automatic ducking: receive MAY_DUCK and deliberately ignore it.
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
        val callMode = audio.mode in setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION)
        val cellular = if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED) runCatching {
            @Suppress("DEPRECATION")
            val state = context.getSystemService(TelephonyManager::class.java)?.callState
            state == TelephonyManager.CALL_STATE_RINGING || state == TelephonyManager.CALL_STATE_OFFHOOK
        }.getOrDefault(false) else false
        return callMode || cellular
    }

    internal fun onFocusChanged(change: Int) {
        if (closed) return
        focusHeld = change == AudioManager.AUDIOFOCUS_GAIN
        // LOSS, TRANSIENT and MAY_DUCK alone do not pause, duck, or schedule a later autoplay.
        refreshCallState()
    }

    internal fun refreshCallState() {
        if (closed) return
        when (policy.callChanged(readCallSignal())) {
            CallPlaybackPolicy.Transition.PAUSE -> {
                focusHeld = false
                onCallPause()
                player.pause()
            }
            CallPlaybackPolicy.Transition.RESUME -> if (player.mediaItemCount > 0 && player.playerError == null) {
                if (requestFocus()) player.play() else policy.pauseRequested()
            }
            CallPlaybackPolicy.Transition.NONE -> Unit
        }
        // Defend against a controller trying to start during an ongoing call.
        if (policy.callActive && player.playWhenReady) { onCallPause(); player.pause() }
    }

    fun play() {
        if (closed) return
        refreshCallState()
        if (policy.playRequested()) {
            if (requestFocus()) player.play() else policy.pauseRequested()
        }
    }

    fun pause() {
        if (closed) return
        cancelResume()
        player.pause()
    }

    private fun requestFocus(): Boolean {
        if (!focusHeld) focusHeld = audio.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return focusHeld
    }

    private fun cancelResume() {
        policy.pauseRequested()
        focusHeld = false
        audio.abandonAudioFocusRequest(focusRequest)
    }

    override fun close() {
        if (closed) return
        closed = true
        cancelResume()
        monitoring?.cancel()
        player.removeListener(lifecycle)
        if (noisyRegistered) context.unregisterReceiver(noisy)
        if (Build.VERSION.SDK_INT >= 31) modeListener?.let { audio.removeOnModeChangedListener(it) }
    }
}
