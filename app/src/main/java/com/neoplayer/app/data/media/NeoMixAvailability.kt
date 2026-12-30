package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity

/** Retained recommendations are snapshots, not authority to play missing/excluded files.
 * Reconcile immediately even while a new generation is pending or fails.
 */
internal fun accessibleMixes(mixes: List<NeoGeneratedMix>, current: List<TrackEntity>): List<NeoGeneratedMix> {
    val available=eligibleSongs(current).associateBy { it.id }
    return mixes.mapNotNull { mix ->
        val tracks=mix.tracks.distinctBy { it.id }.mapNotNull { available[it.id] }
        val ids=tracks.map { it.id }.toSet()
        if(tracks.isEmpty()) null else mix.copy(tracks=tracks,explanations=mix.explanations.filterKeys { it in ids })
    }
}
