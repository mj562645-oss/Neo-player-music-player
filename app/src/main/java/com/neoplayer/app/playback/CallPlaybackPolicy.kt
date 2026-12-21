package com.neoplayer.app.playback

/** Focus loss alone is not evidence of a call. Preserve user intent, never volume/duck state. */
internal class CallPlaybackPolicy {
    enum class Transition { NONE, PAUSE, RESUME }
    var callActive = false
        private set
    var wantsPlayback = false
        private set

    fun playRequested(): Boolean {
        wantsPlayback = true
        return !callActive
    }

    fun pauseRequested() { wantsPlayback = false }

    fun callChanged(active: Boolean): Transition {
        if (callActive == active) return Transition.NONE
        callActive = active
        return when {
            !wantsPlayback -> Transition.NONE
            active -> Transition.PAUSE
            else -> Transition.RESUME
        }
    }
}
