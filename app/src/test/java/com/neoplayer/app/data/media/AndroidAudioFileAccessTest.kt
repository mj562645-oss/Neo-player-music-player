package com.neoplayer.app.data.media

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class AndroidAudioFileAccessTest {
    private lateinit var context: Context
    private lateinit var access: AndroidAudioFileAccess
    private val uri="content://media/external_primary/audio/media/42"
    private var deleteCount=0
    private var calls=0
    private var requestMethod: String?=null
    private var lastSelection: String?=null
    private var lastArgs: List<String>?=null
    private var mode="present"
    private var deleteError: SecurityException? = null
    private val files=mutableListOf<File>()
    private val provider=object:ContentProvider() {
        override fun onCreate()=true
        override fun getType(uri:Uri)="audio/mpeg"
        override fun insert(uri:Uri,values:ContentValues?):Uri?=null
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?)=0
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int {
            calls++
            deleteError?.let { throw it }
            if(mode=="denied") throw SecurityException("denied")
            return deleteCount
        }
        override fun call(method: String,arg: String?,extras: android.os.Bundle?): android.os.Bundle {
            requestMethod=method
            val pending=android.app.PendingIntent.getBroadcast(context,0,android.content.Intent("neo.SYSTEM_DELETE"),android.app.PendingIntent.FLAG_IMMUTABLE)
            return android.os.Bundle().apply {
                putParcelable("result",pending);putParcelable("android.provider.extra.RESULT",pending)
            }
        }
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor? {
            if(selection!=null) { lastSelection=selection;lastArgs=selectionArgs?.toList() }
            if(mode=="null") return null
            if(mode=="denied") throw SecurityException("denied")
            return MatrixCursor(projection!!).apply {
                if(mode!="absent") addRow(projection.map { if(it=="is_trashed" && mode=="trashed") 1 else if(it=="_id") 42 else if(it=="volume_name" && mode=="primary") "external_primary" else 0 })
            }
        }
    }
    @Before fun setup() {
        context=ApplicationProvider.getApplicationContext()
        access=AndroidAudioFileAccess(context)
        provider.attachInfo(context,android.content.pm.ProviderInfo().apply {
            authority="media";name=provider.javaClass.name;packageName=context.packageName;exported=true
        })
        ShadowContentResolver.registerProviderInternal("media",provider)
    }
    @After fun close() { files.forEach { it.delete() } }
    @Test fun `zero-row resolver delete is failure`() {
        assertTrue(access.delete(uri) is AudioDeleteResult.Failed);assertEquals(1,calls)
    }
    @Test fun `positive resolver delete is success`() {
        deleteCount=1;assertEquals(AudioDeleteResult.Deleted,access.delete(uri))
    }
    @Test fun `denied content URI never uses a filesystem fallback`() {
        mode="denied";assertTrue(access.delete(uri) is AudioDeleteResult.Failed)
    }
    @Test fun `null or denied queries are unknown not absent`() {
        mode="null";assertEquals(FilePresence.UNKNOWN,access.inspect(uri))
        mode="denied";assertEquals(FilePresence.UNKNOWN,access.inspect(uri))
    }
    @Test fun `empty successful query confirms absence`() {
        mode="absent";assertEquals(FilePresence.ABSENT,access.inspect(uri))
    }
    @Test fun `trashed and present provider states are distinguished`() {
        assertEquals(FilePresence.PRESENT,access.inspect(uri))
        mode="trashed";assertEquals(FilePresence.TRASHED,access.inspect(uri))
    }
    @Test fun `app private file URI can be explicitly deleted`() {
        val file=File.createTempFile("neo-delete-", ".mp3",context.filesDir).also { files+=it }
        assertEquals(AudioDeleteResult.Deleted,access.delete(Uri.fromFile(file).toString()));assertFalse(file.exists())
    }
    @Test fun `outside-private file URI is not deleted`() {
        val dir=File(context.filesDir.parentFile,"not-private-audio").apply{mkdirs()}
        val file=File.createTempFile("neo-keep-", ".mp3",dir).also { files+=it }
        assertTrue(access.delete(Uri.fromFile(file).toString()) is AudioDeleteResult.Failed);assertTrue(file.exists())
    }
    @Test fun `unsupported stream and arbitrary content URI never delete`() {
        assertTrue(access.delete("https://example.invalid/song.mp3") is AudioDeleteResult.Failed)
        assertTrue(access.delete("content://other-provider/random/42") is AudioDeleteResult.Failed)
        assertEquals(0,calls)
    }
    @Test fun `media identity rejects collection video and nonnumeric paths`() {
        assertTrue(access.isMediaUri(uri))
        for(value in listOf("content://media/external/audio/media", "content://media/external/video/media/42", "content://media/external/audio/media/abc"))
            assertFalse(access.isMediaUri(value))
        mode="absent"
        assertFalse(access.isMediaUri("file:///external/audio/media/42"))
    }
    @Test fun `system requests reject unsupported URIs and oversized batches before platform call`() {
        for(values in listOf(listOf("content://arbitrary/file/42"), List(501){uri}, emptyList())) {
            try { access.request(values,FileAction.DELETE);fail("invalid request accepted") } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun `Android 10 recoverable security exposes system consent without success`() {
        val action = android.app.RemoteAction(android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_delete),
            "Delete", "Delete", android.app.PendingIntent.getBroadcast(context,0,android.content.Intent("neo.DELETE"),android.app.PendingIntent.FLAG_IMMUTABLE))
        deleteError=android.app.RecoverableSecurityException(SecurityException("denied"),"Grant permission",action)
        val result=AndroidAudioFileAccess(context,29).delete(uri)
        assertTrue(result is AudioDeleteResult.Consent)
        assertEquals(action.actionIntent.intentSender,(result as AudioDeleteResult.Consent).sender)
    }
    @Test fun `Android 10 ordinary denial does not invent recoverable consent`() {
        deleteError=SecurityException("denied")
        assertTrue(AndroidAudioFileAccess(context,29).delete(uri) is AudioDeleteResult.Failed)
    }

    class Documents : android.provider.DocumentsProvider() {
        var flags=android.provider.DocumentsContract.Document.FLAG_SUPPORTS_DELETE
        var deletes=0
        var fail=false
        override fun onCreate()=true
        override fun queryRoots(projection:Array<out String>?)=MatrixCursor(arrayOf("root_id"))
        override fun queryChildDocuments(parentDocumentId:String,projection:Array<out String>?,sortOrder:String?)=MatrixCursor(arrayOf("document_id"))
        override fun queryDocument(documentId:String,projection:Array<out String>?):Cursor = MatrixCursor(projection ?: arrayOf("document_id")).apply {
            addRow(columnNames.map { if(it=="flags") flags else "42" })
        }
        override fun openDocument(documentId:String,mode:String,signal:android.os.CancellationSignal?):android.os.ParcelFileDescriptor = throw java.io.FileNotFoundException()
        override fun deleteDocument(documentId:String) { if(fail) throw java.io.FileNotFoundException();deletes++ }
    }
    private fun documents(): Documents {
        val info=android.content.pm.ProviderInfo().apply {
            authority="neo.documents";name=Documents::class.java.name;packageName=context.packageName
            exported=true;grantUriPermissions=true
            readPermission="android.permission.MANAGE_DOCUMENTS";writePermission=readPermission
        }
        val provider=Documents().apply { attachInfo(this@AndroidAudioFileAccessTest.context,info) }
        // Resolver shadows call the provider without a Binder calling-attribution source.
        // Android's test attachment bypasses transport permission checks, not document logic.
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Void>(provider, "attachInfoForTesting",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(Context::class.java, context),
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(android.content.pm.ProviderInfo::class.java, info))
        org.robolectric.Shadows.shadowOf(context.packageManager).addResolveInfoForIntent(
            android.content.Intent(android.provider.DocumentsContract.PROVIDER_INTERFACE),
            android.content.pm.ResolveInfo().apply { providerInfo=info })
        ShadowContentResolver.registerProviderInternal(info.authority,provider)
        return provider
    }
    @Test fun `SAF deletion uses document capability and supported contract`() {
        val docs=documents()
        val document=Uri.parse("content://neo.documents/document/42")
        assertTrue(android.provider.DocumentsContract.isDocumentUri(context,document))
        context.contentResolver.query(document,arrayOf("flags"),android.os.Bundle(),null)!!.use {
            assertTrue(it.moveToFirst());assertEquals(android.provider.DocumentsContract.Document.FLAG_SUPPORTS_DELETE,it.getInt(0))
        }
        assertEquals(FilePresence.PRESENT,access.inspect(document.toString()))
        val result=access.delete(document.toString())
        val diagnostics=org.robolectric.shadows.ShadowLog.getLogsForTag("DocumentsContract").joinToString { it.throwable?.stackTraceToString().orEmpty() }
        assertEquals(diagnostics.take(2000),AudioDeleteResult.Deleted,result)
        assertEquals(1,docs.deletes)
    }
    @Test fun `SAF missing delete flag never calls delete document`() {
        val docs=documents();docs.flags=0
        val result=access.delete("content://neo.documents/document/42") as AudioDeleteResult.Failed
        assertTrue(result.reason.contains("does not support"))
        assertEquals(0,docs.deletes)
    }
    @Test fun `SAF provider failure is not a successful deletion`() {
        val docs=documents();docs.fail=true
        assertTrue(access.delete("content://neo.documents/document/42") is AudioDeleteResult.Failed)
        assertEquals(0,docs.deletes)
    }

    @Test fun `MediaStore audio file and downloads items share exact physical identity`() {
        assertTrue(access.isMediaUri("content://media/external_primary/file/42"))
        assertTrue(access.isMediaUri("content://media/external_primary/downloads/42"))
        assertEquals(access.identity(uri),access.identity("content://media/external_primary/file/42"))
        assertNotEquals(access.identity(uri),access.identity("content://media/external_primary/file/43"))
        assertFalse(access.isMediaUri("content://media/external_primary/file/42?other=1"))
    }
    @Test fun `legacy shared file import resolves by exact DATA without raw unlink`() {
        val source="file:///storage/emulated/0/Download/imported.m4a"
        assertEquals("content://media/external/audio/media/42",access.resolve(source))
        assertEquals("_data = ?",lastSelection)
        assertEquals(listOf("/storage/emulated/0/Download/imported.m4a"),lastArgs)
        assertEquals(0,calls)
    }
    @Test fun `unindexed shared file is never guessed from display name`() {
        mode="absent"
        val source="file:///storage/emulated/0/Music/not-indexed.flac"
        assertEquals(source,access.resolve(source))
        assertTrue(access.delete(source) is AudioDeleteResult.Failed)
        assertEquals(0,calls)
    }
    @Test fun `native Android batch request accepts downloads and files collections`() {
        val sender=access.request(listOf("content://media/external_primary/downloads/42","content://media/external_primary/file/43"),FileAction.DELETE)
        assertNotNull(sender)
        assertTrue(requestMethod.orEmpty().contains("delete"))
        assertEquals(0,calls)
    }
    @Test fun `Music Downloads and other indexed audio paths use provider deletion`() {
        for((folder,extension) in listOf("Music" to "mp3","Download" to "flac","Podcasts" to "wav","Recordings" to "m4a")) {
            val source="file:///storage/emulated/0/$folder/test.$extension"
            deleteCount=1
            assertEquals(AudioDeleteResult.Deleted,access.delete(source))
        }
        assertEquals(4,calls)
    }

    @Test fun `merged external alias resolves its real provider volume before grouping`() {
        mode="primary"
        assertEquals("content://media/external_primary/audio/media/42",access.resolve("content://media/external/audio/media/42"))
        assertEquals(access.identity(uri),access.identity("content://media/external/file/42"))
        assertEquals(access.identity(uri),access.identity("file:///storage/emulated/0/Music/legacy.mp3"))
    }

}
