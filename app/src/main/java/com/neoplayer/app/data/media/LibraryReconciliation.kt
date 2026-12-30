package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity

object LibraryAvailability {
    const val AVAILABLE = "AVAILABLE"
    const val MISSING = "MISSING"
    const val STORAGE = "STORAGE_UNAVAILABLE"
    const val PERMISSION = "PERMISSION_REQUIRED"
    const val UNREADABLE = "UNREADABLE"
}

data class VolumeSnapshot(
    val volume: String,
    val version: String = "",
    val generation: Long = -1,
    val tracks: List<TrackEntity> = emptyList(),
    val complete: Boolean = true,
    val unchanged: Boolean = false
)

data class LibrarySnapshot(
    val volumes: List<VolumeSnapshot>,
    val mountedVolumes: Set<String>,
    val volumesKnown: Boolean = true,
    val permissionGranted: Boolean = true
)


fun interface LibrarySnapshotSource {
    suspend fun read(existing: List<TrackEntity>, checkpoints: List<com.neoplayer.app.data.local.LibrarySyncCheckpoint>, force: Boolean): LibrarySnapshot
}

data class ReconciliationPlan(val updates: List<TrackEntity>, val additions: List<TrackEntity>)

/** Pure identity planning. Never deletes files, lyrics, memberships, or history. */
object LibraryReconciliation {
    fun isMediaStoreTrack(track: TrackEntity): Boolean =
        track.mediaVolume.isNotBlank() || track.contentUri.startsWith("content://media/")

    private fun sameLegacyFile(old: TrackEntity, fresh: TrackEntity): Boolean =
        old.mediaStoreId == fresh.mediaStoreId && old.sizeBytes > 0 && old.sizeBytes == fresh.sizeBytes &&
            old.durationMs == fresh.durationMs &&
            (old.currentFileName.isBlank() || old.currentFileName == fresh.currentFileName)

    private fun sameIdentity(old: TrackEntity, fresh: TrackEntity): Boolean {
        if (old.mediaVolume.isBlank()) return sameLegacyFile(old, fresh)
        if (old.mediaVersion == fresh.mediaVersion && old.availability == LibraryAvailability.AVAILABLE) return true
        return old.audioFingerprint.isNotBlank() && old.audioFingerprint == fresh.audioFingerprint
    }

    fun plan(existing: List<TrackEntity>, snapshot: LibrarySnapshot): ReconciliationPlan {
        val managed = existing.filter(::isMediaStoreTrack)
        val complete = snapshot.volumes.filter { it.complete && !it.unchanged }
        val byVolume = snapshot.volumes.associateBy { it.volume }
        val incoming = complete.flatMap { it.tracks }
        require(incoming.map { it.contentUri }.distinct().size == incoming.size) { "Duplicate provider identities" }
        val used = mutableSetOf<Long>()
        val matches = mutableMapOf<String, TrackEntity>()
        val oldByUri = managed.associateBy { it.contentUri }
        // URI is stable within a provider version; never trust reused ids after a reset.
        for (fresh in incoming) {
            val old = oldByUri[fresh.contentUri]
            if (old != null && sameIdentity(old, fresh) && used.add(old.id)) matches[fresh.contentUri] = old
        }
        // Adopt historical merged-external URIs only when the concrete-volume mapping is unique.
        for (fresh in incoming.filter { it.contentUri !in matches }) {
            val candidates = managed.filter { it.id !in used && it.mediaVolume.isBlank() && sameLegacyFile(it, fresh) }
            if (candidates.size == 1 && incoming.count { sameLegacyFile(candidates.single(), it) } == 1) {
                val old = candidates.single(); used += old.id; matches[fresh.contentUri] = old
            }
        }
        // Full-content SHA-256, unique on BOTH sides; no title/artist/path-only identity merges.
        val unmatched = incoming.filter { it.contentUri !in matches && it.audioFingerprint.isNotBlank() }
            .groupBy { it.audioFingerprint }
        val recoverable = managed.filter { it.id !in used && it.audioFingerprint.isNotBlank() &&
            byVolume[it.mediaVolume]?.let { volume -> volume.complete && !volume.unchanged } == true }
            .groupBy { it.audioFingerprint }
        for ((hash, freshRows) in unmatched) {
            val oldRows = recoverable[hash].orEmpty()
            if (freshRows.size == 1 && oldRows.size == 1) {
                val old = oldRows.single(); used += old.id; matches[freshRows.single().contentUri] = old
            }
        }
        val updates = mutableListOf<TrackEntity>()
        val additions = mutableListOf<TrackEntity>()
        for (fresh in incoming) {
            val old = matches[fresh.contentUri]
            if (old == null) additions += fresh.copy(id = 0) else {
                // Preserve edits, user statistics and all references; refresh physical location/state.
                val updated = old.copy(
                    mediaStoreId = fresh.mediaStoreId, contentUri = fresh.contentUri,
                    filePath = fresh.filePath, currentFileName = fresh.currentFileName,
                    originalFileName = old.originalFileName.ifBlank { fresh.currentFileName },
                    catchyStartMs = old.catchyStartMs.takeIf { old.durationMs == fresh.durationMs &&
                        old.sizeBytes == fresh.sizeBytes && old.dateModifiedSeconds == fresh.dateModifiedSeconds &&
                        old.audioFingerprint == fresh.audioFingerprint.ifBlank { old.audioFingerprint } },
                    sizeBytes = fresh.sizeBytes, durationMs = fresh.durationMs, mimeType = fresh.mimeType,
                    mediaVolume = fresh.mediaVolume, mediaVersion = fresh.mediaVersion,
                    relativePath = fresh.relativePath, dateModifiedSeconds = fresh.dateModifiedSeconds,
                    mediaGeneration = fresh.mediaGeneration, audioFingerprint = fresh.audioFingerprint.ifBlank { old.audioFingerprint },
                    availability = fresh.availability,
                    artworkUri = old.artworkUri ?: fresh.artworkUri
                )
                if (updated != old) updates += updated
            }
        }
        val claimedUris = incoming.mapTo(hashSetOf()) { it.contentUri }
        for (old in managed.filter { it.id !in used }) {
            val volume = byVolume[old.mediaVolume]
            val state = when {
                !snapshot.permissionGranted -> LibraryAvailability.PERMISSION
                !snapshot.volumesKnown -> old.availability
                old.mediaVolume.isNotBlank() && old.mediaVolume !in snapshot.mountedVolumes -> LibraryAvailability.STORAGE
                volume?.complete == true && !volume.unchanged -> LibraryAvailability.MISSING
                old.mediaVolume.isBlank() && snapshot.volumes.isNotEmpty() &&
                    snapshot.volumes.all { it.complete && !it.unchanged } -> LibraryAvailability.MISSING
                else -> old.availability
            }
            // Keep the historical identity when a provider reuses its former URI for another file.
            val uri = if (old.contentUri in claimedUris) "neo-unavailable://track/${old.id}" else old.contentUri
            val updated = old.copy(availability = state, contentUri = uri)
            if (updated != old) updates += updated
        }
        return ReconciliationPlan(updates, additions)
    }
}
