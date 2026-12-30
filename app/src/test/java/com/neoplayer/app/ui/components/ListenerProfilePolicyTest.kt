package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.screens.profileRecentTracks
import com.neoplayer.app.ui.screens.tabletFeatures
import com.neoplayer.app.ui.screens.tabletArtworkColumns
import org.junit.Assert.*
import org.junit.Test

class ListenerProfilePolicyTest {
    private fun track(id: Long) = TrackEntity(id = id, title = "Song $id", artist = "Artist", album = "Album", contentUri = "content://audio/$id")
    private fun heard(id: Long, at: Long) = ListeningHistoryEntity(trackId = id, trackTitle = "Old title", artistName = "Artist", albumName = "Album", genre = "Pop", durationListenedMs = 30000, playedAt = at)

    @Test fun `recent cards use current metadata and keep latest unique track order`() {
        val tracks = listOf(track(1), track(2))
        val result = profileRecentTracks(listOf(heard(1, 1), heard(2, 2), heard(1, 3)), tracks)
        assertEquals(listOf(1L, 2L), result.map { it.id })
        assertEquals("Song 1", result.first().title)
    }

    @Test fun `missing excluded inaccessible and empty URI songs cannot be offered for playback`() {
        val tracks = listOf(track(1).copy(isExcluded = true), track(2).copy(availability = "MISSING"), track(3).copy(contentUri = ""))
        assertTrue(profileRecentTracks((1L..4L).map { heard(it, it) }, tracks).isEmpty())
    }

    @Test fun `profile limits recent feed and empty history stays empty`() {
        assertTrue(profileRecentTracks(emptyList(), listOf(track(1))).isEmpty())
        assertEquals(6, profileRecentTracks((1L..10L).map { heard(it, it) }, (1L..10L).map { track(it) }).size)
    }
    @Test fun `tablet features filter inaccessible tracks and keep current library metadata`() {
        val library = listOf(track(1), track(2).copy(isExcluded = true), track(3).copy(availability = "MISSING"))
        val features = tabletFeatures(library, listOf(track(3), track(2), track(1).copy(title = "Stale")), emptyList())
        assertEquals(3, features.size)
        assertTrue(features.all { it.tracks.map { row -> row.id } == listOf(1L) })
        assertEquals("Song 1", features.first().tracks.first().title)
    }

    @Test fun `tablet empty library has honest empty shelves`() {
        assertTrue(tabletFeatures(emptyList(), listOf(track(1)), emptyList()).all { it.tracks.isEmpty() })
    }

    @Test fun `tablet artwork columns adapt to split windows and large fonts`() {
        assertEquals(5, tabletArtworkColumns(900f, 1f))
        assertTrue(tabletArtworkColumns(500f, 1f) < 5)
        assertTrue(tabletArtworkColumns(700f, 2f) < tabletArtworkColumns(700f, 1f))
        assertEquals(1, tabletArtworkColumns(100f, 3f))
    }
}
