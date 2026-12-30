package com.neoplayer.app.data.media

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil.imageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=Application::class)
class ImageCacheCleanerTest {
    @Test fun `clear image cache removes actual memory entry without deleting active app files`() = runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val key=MemoryCache.Key("fixture-artwork")
        val memory=context.imageLoader.memoryCache!!
        memory[key]=MemoryCache.Value(Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888))
        assertNotNull(memory[key])
        val paths=listOf(File(context.cacheDir,"tag_edit_active.mp3"),File(context.cacheDir,"downloads/active.part"),
            File(context.cacheDir,"song-ui/current.bin"),File(context.filesDir,"artwork_cache/source.jpg"))
        paths.forEach { it.parentFile!!.mkdirs();it.writeText("keep") }
        try {
            clearImageCaches(context)
            assertNull(memory[key])
            paths.forEach { assertEquals("keep",it.readText()) }
        } finally { paths.forEach { it.delete() } }
    }
}
