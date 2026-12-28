package com.neoplayer.app.playback

/** Read-only snapshot from the existing Media3 controller; never owns another player. */
data class LyricPlaybackSample(val positionMs: Long, val isPlaying: Boolean)
