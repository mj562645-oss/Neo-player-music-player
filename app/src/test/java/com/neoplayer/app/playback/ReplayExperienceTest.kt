package com.neoplayer.app.playback

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.neoplayer.app.ui.screens.replayAngle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36], application=Application::class)
class ReplayExperienceTest {
    @Test fun `panorama wraps continuously at the seam`() {
        assertEquals(-179f,replayAngle(181f),0f)
        assertEquals(179f,replayAngle(-181f),0f)
        assertEquals(0f,replayAngle(720f),0f)
    }
    @Test fun `amplitude processor passes audio through unchanged and silence stays zero`() {
        val processor=ReplayAmplitudeProcessor()
        processor.configure(AudioFormat(48000,2,C.ENCODING_PCM_16BIT)); processor.flush()
        val buffer=ByteBuffer.allocateDirect(64).order(ByteOrder.LITTLE_ENDIAN)
        repeat(32) { buffer.putShort(0) }; buffer.flip()
        processor.queueInput(buffer)
        val output=processor.output
        assertEquals(64,output.remaining()); while(output.hasRemaining()) assertEquals(0,output.get().toInt())
        assertEquals(0f,processor.level(),0f)
    }
    @Test fun `right only stereo signal still produces a measured envelope`() {
        val processor=ReplayAmplitudeProcessor()
        processor.configure(AudioFormat(48000,2,C.ENCODING_PCM_16BIT)); processor.flush()
        val buffer=ByteBuffer.allocateDirect(64).order(ByteOrder.LITTLE_ENDIAN)
        repeat(16) { buffer.putShort(0); buffer.putShort(10000) }; buffer.flip()
        processor.queueInput(buffer)
        assertTrue(processor.level()>0f)
    }
    @Test fun `measured amplitude reacts to PCM and resets without fabricating pulses`() {
        val processor=ReplayAmplitudeProcessor()
        processor.configure(AudioFormat(48000,2,C.ENCODING_PCM_16BIT)); processor.flush()
        val buffer=ByteBuffer.allocateDirect(64).order(ByteOrder.LITTLE_ENDIAN)
        repeat(32) { buffer.putShort(10000) }; buffer.flip()
        processor.queueInput(buffer)
        assertTrue(processor.level()>0f)
        processor.flush(); assertEquals(0f,processor.level(),0f)
    }
    @Test fun `measured session captures explicit playlist origin and splits same song occurrences`() {
        val tracker=ListeningTracker()
        tracker.sample(1,100000,0,true,0,1000,0,playlistId=7,originKey="one")
        val row=tracker.sample(1,100000,1000,true,1000,2000,0,playlistId=7,originKey="one").last()
        assertEquals(7L,row.playlistId)
        val next=tracker.sample(1,100000,0,true,1001,2001,0,playlistId=9,originKey="two")
        assertTrue(next.first().finished); assertEquals(9L,next.last().playlistId)
        assertNotEquals(next.first().token,next.last().token)
    }
}
