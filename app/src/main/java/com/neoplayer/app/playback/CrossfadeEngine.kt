package com.neoplayer.app.playback

import kotlin.math.abs

/** Small, deterministic transport boundary: no Android clock, decoder or coroutine in the policy. */
internal interface CrossfadeDeck {
    val positionMs: Long
    val durationMs: Long
    val ready: Boolean
    val playing: Boolean
    val failed: Boolean
    var volume: Float
    fun play()
    fun seek(positionMs: Long)
    fun release()
}

/**
 * The primary remains the MediaSession player (and the sole audio-focus owner). A muted incoming
 * deck prepares ahead of time, then overlaps the tail. At the normal AUTO transition the primary
 * catches up to the incoming position before the preview is released. Never restarts the queue.
 * Linear complementary gains avoid boosting correlated material above the user's player volume.
 */
internal class CrossfadeEngine(
    private val primary: CrossfadeDeck,
    private val prepareIncoming: (Int) -> CrossfadeDeck
) {
    private var incoming: CrossfadeDeck? = null
    private var targetIndex = -1
    private var sourceIndex = -1
    private var queueIdentity: Any? = null
    private var baseVolume = 1f
    private var fadeMs = 0L
    private var started = false
    private var waitingForStart = false
    private var startRequestedMs = 0L
    private var handingOver = false
    private var handoffStartedMs = 0L
    private var lastSeekMs = 0L
    private var attemptedIdentity: Pair<Any, Int>? = null
    private var seekInProgress = false
    private var pendingHandoffSeek: Long? = null

    fun tick(
        nowMs: Long,
        seconds: Int,
        suppressed: Boolean,
        currentIndex: Int,
        nextIndex: Int,
        repeatOne: Boolean,
        identity: Any,
        localPair: Boolean
    ) {
        val attempt = identity to currentIndex
        if (attemptedIdentity != attempt && incoming == null) attemptedIdentity = null
        if (seconds <= 0 || suppressed || repeatOne || primary.failed ||
            (!primary.playing && !handingOver) ||
            (incoming != null && (identity != queueIdentity ||
                currentIndex != (if (handingOver) targetIndex else sourceIndex)))
        ) {
            cancel()
            return
        }
        var deck = incoming
        if (deck == null) {
            val remaining = primary.durationMs - primary.positionMs
            val window = minOf(seconds.coerceIn(0, 12) * 1000L, primary.durationMs / 2)
            if (!localPair || nextIndex < 0 || nextIndex == currentIndex ||
                window <= 0 || remaining <= 100 || remaining > window + PREPARE_AHEAD_MS ||
                attemptedIdentity == attempt
            ) return
            attemptedIdentity = attempt
            baseVolume = primary.volume
            sourceIndex = currentIndex
            targetIndex = nextIndex
            queueIdentity = identity
            fadeMs = window
            deck = runCatching { prepareIncoming(nextIndex) }.getOrNull() ?: return
            incoming = deck
            deck.volume = 0f
        }
        if (deck.failed || (!handingOver && nextIndex != targetIndex)) { cancel(); return }
        if (waitingForStart) {
            if (deck.playing) waitingForStart = false
            else if (nowMs - startRequestedMs > 1000L || primary.durationMs - primary.positionMs <= 100L) {
                cancel(); return
            } else return
        }
        if (handingOver) {
            // The preview stays audible through the primary's decoder seek/buffer operation.
            // Bound retries: a decoder that cannot catch up must not leave an orphan playing.
            if (nowMs - handoffStartedMs > 2000) { cancel(); return }
            if (primary.ready && primary.playing) {
                if (abs(primary.positionMs - deck.positionMs) <= 150) {
                    cancel()
                } else if (nowMs - lastSeekMs >= 250) {
                    seekPrimary(deck.positionMs)
                    lastSeekMs = nowMs
                }
            }
            return
        }
        val remaining = primary.durationMs - primary.positionMs
        if (started && (!deck.ready || !deck.playing)) { cancel(); return }
        if (!deck.ready || primary.durationMs <= 0 || remaining <= 0) return
        val effectiveFade = minOf(fadeMs, deck.durationMs.takeIf { it > 0 }?.div(2) ?: fadeMs)
        if (!started) {
            if (remaining > effectiveFade) return
            // A late prepare shortens the overlap rather than rewinding either song.
            fadeMs = minOf(effectiveFade, remaining)
            started = true
            startRequestedMs = nowMs
            deck.play()
            // ExoPlayer.play() expresses intent; isPlaying may update on a later event loop.
            // Keep primary untouched until the incoming decoder actually starts.
            if (!deck.playing) { waitingForStart = true; return }
        }
        if (!deck.playing) { cancel(); return }
        val fraction = (deck.positionMs.toFloat() / fadeMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        // Complementary smoothstep gains have zero slope at either end: fewer abrupt gain
        // changes while retaining headroom even for highly correlated/duplicate recordings.
        val gain = fraction * fraction * (3f - 2f * fraction)
        primary.volume = baseVolume * (1f - gain)
        deck.volume = baseVolume * gain
    }

    /** Called synchronously by the primary's AUTO transition listener, not for manual skips. */
    fun onAutomaticTransition(index: Int, nowMs: Long) {
        val deck = incoming
        if (deck == null || !started || !deck.playing || index != targetIndex) {
            cancel()
            return
        }
        handingOver = true
        handoffStartedMs = nowMs
        lastSeekMs = nowMs
        primary.volume = 0f
        deck.volume = baseVolume
        seekPrimary(deck.positionMs)
    }

    fun onDiscontinuity(index: Int = -1, positionMs: Long = -1) {
        // Media3 queues listener events during another listener callback. An internal handoff
        // seek can therefore be reported AFTER seek() returns, not just reentrantly inside it.
        if (handingOver && index == targetIndex && positionMs == pendingHandoffSeek) {
            pendingHandoffSeek = null
            return
        }
        if (!seekInProgress) cancel()
    }

    private fun seekPrimary(positionMs: Long) {
        pendingHandoffSeek = positionMs
        seekInProgress = true
        try { primary.seek(positionMs) } finally { seekInProgress = false }
    }

    fun cancel() {
        val deck = incoming ?: return
        incoming = null
        started = false
        waitingForStart = false
        handingOver = false
        pendingHandoffSeek = null
        try { deck.release() } finally { primary.volume = baseVolume }
    }

    private companion object {
        const val PREPARE_AHEAD_MS = 2000L
    }
}
