package com.neoplayer.app.playback

import androidx.media3.common.Player

/** The preview is privately owned; the primary adapter must never be released by the engine. */
internal class Media3CrossfadeDeck(
    private val player: Player,
    private val onRelease: () -> Unit = {}
) : CrossfadeDeck {
    override val positionMs get() = player.currentPosition
    override val durationMs get() = player.duration
    override val ready get() = player.playbackState == Player.STATE_READY
    override val playing get() = player.isPlaying
    override val failed get() = player.playerError != null
    override var volume: Float
        get() = player.volume
        set(value) { player.volume = value }
    override fun play() = player.play()
    override fun seek(positionMs: Long) = player.seekTo(positionMs)
    override fun release() = onRelease()
}
