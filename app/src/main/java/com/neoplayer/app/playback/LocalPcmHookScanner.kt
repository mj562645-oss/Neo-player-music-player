package com.neoplayer.app.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import com.neoplayer.app.data.local.TrackEntity
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Bounded streaming decoder. No retained PCM, network, microphone or Visualizer permission. */
internal class LocalPcmHookScanner(private val context: Context) {
    suspend fun scan(track: TrackEntity): Long? {
        val uri = Uri.parse(track.contentUri)
        if (uri.scheme !in setOf("content", "file") || track.durationMs !in 45_000L..1_200_000L) return null
        val fromMs = track.durationMs / 5
        val toMs = track.durationMs * 4 / 5
        val bins = ((toMs - fromMs) / 250).toInt()
        val sums = DoubleArray(bins)
        val counts = IntArray(bins)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var started = false
        try {
            extractor.setDataSource(context, uri, null)
            val audioIndex = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(audioIndex)
            val format = extractor.getTrackFormat(audioIndex)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start(); started = true
            extractor.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var inputDone = false
            var complete = false
            val info = MediaCodec.BufferInfo()
            val deadline = SystemClock.elapsedRealtime() + 8_000
            while (!complete) {
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() > deadline) return null
                if (!inputDone) {
                    val input = decoder.dequeueInputBuffer(5_000)
                    if (input >= 0) {
                        val buffer = decoder.getInputBuffer(input) ?: return null
                        val pts = extractor.sampleTime
                        val size = if (pts < 0 || pts > toMs * 1000 + 1_000_000) -1 else extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(input, 0, size, pts, 0); extractor.advance()
                        }
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 5_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = decoder.outputFormat
                    sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    encoding = if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) out.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                } else if (output >= 0) {
                    try {
                        if (sampleRate <= 0 || channels !in 1..32) return null
                        val bytes = when (encoding) {
                            AudioFormat.ENCODING_PCM_16BIT -> 2
                            AudioFormat.ENCODING_PCM_FLOAT -> 4
                            else -> return null
                        }
                        val buffer = decoder.getOutputBuffer(output)?.order(ByteOrder.nativeOrder()) ?: return null
                        val frames = info.size / (bytes * channels)
                        // Sample roughly 4k frames/s; fold channels into one mono-energy envelope.
                        val stride = (sampleRate / 4_000).coerceAtLeast(1)
                        for (frame in 0 until frames step stride) {
                            val timeUs = info.presentationTimeUs + frame * 1_000_000L / sampleRate
                            val bin = ((timeUs / 1000 - fromMs) / 250).toInt()
                            if (timeUs < fromMs * 1000 || bin !in sums.indices) continue
                            var square = 0.0
                            for (channel in 0 until channels) {
                                val offset = info.offset + (frame * channels + channel) * bytes
                                val value = if (bytes == 2) buffer.getShort(offset) / 32768.0 else buffer.getFloat(offset).toDouble()
                                if (!value.isFinite()) return null
                                square += value * value
                            }
                            sums[bin] += square / channels; counts[bin]++
                        }
                        if (info.presentationTimeUs / 1000 + frames * 1000L / sampleRate >= toMs ||
                            info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) complete = true
                    } finally { decoder.releaseOutputBuffer(output, false) }
                }
            }
            // Missing bins reject partial/corrupt decodes rather than caching a misleading peak.
            return energyHookStart(sums.indices.map { if (counts[it] == 0) Double.NaN else sqrt(sums[it] / counts[it]) }, fromMs)
        } finally {
            if (started) runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
