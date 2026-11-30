package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.DominantColorExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
}
