package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity

/** Stable collection order, not tap order or a hash-set iteration order. */
data class SongSelection(
    val sourceIds: List<Long> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val playlistId: Long? = null,
    val active: Boolean = false,
    val sourceKey: String = "",
    val restoreReference: String? = null
) {
    val checkpointKey: String = java.util.UUID.randomUUID().toString()
    private val membership: Set<Long> by lazy(LazyThreadSafetyMode.NONE) { sourceIds.toHashSet() }
    fun contains(id: Long): Boolean = id in membership
    fun begin(source: List<Long>, id: Long, playlist: Long? = null, key: String = "songs"): SongSelection {
        val ordered = source.filter { it > 0 }.distinct()
        return SongSelection(ordered, setOf(id).intersect(ordered.toSet()), playlist, true, key)
    }
    fun toggle(id: Long): SongSelection = if (!contains(id)) this else
        copy(selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id)
    fun all() = copy(selectedIds = sourceIds.toSet())
    fun none() = copy(selectedIds = emptySet())
    fun reconcile(availableIds: Set<Long>): SongSelection {
        if(restoreReference != null || (sourceIds.all { it in availableIds } && selectedIds.all { it in availableIds })) return this
        return copy(sourceIds = sourceIds.filter { it in availableIds }, selectedIds = selectedIds.intersect(availableIds))
    }
    fun orderedIds(): List<Long> = sourceIds.filter { it in selectedIds }.distinct()
}

data class SongActionContext(val trackId: Long, val sourceIds: List<Long>, val playlistId: Long? = null, val sourceKey: String = "songs")

fun eligibleSongs(rows: List<TrackEntity>): List<TrackEntity> = rows.filter {
    it.id > 0 && !it.isExcluded && it.availability == LibraryAvailability.AVAILABLE
}.distinctBy { it.id }

/** Basic Phase-3 radio: deterministic related local songs, not an adaptive/AI recommendation. */
fun localSongRadio(seedId: Long, library: List<TrackEntity>): List<TrackEntity> {
    val songs = eligibleSongs(library)
    val seed = songs.firstOrNull { it.id == seedId } ?: return emptyList()
    fun score(row: TrackEntity): Int =
        (if (row.artist.equals(seed.artist, true) && seed.artist.isNotBlank() && !seed.artist.startsWith("Unknown", true)) 4 else 0) +
        (if (row.album.equals(seed.album, true) && seed.album.isNotBlank() && seed.album !in listOf("Single", "Unknown Album")) 2 else 0) +
        (if (row.genre.equals(seed.genre, true) && seed.genre.isNotBlank() && seed.genre != "Other") 1 else 0)
    return listOf(seed) + songs.filter { it.id != seedId && score(it) > 0 }
        .sortedWith(compareByDescending<TrackEntity> { score(it) }.thenBy { it.title.lowercase() }.thenBy { it.id }).take(49)
}

/** Batch input deduplication never removes intentional repeats already in the playing queue. */
internal fun queueBatchInsertionIndex(currentIndex: Int, count: Int, next: Boolean): Int =
    if (next) (currentIndex + 1).coerceIn(0, count) else count

internal suspend fun validatedQueueBatch(rows: List<TrackEntity>, validate: suspend (TrackEntity) -> TrackEntity?): List<TrackEntity> =
    rows.distinctBy { it.id }.mapNotNull { validate(it) }
