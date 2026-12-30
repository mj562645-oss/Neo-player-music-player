package com.neoplayer.app.playback

import android.content.Context
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Single ephemeral preview deck with the same call/focus policy as library playback. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class ReplayStoryPreview(context: Context, private val scope: CoroutineScope,
    private val changed: (Boolean) -> Unit) : AutoCloseable {
    private val player=ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),false)
    }
    private var interrupted=false
    private val focus=CallAwareAudioFocus(context,player,scope,onCallPause={interrupted=true})
    private var deadline: Job?=null
    private var closed=false
    val canRestore: Boolean get()=!interrupted && focus.allowsCrossfade
    private val listener=object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) { if(playbackState==Player.STATE_ENDED) stop() }
        override fun onPlayerError(error: PlaybackException) { stop() }
    }
    init { player.addListener(listener) }
    fun play(uri: String,durationMs: Long) {
        if(closed) return
        stop()
        val parsed=android.net.Uri.parse(uri)
        if(parsed.scheme !in setOf("content","file","https")) return
        val length=if(durationMs>0) minOf(durationMs,15000L) else 15000L
        player.setMediaItem(MediaItem.Builder().setUri(parsed).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(0).setEndPositionMs(length).build()).build())
        player.prepare(); changed(true); focus.play()
        deadline=scope.launch { delay(15000); stop() }
    }
    fun stop() {
        deadline?.cancel(); deadline=null
        focus.pause(); player.stop(); changed(false)
    }
    override fun close() {
        if(closed) return
        stop(); closed=true; focus.close();player.removeListener(listener);player.release()
    }
}
