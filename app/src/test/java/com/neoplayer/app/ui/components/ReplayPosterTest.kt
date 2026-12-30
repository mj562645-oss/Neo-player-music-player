package com.neoplayer.app.ui.components

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.ui.stats.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class ReplayPosterTest {
    @Test fun `recap exports a fresh opaque full resolution PNG even without artwork`() = runBlocking {
        val report = replayReport(emptyList(), emptyList(), ReplayPeriod(ReplayRange.YEAR, 2026, 1))
        val bitmap = renderReplayPoster(ApplicationProvider.getApplicationContext(), report)
        try {
            assertEquals(1080, bitmap.width); assertEquals(1920, bitmap.height)
            assertEquals(255, android.graphics.Color.alpha(bitmap.getPixel(0, 0)))
            val bytes = ByteArrayOutputStream()
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes))
            assertArrayEquals(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10), bytes.toByteArray().take(8).toByteArray())
        } finally { bitmap.recycle() }
    }
}
