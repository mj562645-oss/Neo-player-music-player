package com.neoplayer.app.playback

import android.content.Context
import com.neoplayer.app.data.local.NeoPlayerDatabase
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.stats.replayPreviewStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Offline heuristic, not a claim of musicological chorus recognition. Never modifies playback. */
internal class HookDetector(context: Context, private val db: NeoPlayerDatabase,
    private val energyScan: suspend (TrackEntity) -> Long? = LocalPcmHookScanner(context.applicationContext)::scan) {
    private val appContext = context.applicationContext
    private val lock = Mutex()
    suspend fun detect(track: TrackEntity): Long = withContext(Dispatchers.IO) { lock.withLock {
        val current = db.trackDao().getTrackById(track.id)
        if (current == null || current.contentUri != track.contentUri || current.isExcluded || current.availability != "AVAILABLE")
            return@withLock replayPreviewStart(track.durationMs)
        current.catchyStartMs?.takeIf { it in 0L..(current.durationMs - 15_000L).coerceAtLeast(0) }?.let { return@withLock it }
        if (current.durationMs < 45_000L) return@withLock 0L
        val lyrics = db.lyricsDao().getLyricsForTrack(current.id)?.syncedLrc.orEmpty()
        val lyricStart = lyricsHookStart(lyrics, current.durationMs) ?: try {
            readReplaySylt(appContext, current.contentUri)?.let { lyricsHookStart(it, current.durationMs) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
        val detected = lyricStart ?: try { energyScan(current) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
        // Don't persist fallback after temporary provider/codec failure: allow a later retry.
        if (detected == null) return@withLock replayPreviewStart(current.durationMs)
        val safe = detected.coerceIn(0, (current.durationMs - 15_000).coerceAtLeast(0))
        db.trackDao().cacheHook(current.id, current.contentUri, current.durationMs,
            current.dateModifiedSeconds, current.sizeBytes, safe)
        safe
    } }
}

internal fun lyricsHookStart(lrc: String, durationMs: Long): Long? {
    if (durationMs < 45_000 || lrc.isBlank()) return null
    val lines = LrcParser.parse(lrc).distinctBy { it.timeMs to it.text }
    fun normalized(text: String) = text.lowercase(java.util.Locale.ROOT).replace(Regex("[^\\p{L}\\p{N} ]"), " ")
        .trim().replace(Regex("\\s+"), " ")
    val phrases = lines.map { normalized(it.text) }
    val repeats = phrases.filter { it.split(' ').size >= 3 }.groupingBy { it }.eachCount()
    val candidates = lines.indices.filter { lines[it].timeMs in (durationMs / 4)..(durationMs * 3 / 4) && phrases[it].isNotBlank() }
    if (candidates.isEmpty()) return null
    // Adjacent repeated phrases favour a chorus block over isolated repeated words/ad-libs.
    val chorus = candidates.filter { (repeats[phrases[it]] ?: 0) > 1 }.maxByOrNull { i ->
        (repeats[phrases[i]] ?: 0) * 2 + if ((phrases.getOrNull(i + 1)?.let { repeats[it] } ?: 0) > 1) 3 else 0
    }
    val best = chorus ?: candidates.maxByOrNull { i ->
        val start = lines[i].timeMs
        lines.drop(i).takeWhile { it.timeMs < start + 15_000 }.sumOf { line -> normalized(line.text).split(' ').count { it.isNotBlank() } }
    } ?: return null
    return (lines[best].timeMs - 1_500).coerceIn(0, (durationMs - 15_000).coerceAtLeast(0))
}

/** 250ms RMS bins; only complete 15s windows qualify. Positive energy deltas estimate onsets. */
internal fun energyHookStart(rms: List<Double>, startMs: Long, binMs: Long = 250): Long? {
    if (binMs <= 0 || binMs > 15_000) return null
    val width = (15_000 / binMs).toInt()
    if (rms.size < width) return null
    var best = -1.0
    var bestIndex = -1
    for (i in 0..rms.size - width) {
        var energy = 0.0; var punch = 0.0
        for (j in i until i + width) {
            val value = rms[j]
            if (!value.isFinite() || value < 0) { energy = Double.NaN; break }
            energy += value * value
            if (j > i) punch += (value - rms[j - 1]).coerceAtLeast(0.0)
        }
        val score = kotlin.math.sqrt(energy / width) + 0.2 * punch / width
        if (score.isFinite() && score > best && score > 0.0001) { best = score; bestIndex = i }
    }
    return bestIndex.takeIf { it >= 0 }?.let { startMs + it * binMs }
}
