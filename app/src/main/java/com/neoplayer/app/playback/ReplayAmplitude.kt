package com.neoplayer.app.playback

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Pass-through PCM measurement; no recording permission, synthesized pulse or audio mutation. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class ReplayAmplitudeProcessor : BaseAudioProcessor() {
    @Volatile private var rms = 0f
    @Volatile private var measuredAt = 0L
    fun level(): Float = if (SystemClock.elapsedRealtime() - measuredAt < 200) rms else 0f
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioFormat.NOT_SET
    override fun queueInput(inputBuffer: ByteBuffer) {
        val copy = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        var sum = 0.0; var count = 0
        // Include every channel (a fixed sample stride can miss a right-only stereo signal).
        // This is a cheap RMS envelope, not an FFT; output remains byte-for-byte unchanged.
        while (copy.remaining() >= 2) {
            val value = copy.short / 32768.0
            sum += value * value; count++
        }
        rms = if (count == 0) 0f else (sqrt(sum / count) * 3).toFloat().coerceIn(0f, 1f)
        measuredAt = SystemClock.elapsedRealtime()
        replaceOutputBuffer(inputBuffer.remaining()).apply { put(inputBuffer); flip() }
    }
    override fun onFlush() { rms = 0f; measuredAt = 0L }
    override fun onReset() { onFlush() }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal class ReplayAmplitude {
    val meters = List(2) { ReplayAmplitudeProcessor() }
    fun playerFactory(context: Context): () -> androidx.media3.common.Player {
        var index = 0
        return {
            val processor = meters[index++]
            val factory = object : DefaultRenderersFactory(context.applicationContext) {
                override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink {
                    val sink = DefaultAudioSink.Builder(context).setEnableFloatOutput(false)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams).setAudioProcessors(arrayOf(processor)).build()
                    return object : ForwardingAudioSink(sink) {
                        override fun supportsFormat(format: Format): Boolean = format.sampleMimeType == MimeTypes.AUDIO_RAW && super.supportsFormat(format)
                        override fun getFormatSupport(format: Format): Int = if (format.sampleMimeType == MimeTypes.AUDIO_RAW) super.getFormatSupport(format) else AudioSink.SINK_FORMAT_UNSUPPORTED
                        override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport = AudioOffloadSupport.DEFAULT_UNSUPPORTED
                    }
                }
            }
            ExoPlayer.Builder(context.applicationContext, factory).build().apply {
                setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
            }
        }
    }
}
