package com.neoplayer.app.ui.components

import com.neoplayer.app.data.local.*
import org.junit.Assert.*
import org.junit.Test

class HybridLibraryModelTest {
    private fun track(id: Long = 1, uri: String = "content://media/$id") = TrackEntity(id = id,
        title = "Song $id", artist = "Artist", album = "Album", contentUri = uri)
    private fun row(id: Long, uri: String) = QueueTrackRow(id, 0, id, "Song", "Artist", "Album", 1000, uri, null, false, 0, 0)

    @Test fun `source comes from URI not database id or downloaded origin`() {
        assertEquals(TrackOrigin.STREAMING, trackOrigin(track(1, "https://audio.example.test/a.mp3")))
        assertEquals(TrackOrigin.LOCAL, trackOrigin(track(-1, "file:///music/downloaded.mp3")))
        assertEquals(TrackOrigin.UNKNOWN, trackOrigin(track(1, "not a uri")))
        assertFalse(LibrarySource.LOCAL.accepts(track(1, "https://audio.example.test/a")))
        assertFalse(LibrarySource.STREAMING.accepts(track()))
        assertTrue(LibrarySource.ALL.accepts(track(uri = "")))
    }
    @Test fun `badges distinguish formats without inventing stream quality`() {
        assertEquals("Local Files · FLAC", trackSourceBadge(track().copy(mimeType = "audio/flac")))
        assertEquals("Local Files · MP3", trackSourceBadge(track()))
        assertEquals("Streaming", trackSourceBadge(track(uri = "https://audio.example.test/a")))
        assertEquals("Unknown source", trackSourceBadge(track(uri = "")))
    }
    @Test fun `session streams augment library without resurrecting stale queued local tracks`() {
        val result = hybridLibraryTracks(listOf(track()), listOf(row(2, "content://media/2"), row(-2, "https://audio.example.test/stream")), null)
        assertEquals(listOf(1L, -2L), result.map { it.id })
    }
    @Test fun `hybrid projection deduplicates current stream and excludes unavailable identities`() {
        val stream = track(-2, "https://audio.example.test/stream")
        val result = hybridLibraryTracks(listOf(track(), track(2).copy(isExcluded = true), track(3).copy(availability = "MISSING")),
            listOf(row(-2, stream.contentUri)), stream)
        assertEquals(listOf(1L, -2L), result.map { it.id })
    }
    @Test fun `folders use volume and parent path so identical names on cards do not merge`() {
        val one = track().copy(relativePath = "Music/Live/", mediaVolume = "external_primary")
        val two = track(2).copy(relativePath = "Music/Live/", mediaVolume = "ABCD")
        val groups = libraryFolders(listOf(one, two, track(-2, "https://audio.example.test/stream")))
        assertEquals(2, groups.size)
        assertEquals(2, groups.map { it.key }.distinct().size)
        assertTrue(groups.all { it.title == "Live" && it.tracks.size == 1 })
    }
    @Test fun `unknown imported folder is honestly labelled instead of fabricated path`() {
        val folder = libraryFolders(listOf(track())).single()
        assertEquals("Imported / other files", folder.title)
        assertEquals("Folder location unavailable", folder.subtitle)
    }
    @Test fun `playlist filtering uses actual ordered members and counts and keeps empty only in all`() {
        val all = listOf(track(), track(2, "https://audio.example.test/stream"))
        val playlists = listOf(PlaylistEntity(1, "Mixed"), PlaylistEntity(2, "Empty"))
        val members = listOf(PlaylistMemberRow(1, 2), PlaylistMemberRow(1, 1))
        assertEquals(listOf(2L, 1L), libraryPlaylists(playlists, members, all, LibrarySource.ALL).first().tracks.map { it.id })
        assertEquals(2, libraryPlaylists(playlists, members, all, LibrarySource.ALL).size)
        assertEquals(listOf(1L), libraryPlaylists(playlists, members, all, LibrarySource.LOCAL).single().tracks.map { it.id })
        assertEquals(listOf(2L), libraryPlaylists(playlists, members, all, LibrarySource.STREAMING).single().tracks.map { it.id })
    }
    @Test fun `wide threshold and adaptive columns remain bounded for narrow panes and large tablets`() {
        assertTrue(useWideLibrary(900, 1200)); assertTrue(useWideLibrary(800, 411))
        assertFalse(useWideLibrary(600, 400)); assertFalse(useWideLibrary(800, 1100))
        assertEquals(1, wideLibraryColumns(120f)); assertEquals(3, wideLibraryColumns(500f))
        assertEquals(5, wideLibraryColumns(1400f)); assertEquals(4, wideLibraryColumns(1400f, true))
    }
}
