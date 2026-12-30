package com.neoplayer.app.playback

import org.junit.Assert.*
import org.junit.Test

class CallPlaybackPolicyTest {
    @Test fun `call pauses desired playback and ends with exactly one resume`() {
        val p = CallPlaybackPolicy()
        assertTrue(p.playRequested())
        assertEquals(CallPlaybackPolicy.Transition.PAUSE, p.callChanged(true))
        assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(true))
        assertEquals(CallPlaybackPolicy.Transition.RESUME, p.callChanged(false))
        assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(false))
    }
    @Test fun `already paused playback never auto starts after a call`() {
        val p = CallPlaybackPolicy()
        assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(true))
        assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(false))
    }
    @Test fun `explicit pause during call cancels pending resume`() {
        val p = CallPlaybackPolicy()
        p.playRequested(); p.callChanged(true); p.pauseRequested()
        assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(false))
    }
    @Test fun `play during a call is deferred until the call ends`() {
        val p = CallPlaybackPolicy()
        p.callChanged(true)
        assertFalse(p.playRequested())
        assertEquals(CallPlaybackPolicy.Transition.RESUME, p.callChanged(false))
    }
    @Test fun `unrelated focus notifications cannot manufacture resume intent`() {
        val p = CallPlaybackPolicy()
        repeat(10) { assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(false)) }
        assertFalse(p.wantsPlayback)
        p.playRequested()
        repeat(10) { assertEquals(CallPlaybackPolicy.Transition.NONE, p.callChanged(false)) }
        assertTrue(p.wantsPlayback)
    }
}
