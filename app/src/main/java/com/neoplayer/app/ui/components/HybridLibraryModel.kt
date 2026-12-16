package com.neoplayer.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.PlaylistMemberRow
import com.neoplayer.app.data.local.QueueTrackRow
import com.neoplayer.app.data.local.TrackEntity
import java.net.URI
import java.util.Locale

internal enum class LibrarySource(val label: String) {
    ALL("All"), STREAMING("Streaming"), LOCAL("Local Files");
    fun accepts(track: TrackEntity): Boolean = this == ALL ||
        (this == STREAMING && trackOrigin(track) == TrackOrigin.STREAMING) ||
        (this == LOCAL && trackOrigin(track) == TrackOrigin.LOCAL)
}
internal enum class TrackOrigin { LOCAL, STREAMING, UNKNOWN }
internal enum class WideLibrarySection(val title: String) {
    HOME("Home"), TRACKS("Tracks"), ALBUMS("Albums"), ARTISTS("Artists"), PLAYLISTS("Playlists"), FOLDERS("Folders")
}
internal val LocalWideLibrary = staticCompositionLocalOf { false }

internal fun trackOrigin(track: TrackEntity): TrackOrigin {
    val uri = runCatching { URI(track.contentUri) }.getOrNull() ?: return TrackOrigin.UNKNOWN
    return when {
        uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") && !uri.host.isNullOrBlank() -> TrackOrigin.STREAMING
        uri.scheme?.lowercase(Locale.ROOT) in setOf("content", "file") -> TrackOrigin.LOCAL
        else -> TrackOrigin.UNKNOWN
    }
}
internal fun trackSourceBadge(track: TrackEntity): String = when (trackOrigin(track)) {
    TrackOrigin.STREAMING -> "Streaming"
    TrackOrigin.UNKNOWN -> "Unknown source"
    TrackOrigin.LOCAL -> "Local Files · " + when (track.mimeType.lowercase(Locale.ROOT)) {
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/mp4", "audio/m4a", "audio/x-m4a" -> "M4A"
        "audio/wav", "audio/x-wav" -> "WAV"
        "audio/ogg" -> "OGG"
        else -> "Audio"
    }
}

/** Never re-add stale queued local identities; only known session streams augment Room's available rows. */
internal fun hybridLibraryTracks(local: List<TrackEntity>, queue: List<QueueTrackRow>, current: TrackEntity?): List<TrackEntity> {
    val streams = queue.map { row -> TrackEntity(id = row.trackId, title = row.title, artist = row.artist,
        album = row.album, durationMs = row.durationMs, contentUri = row.contentUri, artworkUri = row.artworkUri,
        isFavourite = row.isFavourite, dateAdded = 0) }.filter { trackOrigin(it) == TrackOrigin.STREAMING }
    return (local + streams + listOfNotNull(current?.takeIf { trackOrigin(it) == TrackOrigin.STREAMING }))
        .filter { it.availability == "AVAILABLE" && !it.isExcluded }.distinctBy { it.id }
}
internal data class WideLibraryCollection(val key: String, val title: String, val subtitle: String,
    val tracks: List<TrackEntity>, val artwork: String? = tracks.firstOrNull()?.artworkUri)

internal fun libraryFolders(tracks: List<TrackEntity>): List<WideLibraryCollection> = tracks
    .filter { trackOrigin(it) == TrackOrigin.LOCAL }.groupBy { track ->
        val parent = track.relativePath.trim('/').ifBlank { track.filePath.substringBeforeLast('/', "").trimEnd('/') }
        if (parent.isBlank()) "unlocated:" else "${track.mediaVolume.ifBlank { "device" }}:$parent"
    }.map { (location, songs) ->
        val path = location.substringAfter(':')
        WideLibraryCollection("folder:$location", path.substringAfterLast('/').ifBlank { "Imported / other files" },
            if (path.isBlank()) "Folder location unavailable" else location, songs)
    }.sortedBy { it.title.lowercase(Locale.ROOT) }

internal fun libraryPlaylists(playlists: List<PlaylistEntity>, members: List<PlaylistMemberRow>,
    tracks: List<TrackEntity>, source: LibrarySource): List<WideLibraryCollection> {
    val byId = tracks.associateBy { it.id }
    val membership = members.groupBy { it.playlistId }
    return playlists.mapNotNull { playlist ->
        val songs = membership[playlist.id].orEmpty().mapNotNull { byId[it.trackId] }.filter(source::accepts)
        if (source != LibrarySource.ALL && songs.isEmpty()) null else WideLibraryCollection("playlist:${playlist.id}",
            playlist.name, "${songs.size} tracks", songs, playlist.artworkUri ?: songs.firstOrNull()?.artworkUri)
    }
}
internal fun collectionSourceBadge(tracks: List<TrackEntity>): String {
    val origins = tracks.map(::trackOrigin).toSet()
    return when {
        origins.isEmpty() -> "Empty"
        origins == setOf(TrackOrigin.LOCAL) -> "Local Files"
        origins == setOf(TrackOrigin.STREAMING) -> "Streaming"
        else -> "Mixed sources"
    }
}
internal fun wideLibraryColumns(availableWidthDp: Float, featured: Boolean = false): Int =
    (availableWidthDp / if (featured) 170f else 150f).toInt().coerceIn(1, if (featured) 4 else 5)

internal fun useWideLibrary(widthDp: Int, heightDp: Int): Boolean =
    widthDp >= 840 || (widthDp >= 720 && widthDp > heightDp)
