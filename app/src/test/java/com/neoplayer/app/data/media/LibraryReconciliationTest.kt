package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.TrackEntity
import org.junit.Assert.*
import org.junit.Test

class LibraryReconciliationTest {
    private fun row(id: Long = 1, mediaId: Long = 10, hash: String = "hash-a", volume: String = "external_primary") = TrackEntity(
        id = id, mediaStoreId = mediaId, title = "Song", artist = "Artist", album = "Album",
        contentUri = "content://media/$volume/audio/media/$mediaId", currentFileName = "song.mp3", originalFileName = "song.mp3",
        sizeBytes = 500000, durationMs = 100000, mediaVolume = volume, mediaVersion = "v1", audioFingerprint = hash,
        isFavourite = true, playCount = 9, lastPlayedAt = 1234
    )
    private fun snapshot(vararg rows: TrackEntity) = LibrarySnapshot(
        listOf(VolumeSnapshot("external_primary", "v1", 5, rows.toList())), setOf("external_primary"))
    private fun plan(old: List<TrackEntity>, fresh: LibrarySnapshot) = LibraryReconciliation.plan(old, fresh)

    @Test fun `externally added file is a new identity`() {
        val result = plan(emptyList(), snapshot(row()))
        assertTrue(result.updates.isEmpty()); assertEquals(0L, result.additions.single().id)
    }
    @Test fun `complete empty inventory removes playable membership not identity`() {
        val result = plan(listOf(row()), snapshot())
        assertEquals(LibraryAvailability.MISSING, result.updates.single().availability)
        assertEquals(1L, result.updates.single().id); assertEquals(9, result.updates.single().playCount)
    }
    @Test fun `failed partial enumeration cannot declare absence or import partial rows`() {
        val result = plan(listOf(row()), LibrarySnapshot(listOf(VolumeSnapshot("external_primary", tracks = listOf(row(2,20)), complete = false)), setOf("external_primary")))
        assertTrue(result.updates.isEmpty()); assertTrue(result.additions.isEmpty())
    }
    @Test fun `renamed moved file retains id favourites and history key`() {
        val fresh = row().copy(currentFileName = "renamed.mp3", relativePath = "Music/New/", filePath = "/new/renamed.mp3")
        val updated = plan(listOf(row()), snapshot(fresh)).updates.single()
        assertEquals(1L, updated.id); assertTrue(updated.isFavourite); assertEquals(9, updated.playCount)
        assertEquals("song.mp3", updated.originalFileName); assertEquals("renamed.mp3", updated.currentFileName)
    }
    @Test fun `changed identifier recovers by unique full content fingerprint`() {
        val result = plan(listOf(row()), snapshot(row(0,99).copy(currentFileName = "new.mp3")))
        assertTrue(result.additions.isEmpty()); assertEquals(1L, result.updates.single().id)
        assertEquals(99L, result.updates.single().mediaStoreId)
    }
    @Test fun `identical title artist are never sufficient for recovery`() {
        val result = plan(listOf(row()), snapshot(row(0,99, "different")))
        assertEquals(1, result.additions.size); assertEquals(LibraryAvailability.MISSING, result.updates.single().availability)
    }
    @Test fun `ambiguous identical copies never steal an older identity`() {
        val result = plan(listOf(row(), row(2,20)), snapshot(row(0,99)))
        assertEquals(1, result.additions.size); assertEquals(2, result.updates.size)
    }
    @Test fun `ambiguous destination copies never both reuse one identity`() {
        val result = plan(listOf(row()), snapshot(row(0,98), row(0,99)))
        assertEquals(2, result.additions.size); assertEquals(LibraryAvailability.MISSING, result.updates.single().availability)
    }
    @Test fun `permission loss hides entries without losing favourites`() {
        val updated = plan(listOf(row()), LibrarySnapshot(emptyList(), emptySet(), permissionGranted = false)).updates.single()
        assertEquals(LibraryAvailability.PERMISSION, updated.availability); assertTrue(updated.isFavourite)
    }
    @Test fun `storage removal is not permanent deletion and remount restores id`() {
        val unavailable = plan(listOf(row()), LibrarySnapshot(emptyList(), emptySet())).updates.single()
        assertEquals(LibraryAvailability.STORAGE, unavailable.availability)
        val restored = plan(listOf(unavailable), snapshot(row())).updates.single()
        assertEquals(1L, restored.id); assertEquals(LibraryAvailability.AVAILABLE, restored.availability)
    }
    @Test fun `unknown volume inventory never proves an unmount`() {
        assertTrue(plan(listOf(row()), LibrarySnapshot(emptyList(), emptySet(), volumesKnown = false)).updates.isEmpty())
    }
    @Test fun `unchanged generation leaves an available identity untouched`() {
        val snapshot = LibrarySnapshot(listOf(VolumeSnapshot("external_primary", unchanged = true)), setOf("external_primary"))
        assertTrue(plan(listOf(row()), snapshot).updates.isEmpty())
    }
    @Test fun `provider reset reusing id for different content preserves history separately`() {
        val result = plan(listOf(row()), snapshot(row().copy(mediaVersion = "v2", audioFingerprint = "new-content")))
        assertEquals(1, result.additions.size)
        assertEquals("neo-unavailable://track/1", result.updates.single().contentUri)
        assertEquals(LibraryAvailability.MISSING, result.updates.single().availability)
    }
    @Test fun `provider reset swapping ids recovers both identities by content`() {
        val old = listOf(row(), row(2,20,"hash-b"))
        val fresh = listOf(row(0,20).copy(mediaVersion="v2"), row(0,10,"hash-b").copy(mediaVersion="v2"))
        val result = plan(old, snapshot(*fresh.toTypedArray()))
        assertTrue(result.additions.isEmpty())
        assertEquals(20L, result.updates.single { it.id == 1L }.mediaStoreId)
        assertEquals(10L, result.updates.single { it.id == 2L }.mediaStoreId)
    }
    @Test fun `legacy aggregate uri adopts exactly one concrete volume without changing Room id`() {
        val old = row().copy(contentUri="content://media/external/audio/media/10", mediaVolume="", audioFingerprint="")
        assertEquals(1L, plan(listOf(old), snapshot(row())).updates.single().id)
        val sd = row(0,10,volume="abcd-1234")
        val multi = LibrarySnapshot(listOf(VolumeSnapshot("external_primary", tracks=listOf(row())), VolumeSnapshot("abcd-1234",tracks=listOf(sd))), setOf("external_primary","abcd-1234"))
        assertEquals(2, plan(listOf(old), multi).additions.size)
    }
    @Test fun `SAF and network tracks are not removed by MediaStore inventory`() {
        val saf = row().copy(mediaVolume="", contentUri="content://documents/music/1")
        val network = row(2).copy(mediaVolume="",contentUri="https://example.invalid/music.mp3")
        assertTrue(plan(listOf(saf,network), snapshot()).updates.isEmpty())
    }
    @Test fun `offline volume cannot donate its identity to a copy on another volume`() {
        val old = row(volume="sd-card")
        assertEquals(1, plan(listOf(old), snapshot(row(0,99))).additions.size)
    }
    @Test fun `duplicate provider identities fail closed`() {
        try { plan(emptyList(), snapshot(row(),row())); fail("duplicate URI accepted") }
        catch (_: IllegalArgumentException) { }
    }
    @Test fun `hook cache survives unchanged scan but is invalidated when audio changes`() {
        val cached = row().copy(catchyStartMs = 32_000)
        assertTrue(plan(listOf(cached), snapshot(row())).updates.isEmpty())
        val changed = row().copy(sizeBytes = 700_000, dateModifiedSeconds = 123)
        assertNull(plan(listOf(cached), snapshot(changed)).updates.single().catchyStartMs)
        assertEquals(9, plan(listOf(cached), snapshot(changed)).updates.single().playCount)
    }

}
