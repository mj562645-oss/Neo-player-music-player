package com.neoplayer.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NormalizationAudioProcessorTest {
    private fun newProcessor(enabled: Boolean, channels: Int = 2) = NormalizationAudioProcessor().apply {
        configure(AudioFormat(48000, channels, C.ENCODING_PCM_16BIT))
        flush()
        setEnabled(enabled)
    }

    private fun input(samples: ShortArray): ByteBuffer = ByteBuffer.allocateDirect(samples.size * 2)
        .order(ByteOrder.LITTLE_ENDIAN).apply {
            samples.forEach { putShort(it) }
            flip()
        }

    private fun process(processor: NormalizationAudioProcessor, samples: ShortArray): ShortArray {
        val buffer = input(samples)
        processor.queueInput(buffer)
        assertFalse(buffer.hasRemaining())
        val output = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(samples.size * 2, output.remaining())
        return ShortArray(samples.size) { output.short }
    }

    private fun tone(frames: Int, amplitude: Double = 0.6): ShortArray = ShortArray(frames * 2) {
        (32767 * amplitude * sin(2 * PI * 1000 * (it / 2) / 48000)).roundToInt().toShort()
    }

    @Test fun `disabled is bit exact including extrema and silence`() {
        val samples = ShortArray(4096) { ((it * 7919) % 65536 - 32768).toShort() }
        assertArrayEquals(samples, process(newProcessor(false), samples))
        assertArrayEquals(ShortArray(128), process(newProcessor(false), ShortArray(128)))
    }

    @Test fun `enabled attenuates loud PCM and preserves channel balance`() {
        val original = tone(48000 * 2)
        val output = process(newProcessor(true), original)
        val index = output.size - 50
        assertTrue(abs(output[index].toInt()) < abs(original[index].toInt()))
        for (i in output.indices step 2) assertEquals(output[i], output[i + 1])
        assertTrue(output.all { abs(it.toInt()) <= 29205 })
    }

    @Test fun `switching off restores byte exact output immediately`() {
        val processor = newProcessor(true)
        process(processor, tone(48000))
        processor.setEnabled(false)
        val samples = tone(4096)
        assertArrayEquals(samples, process(processor, samples))
    }

    @Test fun `flush and renderer stream reset both discard old loudness and gain`() {
        for (flush in listOf(true, false)) {
            val processor = newProcessor(true)
            process(processor, tone(48000))
            if (flush) processor.flush() else processor.resetMeasurement()
            val quiet = tone(4800, 0.01)
            assertArrayEquals(process(newProcessor(true), quiet), process(processor, quiet))
        }
    }

    @Test fun `toggle back on cannot inherit old measurements`() {
        val processor = newProcessor(true)
        process(processor, tone(48000))
        processor.setEnabled(false)
        processor.setEnabled(true)
        val quiet = tone(4800, 0.01)
        assertArrayEquals(process(newProcessor(true), quiet), process(processor, quiet))
    }

    @Test fun `different decoder buffer sizes produce identical normalized samples`() {
        val samples = tone(48000)
        val whole = process(newProcessor(true), samples)
        val split = newProcessor(true)
        val result = ArrayList<Short>()
        samples.toList().chunked(1024).forEach { result.addAll(process(split, it.toShortArray()).toList()) }
        assertArrayEquals(whole, result.toShortArray())
    }

    @Test fun `unsupported formats are inactive instead of guessed channel weighting`() {
        for (format in listOf(
            AudioFormat(48000, 6, C.ENCODING_PCM_16BIT),
            AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT),
            AudioFormat(4000, 1, C.ENCODING_PCM_16BIT)
        )) {
            val processor = NormalizationAudioProcessor()
            assertEquals(AudioFormat.NOT_SET, processor.configure(format))
            assertFalse(processor.isActive)
        }
    }

    @Test fun `renderer sink refuses encoded bypass and offload`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sink = createNormalizationSink(context, newProcessor(true))
        try {
            val encoded = androidx.media3.common.Format.Builder()
                .setSampleMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                .setSampleRate(48000).setChannelCount(2).build()
            assertFalse(sink.supportsFormat(encoded))
            assertEquals(androidx.media3.exoplayer.audio.AudioSink.SINK_FORMAT_UNSUPPORTED,
                sink.getFormatSupport(encoded))
            assertFalse(sink.getFormatOffloadSupport(encoded).isFormatSupported)
        } finally { sink.reset() }
    }

    @Test fun `renderer discontinuity resets measurement even without a PCM format change`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val processor = newProcessor(true)
        val sink = createNormalizationSink(context, processor)
        try {
            process(processor, tone(48000))
            sink.handleDiscontinuity()
            val quiet = tone(4800, 0.01)
            assertArrayEquals(process(newProcessor(true), quiet), process(processor, quiet))
        } finally { sink.reset() }
    }

    @Test fun `end of stream drains and reset allows reconfiguration`() {
        val processor = newProcessor(true, 1)
        processor.queueInput(input(ShortArray(100)))
        processor.queueEndOfStream()
        assertFalse(processor.isEnded)
        processor.output
        assertTrue(processor.isEnded)
        processor.reset()
        assertFalse(processor.isActive)
        processor.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        assertArrayEquals(ShortArray(100), process(processor, ShortArray(100)))
    }
}
