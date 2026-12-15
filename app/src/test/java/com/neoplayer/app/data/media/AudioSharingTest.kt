package com.neoplayer.app.data.media

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.TrackEntity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class AudioSharingTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun row(id: Long)=TrackEntity(id=id,title="Song",artist="Artist",album="Album",contentUri="content://audio/songs/$id")
    @Test fun `single sharing sends actual audio with only temporary read access`() {
        val result=AudioSharing.build(context,listOf(row(1))) { true }
        val intent=result.intent!!
        assertEquals(Intent.ACTION_SEND,intent.action);assertEquals("audio/*",intent.type)
        assertEquals(Uri.parse(row(1).contentUri),intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,intent.flags)
        assertEquals(1,intent.clipData!!.itemCount)
    }
    @Test fun `batch sharing preserves selection order in stream extras and ClipData`() {
        val result=AudioSharing.build(context,listOf(row(3),row(1),row(2))) { true }
        val intent=result.intent!!
        assertEquals(Intent.ACTION_SEND_MULTIPLE,intent.action)
        val uris=intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals(listOf("3","1","2"),uris.map{it.lastPathSegment})
        assertEquals(uris,(0 until intent.clipData!!.itemCount).map{intent.clipData!!.getItemAt(it).uri})
    }
    @Test fun `duplicate IDs and aliases are shared only once`() {
        val result=AudioSharing.build(context,listOf(row(1),row(1),row(2).copy(contentUri=row(1).contentUri))) { true }
        assertEquals(1,result.sharedCount)
    }
    @Test fun `denied missing and excluded files are skipped not shared as metadata`() {
        val result=AudioSharing.build(context,listOf(row(1),row(2),row(3).copy(isExcluded=true),row(4).copy(availability="MISSING"))) {
            if(it.lastPathSegment=="1") throw SecurityException() else true
        }
        assertEquals(1,result.sharedCount);assertEquals(Uri.parse(row(2).contentUri),result.intent!!.clipData!!.getItemAt(0).uri)
    }
    @Test fun `network URI and transient online songs never become local audio shares`() {
        val result=AudioSharing.build(context,listOf(row(1).copy(contentUri="https://example.invalid/audio"),row(-1))) { true }
        assertNull(result.intent);assertEquals(0,result.sharedCount)
    }
    @Test fun `unreadable audio never creates an empty chooser request`() {
        assertNull(AudioSharing.build(context,listOf(row(1))) { false }.intent)
        assertNull(AudioSharing.build(context,emptyList()) { true }.intent)
    }
    @Test fun `unsupported file mapping never leaks a raw file URI`() {
        val result=AudioSharing.build(context,listOf(row(1).copy(contentUri="file:///storage/unmapped/song.mp3"))) { true }
        assertNull(result.intent)
    }
    @Test fun `share intent is bounded to avoid oversized binder transactions`() {
        val result=AudioSharing.build(context,(1L..300L).map{row(it)}) { true }
        assertEquals(AudioSharing.MAX_ITEMS,result.sharedCount)
        assertEquals(250,result.intent!!.clipData!!.itemCount)
    }

}
