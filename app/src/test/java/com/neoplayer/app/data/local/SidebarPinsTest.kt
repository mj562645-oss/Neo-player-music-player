package com.neoplayer.app.data.local

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SidebarPinsTest {
    @Test fun `pin changes persist through repository recreation without changing unrelated preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        repository.setThemeMode(ThemeMode.LIGHT)
        repository.toggleSidebarPin("playlist:42")
        repository.toggleSidebarPin("folder:ABCD:Music/Live")
        val restored = PreferencesRepository(context).getSnapshot()
        assertEquals(setOf("playlist:42", "folder:ABCD:Music/Live"), restored.sidebarPins)
        assertEquals(ThemeMode.LIGHT, restored.themeMode)
        repository.toggleSidebarPin("playlist:42")
        assertEquals(setOf("folder:ABCD:Music/Live"), repository.getSnapshot().sidebarPins)
        assertEquals(ThemeMode.LIGHT, repository.getSnapshot().themeMode)
    }
}
