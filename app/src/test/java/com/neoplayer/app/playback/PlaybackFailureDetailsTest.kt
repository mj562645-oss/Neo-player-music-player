package com.neoplayer.app.playback

import android.app.Application
import android.os.Bundle
import android.os.Parcel
import androidx.media3.common.PlaybackException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PlaybackFailureDetailsTest {
    private fun error(cause: Throwable? = null, code: Int = PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK) =
        PlaybackException("Unexpected runtime error", cause, code)

    private fun assertion(): Throwable = IllegalArgumentException().apply {
        stackTrace = arrayOf(
            StackTraceElement("androidx.media3.common.util.Assertions", "checkArgument", "Assertions.java", 40),
            StackTraceElement("androidx.media3.exoplayer.audio.DefaultAudioSink", "handleBuffer", "DefaultAudioSink.java", 968)
        )
    }

    @Test fun `message less runtime assertion retains exception type and actual failing method`() {
        val detail = playbackFailureDetail(error(assertion()))
        assertTrue(detail.contains("IllegalArgumentException"))
        assertTrue(detail.contains("DefaultAudioSink.handleBuffer:968"))
        assertTrue(detail.contains("API 36"))
        assertFalse(detail.contains("Assertions.checkArgument"))
    }

    @Test fun `service detail survives parcel round trip when controller has no original cause`() {
        val extras = playbackFailureExtras(Bundle.EMPTY, error(assertion()), "7")
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(extras)
            parcel.setDataPosition(0)
            val received = parcel.readBundle(javaClass.classLoader)!!
            val message = playbackFailureMessage(error(), received, "7")
            assertTrue(message.contains("ERROR_CODE_FAILED_RUNTIME_CHECK"))
            assertTrue(message.contains("IllegalArgumentException"))
            assertTrue(message.contains("DefaultAudioSink.handleBuffer:968"))
        } finally { parcel.recycle() }
    }

    @Test fun `stale failure from another song or error code is never presented`() {
        val extras = playbackFailureExtras(Bundle.EMPTY, error(assertion()), "7")
        assertFalse(playbackFailureMessage(error(), extras, "8").contains("DefaultAudioSink"))
        assertFalse(playbackFailureMessage(error(code = PlaybackException.ERROR_CODE_IO_UNSPECIFIED), extras, "7")
            .contains("DefaultAudioSink"))
    }

    @Test fun `error reset clears only owned extras and never mutates original bundle`() {
        val original = Bundle().apply { putString("unrelated", "retained") }
        val failed = playbackFailureExtras(original, error(assertion()), "7")
        assertEquals(1, original.size())
        val cleared = playbackFailureExtras(failed, null, null)
        assertEquals(setOf("unrelated"), cleared.keySet())
        assertEquals("retained", cleared.getString("unrelated"))
        assertTrue(playbackFailureMessage(error(), failed, "7").contains("DefaultAudioSink"))
        assertFalse(playbackFailureMessage(error(), cleared, "7").contains("DefaultAudioSink"))
    }

    @Test fun `nested cause is used and media URIs and paths are redacted`() {
        val root = IllegalStateException("Cannot open content://media/external/audio/7 or https://example.invalid/song?token=private at /storage/emulated/0/Music/song.mp3")
        val detail = playbackFailureDetail(error(RuntimeException("wrapper", root)))
        assertTrue(detail.contains("IllegalStateException"))
        assertFalse(detail.contains("wrapper"))
        assertFalse(detail.contains("content://")); assertFalse(detail.contains("https://"))
        assertFalse(detail.contains("private")); assertFalse(detail.contains("song.mp3"))
    }

    @Test fun `diagnostic is bounded and does not loop on cyclic causes`() {
        val first = IllegalStateException("x".repeat(5000))
        val second = IllegalArgumentException(first)
        first.initCause(second)
        assertTrue(playbackFailureDetail(error(first)).length <= 700)
    }

    @Test fun `local cause fallback works without service extras and missing cause keeps code`() {
        assertTrue(playbackFailureMessage(error(assertion()), Bundle.EMPTY, null).contains("DefaultAudioSink.handleBuffer"))
        assertEquals("Playback failed: ERROR_CODE_FAILED_RUNTIME_CHECK", playbackFailureMessage(error(), Bundle.EMPTY, null))
    }
}
