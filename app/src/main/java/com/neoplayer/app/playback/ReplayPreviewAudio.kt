package com.neoplayer.app.playback

/** Compatibility name for callers outside the reel; the stateful controller owns the decks. */
internal typealias ReplayPreviewAudio = CrossfadeStoryAudioController

/** Legacy tail-envelope policy retained for callers; not applied across equal-track story slides. */
internal fun replayFadeGain(remainingMs: Long): Float = (remainingMs / 500f).coerceIn(0f, 1f)
