package com.neoplayer.app.data.media

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.LibrarySyncCheckpoint
import com.neoplayer.app.data.local.TrackEntity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class MediaStoreSnapshotReaderTest {
    private lateinit var context: Context
    private lateinit var audio: File
    private var calls=0
    private var mode="empty"
    private var generation: () -> Long={1L}
    private var version: () -> String={"v1"}
    private val provider=object:ContentProvider(){
        override fun onCreate()=true
        override fun getType(uri:Uri)="audio/mpeg"
        override fun insert(uri:Uri,values:ContentValues?):Uri?=null
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?)=0
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?)=0
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor=ParcelFileDescriptor.open(audio,ParcelFileDescriptor.MODE_READ_ONLY)
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor?{
            calls++
            when(mode){
                "null"->return null
                "error"->throw SecurityException("private error text")
                "cancel"->throw CancellationException()
            }
            val columns=projection!!.map{it}.toTypedArray()
            val cursor=object:MatrixCursor(columns){
                override fun onMove(oldPosition:Int,newPosition:Int):Boolean{
                    if(mode=="partial" && newPosition==1) throw IllegalStateException("provider disappeared")
                    return true
                }
            }
            if(mode!="empty") repeat(if(mode=="partial"||mode=="duplicate")2 else 1){
                val values=mapOf<String,Any>("_id" to 10L,"_display_name" to "song.mp3","_size" to audio.length(),"duration" to 100000L,
                    "artist" to "Artist","album" to "Album","title" to "Song","generation_modified" to 1L)
                cursor.addRow(columns.map{values[it] ?: if(it in listOf("_data","mime_type","relative_path","genre")) "" else 0})
            }
            return cursor
        }
    }
    @Before fun setup(){
        context=ApplicationProvider.getApplicationContext()
        shadowOf(context.applicationContext as Application).grantPermissions(Manifest.permission.READ_MEDIA_AUDIO)
        audio=File.createTempFile("neo-reader-", ".mp3",context.cacheDir).apply{writeText("actual fixture bytes")}
        ShadowContentResolver.registerProviderInternal("media",provider)
        shadowOf(context.contentResolver).registerInputStream(
            Uri.parse("content://media/external_primary/audio/media/10"), audio.inputStream())
    }
    @After fun close(){audio.delete()}
    private fun reader()=MediaStoreSnapshotReader(context,{setOf("external_primary")},{version()},{generation()})
    private fun tracked()=TrackEntity(id=1,title="Song",artist="Artist",album="Album",contentUri="content://media/external_primary/audio/media/10",mediaVolume="external_primary")

    @Test fun `successful empty cursor is authoritative`()=runBlocking{
        assertTrue(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `null cursor is failure not empty library`()=runBlocking{
        mode="null";assertFalse(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `security failure is failure not empty library`()=runBlocking{
        mode="error";assertFalse(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `partial cursor never publishes its prefix`()=runBlocking{
        mode="partial";val result=reader().read(emptyList(),emptyList(),false).volumes.single()
        assertFalse(result.complete);assertTrue(result.tracks.isEmpty())
    }
    @Test fun `generation change during enumeration forces retry`()=runBlocking{
        var n=0L;generation={n++}
        assertFalse(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `provider version change during enumeration forces retry`()=runBlocking{
        var n=0;version={if(n++==0)"v1" else "v2"}
        assertFalse(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `matching generation checkpoint skips unchanged volume`()=runBlocking{
        val result=reader().read(listOf(tracked()),listOf(LibrarySyncCheckpoint("external_primary","v1",1)),false)
        assertTrue(result.volumes.single().unchanged);assertEquals(0,calls)
    }
    @Test fun `manual force bypasses generation checkpoint`()=runBlocking{
        reader().read(listOf(tracked()),listOf(LibrarySyncCheckpoint("external_primary","v1",1)),true)
        assertEquals(1,calls)
    }
    @Test fun `changed provider version bypasses matching generation`()=runBlocking{
        version={"v2"};reader().read(listOf(tracked()),listOf(LibrarySyncCheckpoint("external_primary","v1",1)),false)
        assertEquals(1,calls)
    }
    @Test fun `permission denial never calls provider`()=runBlocking{
        shadowOf(context.applicationContext as Application).denyPermissions(Manifest.permission.READ_MEDIA_AUDIO)
        assertFalse(reader().read(listOf(tracked()),emptyList(),false).permissionGranted);assertEquals(0,calls)
    }
    @Test fun `concrete volume URI and full fingerprint come from actual readable bytes`()=runBlocking{
        mode="row";val row=reader().read(emptyList(),emptyList(),false).volumes.single().tracks.single()
        assertEquals("content://media/external_primary/audio/media/10",row.contentUri)
        val expected=java.security.MessageDigest.getInstance("SHA-256").digest(audio.readBytes()).joinToString(""){"%02x".format(it)}
        assertEquals(expected,row.audioFingerprint);assertEquals("AVAILABLE",row.availability)
    }
    @Test fun `duplicate provider identities fail the whole volume`()=runBlocking{
        mode="duplicate";assertFalse(reader().read(emptyList(),emptyList(),false).volumes.single().complete)
    }
    @Test fun `cancellation propagates instead of becoming provider failure`()=runBlocking{
        mode="cancel"
        try{reader().read(emptyList(),emptyList(),false);fail("cancellation swallowed")}catch(_:CancellationException){}
    }
    @Test fun `storage enumeration failure is unknown inventory not proof all volumes disappeared`()=runBlocking {
        val reader=MediaStoreSnapshotReader(context,{throw IllegalStateException("storage service unavailable")},{"v1"},{1L})
        val snapshot=reader.read(listOf(tracked()),emptyList(),false)
        assertFalse(snapshot.volumesKnown);assertEquals(0,calls)
    }

}
