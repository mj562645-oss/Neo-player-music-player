package com.neoplayer.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.toMediaItem
import com.neoplayer.app.ui.theme.DominantColorExtractor
import com.neoplayer.app.widget.ArtworkEffects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Neo Player", appName)
  }

  @Test
  fun `chameleon fallback swatches normalize HSL cleanly`() {
    val swatches = DominantColorExtractor.fallbackChameleonSwatches("More Life-Drake")
    assertNotEquals(0, swatches.primaryArgb)
    assertNotEquals(0, swatches.vibrantAccentArgb)
  }

  @Test
  fun `live notification album art bitmap and media item resolve cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val art = ArtworkEffects.resolveTrackAlbumArtBitmap(
      context = context,
      artworkUri = null,
      contentUri = null,
      seed = "If Looks Could Kill-Destroy Lonely",
      targetSize = 256
    )
    assertEquals(256, art.width)
    assertEquals(256, art.height)

    val liveBg = ArtworkEffects.liveNotificationBackgroundBitmap(art, width = 360, height = 120)
    assertEquals(360, liveBg.width)
    assertEquals(120, liveBg.height)

    val jpegBytes = ArtworkEffects.encodeBitmapJpegBytes(art)
    assertEquals(true, jpegBytes.size > 100)

    val track = TrackEntity(
      id = 42L,
      title = "If Looks Could Kill",
      artist = "Destroy Lonely",
      album = "If Looks Could Kill",
      contentUri = "content://media/external/audio/media/42",
      artworkUri = null
    )
    val item = track.toMediaItem()
    assertNotNull(item.mediaMetadata.artworkUri)
    assertEquals("neoart://track/42", item.mediaMetadata.artworkUri.toString())

    val streamTrack = TrackEntity(
      id = -10_042L,
      title = "City Boys",
      artist = "Burna Boy",
      album = "I Told Them...",
      contentUri = "https://aac.saavncdn.com/123/stream_320.mp4",
      artworkUri = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
      mimeType = "audio/mp4"
    )
    val streamItem = streamTrack.toMediaItem()
    assertEquals("https://aac.saavncdn.com/123/stream_320.mp4", streamItem.localConfiguration?.uri?.toString())
    assertEquals("https://aac.saavncdn.com/123/stream_320.mp4", streamItem.requestMetadata.mediaUri?.toString())
  }
}
