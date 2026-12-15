package com.neoplayer.app.data.media

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class SongUiSnapshotStoreTest {
    @get:Rule val folder=TemporaryFolder()
    @Test fun `large selection roundtrip keeps collection order selected subset and playlist`() = runBlocking {
        val store=SongUiSnapshotStore(folder.newFolder())
        val ids=(1L..100_000).toList().reversed()
        val state=SongSelection(ids,ids.filter { it%2L==0L }.toSet(),9,true,"playlist")
        val ref=store.saveSelection(state)
        val restored=store.load(ref)!!
        assertEquals(state,restored);assertEquals(ids.filter { it%2L==0L },restored.orderedIds())
    }
    @Test fun `missing corrupted and path traversal references fail closed`() = runBlocking {
        val directory=folder.newFolder();val store=SongUiSnapshotStore(directory)
        assertNull(store.load("../../outside"));assertNull(store.load(java.util.UUID.randomUUID().toString()))
        val ref=store.saveCollection(listOf(1,2,3));File(directory,"$ref.bin").writeText("corrupt")
        assertNull(store.load(ref))
    }
    @Test fun `immutable references never load a different selection`() = runBlocking {
        val store=SongUiSnapshotStore(folder.newFolder())
        val first=SongSelection().begin(listOf(3,1,2),1)
        val second=first.toggle(3)
        val a=store.saveSelection(first);val b=store.saveSelection(second)
        assertNotEquals(a,b);assertEquals(first,store.load(a));assertEquals(second,store.load(b))
    }
    @Test fun `cache eviction cannot turn missing collection into other songs`() = runBlocking {
        val store=SongUiSnapshotStore(folder.newFolder())
        val first=store.saveCollection(listOf(1))
        repeat(SongUiSnapshotStore.MAX_FILES+2) { store.saveCollection(listOf(it.toLong()+2)) }
        assertNull(store.load(first))
    }
    @Test fun `oversized snapshot is rejected without publishing partial selection`() = runBlocking {
        val directory=folder.newFolder();val store=SongUiSnapshotStore(directory)
        val state=SongSelection(sourceIds=(1L..SongUiSnapshotStore.MAX_IDS+1L).toList(),active=true)
        try { store.saveSelection(state);fail("oversized state accepted") } catch(_: IllegalArgumentException) { }
        assertNull(store.load(state.checkpointKey));assertTrue(directory.listFiles().orEmpty().isEmpty())
    }
    @Test fun `collection snapshot deduplicates positive ids in source order`() = runBlocking {
        val store=SongUiSnapshotStore(folder.newFolder())
        assertEquals(listOf(3L,1L,2L),store.load(store.saveCollection(listOf(3,1,-1,3,2,0)))!!.sourceIds)
    }
}
