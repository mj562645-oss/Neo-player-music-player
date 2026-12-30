package com.neoplayer.app.data.media

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.TrackEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExternalAudioTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun view(uri: String = "content://files.provider/audio/1", type: String = "audio/mpeg") = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), type)
    private fun request(id: Long) = ExternalAudioRequest(Uri.parse("content://files.provider/audio/$id"), "audio/mpeg", false)
    private fun track(id: Long) = TrackEntity(id, title = "Song", artist = "Artist", album = "Album", contentUri = request(id).uri.toString())
    private fun rejected(intent: Intent) { assertTrue(runCatching { externalAudioRequest(context, intent) }.isFailure) }

    @Test fun `manifest resolves all requested audio types for content and file URIs`() {
        for (scheme in listOf("content://files.provider/audio/1", "file:///storage/emulated/0/Music/song.mp3")) {
            for (mime in listOf("audio/mpeg", "audio/flac", "audio/wav", "audio/ogg", "audio/mp4", "audio/aac", "application/ogg", "application/x-flac", "application/itunes")) {
                val found = context.packageManager.queryIntentActivities(view(scheme, mime).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)
                assertTrue("Missing $mime for $scheme", found.any { it.activityInfo.name == "com.neoplayer.app.MainActivity" })
            }
        }
    }
    @Test fun `music discovery exported activity and existing media foreground service remain registered`() {
        val found = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(found.any { it.activityInfo.name == "com.neoplayer.app.MainActivity" && it.activityInfo.exported })
        val service = context.packageManager.getServiceInfo(ComponentName(context.packageName, "com.neoplayer.app.playback.PlaybackService"), 0)
        assertTrue(service.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK != 0)
    }
    @Test fun `view parser retains content URI and only offered persistable read permission`() {
        val intent = view().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        val parsed = externalAudioRequest(context, intent)!!
        assertEquals(intent.data, parsed.uri); assertTrue(parsed.persistRead)
        assertFalse(externalAudioRequest(context, view().addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))!!.persistRead)
    }
    @Test fun `unrelated actions missing data nonlocal schemes and explicit nonaudio types never open`() {
        assertNull(externalAudioRequest(context, Intent(Intent.ACTION_MAIN)))
        assertNull(externalAudioRequest(context, view().setAction(Intent.ACTION_SEND)))
        rejected(Intent(Intent.ACTION_VIEW)); rejected(view("https://example.test/song.mp3"))
        rejected(view("intent://audio")); rejected(view(type = "application/pdf"))
    }
    @Test fun `own private provider and arbitrary private filesystem paths are rejected`() {
        rejected(view("content://${context.packageName}.fileprovider/shared_files/a.mp3"))
        rejected(view("content://0@${context.packageName}.fileprovider/shared_files/a.mp3"))
        rejected(view(Uri.fromFile(File(context.filesDir, "a.mp3")).toString()))
        rejected(view("file:///proc/self/maps")); rejected(view("file://untrusted/storage/song.mp3"))
    }
    @Test fun `newest warm open wins even if an obsolete resolver ignores cancellation`() = runTest {
        val slow = CompletableDeferred<TrackEntity>()
        val played = mutableListOf<Long>()
        val coordinator = ExternalAudioCoordinator(backgroundScope, { if (it.uri.lastPathSegment == "1") withContext(NonCancellable) { slow.await() } else track(2) }, { played += it.id })
        coordinator.open(request(1)); runCurrent()
        coordinator.open(request(2)); runCurrent()
        slow.complete(track(1)); runCurrent()
        assertEquals(listOf(2L), played); assertFalse(coordinator.status.value.loading)
    }
    @Test fun `metadata or permission failure is isolated and never leaks a private URI in UI`() = runTest {
        val coordinator = ExternalAudioCoordinator(backgroundScope, { throw SecurityException("content://private/token") }, { fail("Must not play") })
        coordinator.open(request(1)); runCurrent()
        assertFalse(coordinator.status.value.loading)
        assertNotNull(coordinator.status.value.error)
        assertFalse(coordinator.status.value.error!!.contains("token"))
        coordinator.clearError(); assertNull(coordinator.status.value.error)
    }
    @Test fun `recreation delivery token does not restart playback but a fresh tap does`() = runTest {
        var played = 0
        val coordinator = ExternalAudioCoordinator(backgroundScope, { track(1) }, { played++ })
        coordinator.open(request(1), "delivery-a"); runCurrent()
        coordinator.open(request(1), "delivery-a"); runCurrent()
        assertEquals(1, played)
        coordinator.open(request(1), "delivery-b"); runCurrent()
        assertEquals(2, played)
    }
    @Test fun `stale provider failures cannot overwrite newest successful open`() = runTest {
        val slow = CompletableDeferred<Unit>()
        val played = mutableListOf<Long>()
        val coordinator = ExternalAudioCoordinator(backgroundScope, {
            if (it.uri.lastPathSegment == "1") withContext(NonCancellable) { slow.await(); error("obsolete failure") }
            else track(2)
        }, { played += it.id })
        coordinator.open(request(1)); runCurrent(); coordinator.open(request(2)); runCurrent()
        slow.complete(Unit); runCurrent()
        assertEquals(listOf(2L), played); assertNull(coordinator.status.value.error)
    }
    @Test fun `invalid replacement request cancels a pending import without playing it`() = runTest {
        val slow = CompletableDeferred<TrackEntity>()
        val coordinator = ExternalAudioCoordinator(backgroundScope, { slow.await() }, { fail("Cancelled request must not play") })
        coordinator.open(request(1)); runCurrent(); assertTrue(coordinator.status.value.loading)
        coordinator.reject(); slow.complete(track(1)); runCurrent()
        assertFalse(coordinator.status.value.loading); assertNotNull(coordinator.status.value.error)
    }
}
