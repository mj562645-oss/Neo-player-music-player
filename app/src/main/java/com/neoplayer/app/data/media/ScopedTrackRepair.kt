package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class ScopedRepairResult(val checked: Int, val fixed: Int, val unavailable: Int, val failed: Int) {
    val message: String get() = "Fixed $fixed of $checked tracks" +
        if (unavailable + failed > 0) " · ${unavailable + failed} unavailable, unmatched or not writable" else ""
}

/** No default-to-library path. An immutable ID snapshot is the only authority for this job. */
internal suspend fun runScopedTrackRepair(ids: List<Long>, load: suspend (Long) -> TrackEntity?,
    repair: suspend (TrackEntity) -> Boolean, progress: (Int, Int) -> Unit): ScopedRepairResult {
    val scope = ids.filter { it > 0 }.distinct().toList()
    var fixed = 0; var unavailable = 0; var failed = 0
    scope.forEachIndexed { index, id ->
        currentCoroutineContext().ensureActive()
        progress(index, scope.size)
        try {
            val track = load(id)?.takeIf { it.id == id && it.availability == "AVAILABLE" && !it.isExcluded && !it.contentUri.startsWith("http") }
            if (track == null) unavailable++ else if (repair(track)) fixed++ else failed++
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed++ }
        progress(index + 1, scope.size)
    }
    return ScopedRepairResult(scope.size, fixed, unavailable, failed)
}
