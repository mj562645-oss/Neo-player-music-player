package com.neoplayer.app.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/** Always in the PCM pipeline so the switch can change live, without rebuilding a player. */
@OptIn(UnstableApi::class)
internal class NormalizationAudioProcessor : BaseAudioProcessor() {
    @Volatile private var normalizationEnabled = false
    private val resetGeneration = AtomicLong()
    private var appliedGeneration = -1L
    private var normalizer: TrackNormalizer? = null
    @Volatile private var preampTarget=1.0
    @Volatile var preampSupported=false; private set
    @Volatile var preampMb=0; private set
    private var preampGain=1.0
    /** Real PCM attenuation before native output effects; normalization cannot undo it. */
    fun setPreampMb(mb: Int) { preampMb=mb.coerceIn(-3600,0);preampTarget=Math.pow(10.0,mb.coerceIn(-3600,0)/2000.0) }

    fun setEnabled(value: Boolean) {
        if (normalizationEnabled == value) return
        normalizationEnabled = value
        resetMeasurement()
    }

    /** Safe from either the service thread or renderer thread; state belongs to queueInput only. */
    fun resetMeasurement() { resetGeneration.incrementAndGet() }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        preampSupported=inputAudioFormat.encoding==C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in 1..2 && inputAudioFormat.sampleRate in 8000..192000
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount in 1..2 && inputAudioFormat.sampleRate in 8000..192000
        ) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun onFlush() {
        normalizer = null
        preampGain=preampTarget
        appliedGeneration = -1L
    }

    override fun onReset() { normalizer = null;preampSupported=false }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 polls/drains with AudioProcessor.EMPTY_BUFFER even before the first PCM frame.
        // BaseAudioProcessor initially owns that same singleton: replaceOutputBuffer(0) followed
        // by output.put(inputBuffer) would be a forbidden self-copy. Empty input must also leave
        // any pending output intact rather than clearing its position/limit.
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        if (!normalizationEnabled && preampTarget==1.0 && kotlin.math.abs(preampGain-1.0)<.000001) {
            normalizer = null
            output.put(inputBuffer).flip() // Off is byte-for-byte passthrough, including silence.
            return
        }
        val generation = resetGeneration.get()
        if (generation != appliedGeneration || normalizer == null) {
            normalizer = TrackNormalizer(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
            appliedGeneration = generation
        }
        val state = checkNotNull(normalizer)
        val smoothing=1.0-Math.exp(-1.0/(inputAudioFormat.sampleRate*.015))
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val stereo = inputAudioFormat.channelCount == 2
        // Media3 supplies complete interleaved PCM frames to the processor chain.
        while (inputBuffer.hasRemaining()) {
            val left = inputBuffer.short.toInt()
            val right = if (stereo) inputBuffer.short.toInt() else 0
            preampGain+=(preampTarget-preampGain)*smoothing
            val gain = (if(normalizationEnabled) state.gainForFrame(left / 32768.0, right / 32768.0) else 1.0)*preampGain
            output.putShort((left * gain).roundToInt().coerceIn(-32768, 32767).toShort())
            if (stereo) output.putShort((right * gain).roundToInt().coerceIn(-32768, 32767).toShort())
        }
        output.flip()
    }
}

/**
 * Decode to PCM even on HDMI/Bluetooth routes offering encoded passthrough or offload: those paths
 * would bypass measurement/gain altogether. Float output is disabled so Media3's built-in PCM
 * conversion feeds 16-bit frames to our custom processor. Surround is explicitly unnormalized.
 */
@OptIn(UnstableApi::class)
internal class NormalizingRenderersFactory(
    context: Context,
    private val normalizer: NormalizationAudioProcessor
) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return createNormalizationSink(context, normalizer, enableAudioTrackPlaybackParams)
    }
}

@OptIn(UnstableApi::class)
internal fun createNormalizationSink(
    context: Context,
    normalizer: NormalizationAudioProcessor,
    enableAudioTrackPlaybackParams: Boolean = false
): AudioSink {
    val sink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(false)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioProcessors(arrayOf(normalizer))
        .build()
    return object : ForwardingAudioSink(sink) {
        override fun supportsFormat(format: Format): Boolean =
            format.sampleMimeType == MimeTypes.AUDIO_RAW && super.supportsFormat(format)

        override fun getFormatSupport(format: Format): Int =
            if (format.sampleMimeType == MimeTypes.AUDIO_RAW) super.getFormatSupport(format)
            else AudioSink.SINK_FORMAT_UNSUPPORTED

        override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport =
            AudioOffloadSupport.DEFAULT_UNSUPPORTED

        override fun handleDiscontinuity() {
            // Renderer stream boundary, not a delayed UI media-item callback: prevents
            // gapless/prebuffered next songs from inheriting the previous song's estimate.
            normalizer.resetMeasurement()
            super.handleDiscontinuity()
        }
    }
}
